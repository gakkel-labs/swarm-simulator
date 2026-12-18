package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.JsonDroneCatalogRepository;
import fr.gakkel.swarmsimulator.swarmserver.config.OptimizerSettings;
import fr.gakkel.swarmsimulator.swarmserver.config.SearchPatternName;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.CatalogFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.FleetsToTry;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ProposedFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.SearchPatternsToTry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Runs the optimizer from the command line (#83): tries the fleets built from the drone catalog
 * on the mission of the settings, then logs the three proposed fleets. No Unity, no gRPC.
 *
 * <pre>
 * mvn -pl swarm-server exec:java
 *     -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
 * </pre>
 */
public final class OptimizerCommand {

    private static final Logger LOG = LoggerFactory.getLogger(OptimizerCommand.class);

    private OptimizerCommand() {}

    /** What the optimizer checks and builds before its first simulation. */
    private record Prepared(OptimizerSettings settings, FleetsToTry fleetsToTry, int fleetCount) {}

    public static void main(String[] args) {
        // Every input is checked before the first simulation: a wrong one stops here (#161).
        Optional<Prepared> prepared = CommandStart.prepare(() -> {
            OptimizerSettings settings = OptimizerSettings.load();
            DroneCatalog catalog = JsonDroneCatalogRepository
                    .fromLocation(settings.droneCatalogLocation()).load();
            FleetsToTry fleets = new CatalogFleets(catalog,
                    catalog.droneCarrier(settings.droneCarrierModel()), settings.droneCounts(),
                    searchPatternsToTry(settings));
            return new Prepared(settings, fleets, fleets.fleets().size());
        }, System.err);
        if (prepared.isEmpty()) {
            System.exit(CommandStart.INVALID_INPUT_EXIT_CODE);
            return;
        }
        OptimizerSettings settings = prepared.get().settings();
        FleetsToTry fleetsToTry = prepared.get().fleetsToTry();
        int fleetCount = prepared.get().fleetCount();
        ScenarioSet scenarioSet = ScenarioSet.draw(settings.mission(),
                settings.simulationCount(), settings.seed());
        int threadCount = ParallelScoring.defaultThreadCount();
        LOG.info("Optimizer - {} fleets, {} simulations each, {} with no wreck | drone counts {}"
                        + " | drone carrier {} | search area {} | seabed {} m | limit time {} h"
                        + " | success threshold {} % | {} threads | seed {}",
                fleetCount, scenarioSet.size(), scenarioSet.noWreckCount(),
                settings.droneCounts(), settings.droneCarrierModel(),
                settings.mission().searchArea(), settings.mission().seabedDepthMeters(),
                String.format(Locale.ROOT, "%.1f",
                        settings.mission().limitTime().orElseThrow().toMillis() / 3_600_000.0),
                settings.successThresholdPercent(), threadCount, settings.seed());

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
            result = new FleetOptimizer(new ParallelScoring(threadCount)).optimize(fleetsToTry,
                    settings.mission(), scenarioSet, settings.successThresholdPercent(),
                    new OptimizerProgress() {
                        @Override
                        public void fleetStarted(int fleetNumber, int fleets,
                                                 FleetConfiguration fleet) {
                            progress.step("fleet " + fleetNumber + "/" + fleets + " - "
                                    + describe(fleet));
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
                                    fleetNumber, fleets, describe(fleet),
                                    String.format(Locale.ROOT, "%.1f",
                                            (System.nanoTime() - startNanos) / 1e9),
                                    ratedSoFar.size(), cause.toString()));
                        }

                        @Override
                        public void fleetRated(int fleetNumber, RatedFleet rated) {
                            progress.printAbove(() -> LOG.info("Fleet {}/{} - {} - {}",
                                    fleetNumber, fleetCount, describe(rated.fleet()),
                                    rated.score().describe()));
                        }
                    });
        } finally {
            progress.step("");
            progress.finish();
        }
        LOG.info("Optimizer done in {} s", String.format(Locale.ROOT, "%.1f",
                (System.nanoTime() - startNanos) / 1e9));
        logProposals(result.proposed(), settings.successThresholdPercent());
    }

    private static void logProposals(ProposedFleets proposed, double thresholdPercent) {
        RatedFleet safest = proposed.safest();
        if (!proposed.thresholdReached()) {
            LOG.warn("No fleet reaches the success threshold of {} %: nothing to propose."
                            + " The safest fleet tried - {} - {}", thresholdPercent,
                    describe(safest.fleet()), safest.score().describe());
            return;
        }
        LOG.info("Safest fleet - {} - {}", describe(safest.fleet()), safest.score().describe());
        logAgainstSafest("Fastest fleet", "estimated time", proposed.fastest(), safest);
        logAgainstSafest("Most economical fleet", "hours in the water",
                proposed.mostEconomical(), safest);
    }

    private static void logAgainstSafest(String label, String criterion,
                                         Optional<RatedFleet> fleet, RatedFleet safest) {
        if (fleet.isEmpty()) {
            LOG.info("{} - none: no fleet above the threshold has an {}", label, criterion);
            return;
        }
        fleet.ifPresent(rated -> LOG.info("{} - {} - {} | against the safest fleet: {}", label,
                describe(rated.fleet()), rated.score().describe(),
                rated.equals(safest) ? "the same fleet" : rated.comparedWith(safest).describe()));
    }

    static SearchPatternsToTry searchPatternsToTry(OptimizerSettings settings) {
        List<SearchPatternName> names = settings.searchPatterns();
        return new SearchPatternsToTry(
                names.contains(SearchPatternName.BOIDS)
                        ? Optional.of(settings.boids()) : Optional.empty(),
                names.contains(SearchPatternName.LAWNMOWER), settings.lineSpacingsByModel(),
                names.contains(SearchPatternName.LAWNMOWER_SPREAD),
                names.contains(SearchPatternName.ANT_COLONY),
                names.contains(SearchPatternName.ANT_COLONY_BOIDS)
                        ? Optional.of(new SearchPatternsToTry.AntColonyBoids(settings.boids(),
                                settings.markWeight()))
                        : Optional.empty(),
                settings.markHalfLife());
    }

    /** For example "10 x side-scan-drone, lawnmower, lines in pairs 35 / 85 m". */
    static String describe(FleetConfiguration fleet) {
        String drones = fleet.droneGroups().stream()
                .map(group -> group.count() + " x " + group.specification().model())
                .collect(Collectors.joining(" + "));
        return drones + ", " + describe(fleet.searchPattern());
    }

    private static String describe(SearchPatternSettings pattern) {
        return switch (pattern) {
            case SearchPatternSettings.Boids boids -> "Boids";
            case SearchPatternSettings.Lawnmower lawnmower -> "lawnmower, "
                    + describe(lawnmower.lineSpacing());
            case SearchPatternSettings.SpreadLawnmower spread -> "spread lawnmower, "
                    + describe(spread.lineSpacing());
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
