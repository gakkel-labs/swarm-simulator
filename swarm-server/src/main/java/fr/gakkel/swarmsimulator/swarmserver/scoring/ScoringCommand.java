package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.JsonDroneCatalogRepository;
import fr.gakkel.swarmsimulator.swarmserver.config.ScoringSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.Score;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.Scoring;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The command of Step 2: scores one fleet configuration on one mission, with no display. It
 * uses the same engine and the same {@link ParallelScoring} as the server will (the web call
 * comes with #175). It draws the common {@link ScenarioSet} of the mission, runs the fleet on it,
 * and logs how the simulations ended and the {@link Score}.
 *
 * <p>The mission comes from {@code SWARM_SCORING_*} settings; there is no default search area,
 * seabed depth or fleet (see {@link ScoringSettings}).
 */
public final class ScoringCommand {

    private static final Logger LOG = LoggerFactory.getLogger(ScoringCommand.class);

    private ScoringCommand() {}

    public static void main(String[] args) {
        ScoringSettings settings = ScoringSettings.load();
        DroneCatalog catalog =
                JsonDroneCatalogRepository.fromLocation(settings.droneCatalogLocation()).load();
        FleetConfiguration fleet = settings.fleetConfiguration(catalog);
        ScenarioSet scenarioSet = ScenarioSet.draw(settings.mission(),
                settings.simulationCount(), settings.seed());
        Scoring scoring = new Scoring(fleet, settings.mission(), scenarioSet);
        int threadCount = ParallelScoring.defaultThreadCount();
        LOG.info("Scoring - {} simulations, {} with no wreck | {} drones | search pattern {}"
                        + " | drone carrier {}"
                        + " | search area {} ({} km2) | seabed {} m | drop point {} | step {} s"
                        + " | limit time {} h | coverage threshold {} %, stop at {} %"
                        + " | {} threads | seed {}",
                scenarioSet.size(), scenarioSet.noWreckCount(), fleet.droneCount(),
                describe(fleet.searchPattern()),
                settings.droneCarrierModel(),
                settings.mission().searchArea(),
                format(settings.mission().searchArea().areaSquareKilometers()),
                settings.mission().seabedDepthMeters(),
                settings.mission().dropPoint().map(Object::toString).orElse("-"),
                Scoring.PROFILE.stepSeconds(), format(scoring.limitTimeSeconds() / 3600),
                settings.mission().coverageGoals().thresholdPercent(),
                settings.mission().coverageGoals().stopPercent(),
                threadCount, settings.seed());
        // Not an error: the optimizer (#83) will try fleets that do not fit. Said once, here,
        // because every simulation of the scoring then ends at once.
        scoring.whyNotPossible().ifPresent(reason ->
                LOG.warn("Configuration not possible - {}", reason));

        long startNanos = System.nanoTime();
        ProgressDisplay progress = new ProgressDisplay(settings.simulationCount(), System.out);
        // The line is redrawn only in a terminal: a log file gets the last line once.
        if (System.console() != null) {
            progress.start();
        }
        List<SimulationResult> results;
        try {
            results = new ParallelScoring(threadCount).simulate(scoring,
                    progress::simulationDone);
        } finally {
            progress.finish();
        }
        double computationSeconds = (System.nanoTime() - startNanos) / 1e9;

        LOG.info("Scoring done in {} s - simulations ended by: {}", format(computationSeconds),
                countByEndReason(results));
        LOG.info("Score - {}", Score.of(settings.mission(), results).describe());
    }

    static Map<EndReason, Long> countByEndReason(List<SimulationResult> results) {
        Map<EndReason, Long> counts = new EnumMap<>(EndReason.class);
        for (SimulationResult result : results) {
            counts.merge(result.end().reason(), 1L, Long::sum);
        }
        return counts;
    }

    private static String describe(SearchPatternSettings searchPattern) {
        return switch (searchPattern) {
            case SearchPatternSettings.Boids boids -> "Boids";
            case SearchPatternSettings.Lawnmower lawnmower -> "lawnmower (lines "
                    + format(lawnmower.lineSpacing().withinPairMeters()) + " m, then "
                    + format(lawnmower.lineSpacing().betweenPairsMeters()) + " m apart)";
            case SearchPatternSettings.SpreadLawnmower spread -> "spread lawnmower (lines "
                    + format(spread.lineSpacing().withinPairMeters()) + " m, then "
                    + format(spread.lineSpacing().betweenPairsMeters()) + " m apart, neighbors"
                    + " forgotten after "
                    + format(spread.silenceBeforeForgetting().toMillis() / 60_000.0)
                    + " min of silence)";
            case SearchPatternSettings.AntColony antColony -> "ant colony (cells of "
                    + format(antColony.cellMeters()) + " m, legs of at least "
                    + format(antColony.minimumLegMeters()) + " m, " + describeFading(
                            antColony.markHalfLife()) + ")";
            case SearchPatternSettings.AntColonyBoids antColonyBoids -> "ant colony + Boids"
                    + " (marks weigh " + antColonyBoids.markWeight() + ", cells of "
                    + format(antColonyBoids.cellMeters()) + " m, headings kept at least "
                    + format(antColonyBoids.minimumLegMeters()) + " m, " + describeFading(
                            antColonyBoids.markHalfLife()) + ")";
        };
    }

    private static String describeFading(Optional<Duration> markHalfLife) {
        return markHalfLife
                .map(halfLife -> "marks fade by half in "
                        + format(halfLife.toMillis() / 3_600_000.0) + " h")
                .orElse("marks never fade");
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
