package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.EvaluationSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.PlanFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ProposedFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Runs the optimizer from the command line (#83): tries every fleet configuration of the
 * evaluation plan (#239) on the mission, then logs the three proposed fleets. No Unity, no gRPC.
 * The number of configurations and of simulations is shown before the first one, with a warning
 * when it will take long: the operator can stop and shorten the plan.
 *
 * <pre>
 * mvn -pl swarm-server exec:java
 *     -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
 * </pre>
 */
public final class OptimizerCommand {

    private static final Logger LOG = LoggerFactory.getLogger(OptimizerCommand.class);

    /** Above this many simulations, the optimizer warns that it will take a long time. */
    static final long LONG_RUN_SIMULATIONS = 30_000;

    private OptimizerCommand() {}

    /** What the optimizer checks and builds before its first simulation. */
    private record Prepared(EvaluationSettings settings, PlanFleets fleetsToTry, int fleetCount) {}

    public static void main(String[] args) {
        // Every input is checked before the first simulation: a wrong one stops here (#161).
        Optional<Prepared> prepared = CommandStart.prepare(() -> {
            EvaluationSettings settings = EvaluationSettings.load();
            PlanFleets fleets = new PlanFleets(settings.plan(), settings.catalog());
            return new Prepared(settings, fleets, fleets.fleets().size());
        }, System.err);
        if (prepared.isEmpty()) {
            System.exit(CommandStart.INVALID_INPUT_EXIT_CODE);
            return;
        }
        EvaluationSettings settings = prepared.get().settings();
        EvaluationPlan plan = settings.plan();
        PlanFleets fleetsToTry = prepared.get().fleetsToTry();
        int fleetCount = prepared.get().fleetCount();
        ScenarioSet scenarioSet = ScenarioSet.draw(settings.mission(), plan.simulationCount(),
                plan.seed());
        int threadCount = ParallelScoring.defaultThreadCount();
        LOG.info("Optimizer - {} fleet configurations x {} simulations = {} simulations, {} with"
                        + " no wreck each | drone carriers {} | search area {} | seabed {} m"
                        + " | limit time {} h | success threshold {} % | safe distance {} m"
                        + " | {} threads | seed {}",
                fleetCount, scenarioSet.size(), (long) fleetCount * scenarioSet.size(),
                scenarioSet.noWreckCount(),
                plan.droneCarrierModels(),
                settings.mission().searchArea(), settings.mission().seabedDepthMeters(),
                String.format(Locale.ROOT, "%.1f",
                        settings.mission().limitTime().orElseThrow().toMillis() / 3_600_000.0),
                plan.successThresholdPercent(),
                String.format(Locale.ROOT, "%.1f", plan.safeDistanceMeters()), threadCount,
                plan.seed());
        // Two versions that give the same fleet are scored once: the count is the real one.
        longRunWarning((long) fleetCount * scenarioSet.size(), fleetCount, scenarioSet.size())
                .ifPresent(LOG::warn);

        long startNanos = System.nanoTime();
        // One bar for all the simulations of all the fleets, with the fleet being scored (#231).
        // At least 1: with no fleet, the optimizer itself says so, more clearly than the bar.
        ProgressDisplay progress =
                new ProgressDisplay(Math.max(1, fleetCount * scenarioSet.size()), System.out);
        // The line is redrawn only in a terminal: a log file gets the last line once.
        if (System.console() != null) {
            progress.start();
        }
        OptimizerResult result;
        try {
            result = new FleetOptimizer(new ParallelScoring(threadCount),
                    plan.safeDistanceMeters()).optimize(fleetsToTry,
                    settings.mission(), scenarioSet, plan.successThresholdPercent(),
                    new OptimizerProgress() {
                        @Override
                        public void fleetStarted(int fleetNumber, int fleets,
                                                 FleetConfiguration fleet) {
                            progress.step("fleet " + fleetNumber + "/" + fleets + " - "
                                    + describe(fleet, fleetsToTry.versionName(fleet)));
                        }

                        @Override
                        public void simulationsDone(int doneSoFar, int simulationCount) {
                            progress.simulationDone(doneSoFar);
                        }

                        @Override
                        public void stopped(int fleetNumber, int fleets,
                                            FleetConfiguration fleet,
                                            List<RatedFleet> ratedSoFar,
                                            RuntimeException cause) {
                            progress.printAbove(() -> LOG.error("Optimizer stopped at fleet {}/{}"
                                            + " ({}) after {} s, {} fleets rated above: {}",
                                    fleetNumber, fleets,
                                    describe(fleet, fleetsToTry.versionName(fleet)),
                                    String.format(Locale.ROOT, "%.1f",
                                            (System.nanoTime() - startNanos) / 1e9),
                                    ratedSoFar.size(), cause.toString()));
                        }

                        @Override
                        public void fleetRated(int fleetNumber, RatedFleet rated) {
                            progress.printAbove(() -> {
                                LOG.info("Fleet {}/{} - {} - {}", fleetNumber, fleetCount,
                                        describe(rated.fleet(),
                                                fleetsToTry.versionName(rated.fleet())),
                                        rated.score().describe());
                                // Its own line: it explains the score, it is not part of it.
                                LOG.info("Fleet {}/{} - swarm behaviour - {}", fleetNumber,
                                        fleetCount, rated.swarmBehaviour().describe());
                            });
                        }
                    });
        } finally {
            progress.step("");
            progress.finish();
        }
        LOG.info("Optimizer done in {} s", String.format(Locale.ROOT, "%.1f",
                (System.nanoTime() - startNanos) / 1e9));
        logProposals(result.proposed(), plan.successThresholdPercent(), fleetsToTry);
    }

    /** The warning shown before a plan of more than {@link #LONG_RUN_SIMULATIONS}, or empty. */
    static Optional<String> longRunWarning(EvaluationPlan plan) {
        return longRunWarning(plan.totalSimulationCount(), plan.configurationCount(),
                plan.simulationCount());
    }

    private static Optional<String> longRunWarning(long totalSimulations, int fleetCount,
                                                   int simulationsEach) {
        if (totalSimulations <= LONG_RUN_SIMULATIONS) {
            return Optional.empty();
        }
        return Optional.of(totalSimulations + " simulations to run (" + fleetCount
                + " fleet configurations x " + simulationsEach + "): this will take a long time");
    }

    private static void logProposals(ProposedFleets proposed, double thresholdPercent,
                                     PlanFleets fleets) {
        RatedFleet safest = proposed.safest();
        if (!proposed.thresholdReached()) {
            LOG.warn("No fleet reaches the success threshold of {} %: nothing to propose."
                            + " The safest fleet tried - {} - {}", thresholdPercent,
                    describe(safest.fleet(), fleets.versionName(safest.fleet())),
                    safest.score().describe());
            return;
        }
        LOG.info("Safest fleet - {} - {}",
                describe(safest.fleet(), fleets.versionName(safest.fleet())),
                safest.score().describe());
        logAgainstSafest("Fastest fleet", "estimated time", proposed.fastest(), safest, fleets);
        logAgainstSafest("Most economical fleet", "hours in the water",
                proposed.mostEconomical(), safest, fleets);
    }

    private static void logAgainstSafest(String label, String criterion,
                                         Optional<RatedFleet> fleet, RatedFleet safest,
                                         PlanFleets fleets) {
        if (fleet.isEmpty()) {
            LOG.info("{} - none: no fleet above the threshold has an {}", label, criterion);
            return;
        }
        fleet.ifPresent(rated -> LOG.info("{} - {} - {} | against the safest fleet: {}", label,
                describe(rated.fleet(), fleets.versionName(rated.fleet())),
                rated.score().describe(),
                rated.equals(safest) ? "the same fleet" : rated.comparedWith(safest).describe()));
    }

    /** For example "10 x side-scan-drone, lawnmower, lines in pairs 35 / 85 m". */
    static String describe(FleetConfiguration fleet) {
        return describe(fleet, Optional.empty());
    }

    /**
     * For example "10 x side-scan-drone on swarm-carrier, Boids "spread-out"": the drone carrier,
     * and the name the operator gave to the version in the plan.
     */
    static String describe(FleetConfiguration fleet, Optional<String> versionName) {
        String drones = fleet.droneGroups().stream()
                .map(group -> group.count() + " x " + group.specification().model())
                .collect(Collectors.joining(" + "));
        String carrier = fleet.droneCarrier().map(ship -> " on " + ship.model()).orElse("");
        return drones + carrier + ", " + describe(fleet.searchPattern())
                + versionName.map(name -> " \"" + name + "\"").orElse("");
    }

    private static String describe(SearchPatternSettings pattern) {
        return switch (pattern) {
            case SearchPatternSettings.Boids boids -> "Boids";
            case SearchPatternSettings.Lawnmower lawnmower -> "lawnmower, "
                    + describe(lawnmower.lineSpacing()) + lawnmower.lineDirection()
                            .map(direction -> ", " + direction.label()).orElse("");
            case SearchPatternSettings.SpreadLawnmower spread -> "spread lawnmower, "
                    + describe(spread.lineSpacing()) + spread.lineDirection()
                            .map(direction -> ", " + direction.label()).orElse("");
            case SearchPatternSettings.AntColony antColony -> "ant colony";
            case SearchPatternSettings.AntColonyBoids antColonyBoids ->
                    "ant colony + Boids, marks weigh " + antColonyBoids.markWeight();
        };
    }

    private static String describe(LineSpacing spacing) {
        if (spacing.withinPairMeters() == spacing.betweenPairsMeters()) {
            return String.format(Locale.ROOT, "lines every %.0f m", spacing.withinPairMeters());
        }
        return String.format(Locale.ROOT, "lines in pairs %.0f / %.0f m",
                spacing.withinPairMeters(), spacing.betweenPairsMeters());
    }
}
