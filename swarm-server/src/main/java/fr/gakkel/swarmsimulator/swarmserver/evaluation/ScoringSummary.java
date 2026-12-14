package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import fr.gakkel.swarmsimulator.swarmserver.simulation.ThresholdReached;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * A first summary of a scoring, for the log: how often the wreck was detected, how long it took
 * on average, how many drones were lost, how long the whole mission lasted, from the first launch
 * to the last recovery (ADR-0014), how much seabed was covered and what the fleet used (#133).
 * The real score (#82) adds the margin of error and a wreck that moves from one scenario to the
 * next.
 *
 * @param simulationCount             how many simulations ran
 * @param detectedCount               how many of them detected the wreck
 * @param meanDetectionTimeSeconds    the mean time to detect the wreck, over the simulations
 *                                    that detected it, or empty if none did
 * @param meanLostDronesPerSimulation the mean number of drones lost in one simulation
 * @param meanMissionTimeSeconds      the mean estimated end of the mission, over the simulations
 *                                    that have one (with a drone carrier), or empty if none has
 * @param meanCoveragePercent         the mean coverage at the end of a simulation, from 0 to
 *                                    100, over the simulations that ran, or empty if none did
 * @param threshold                   how often and when the coverage threshold was reached (#217)
 * @param meanDronesLaunched          the mean number of drones launched, over the simulations
 *                                    with a drone carrier that ran, or empty if there is none
 * @param meanHoursInWater            the mean hours in the water of the whole fleet, over the
 *                                    same simulations, or empty if there is none
 */
public record ScoringSummary(int simulationCount, int detectedCount,
                             OptionalDouble meanDetectionTimeSeconds,
                             double meanLostDronesPerSimulation,
                             OptionalDouble meanMissionTimeSeconds,
                             OptionalDouble meanCoveragePercent,
                             Threshold threshold,
                             OptionalDouble meanDronesLaunched,
                             OptionalDouble meanHoursInWater) {

    private static final double SECONDS_PER_HOUR = 3600.0;

    /**
     * How often and when the coverage threshold was reached, over the simulations that did not
     * detect the wreck: a detection stops the run, most often before the threshold. A fleet that
     * goes on searching until the limit time always ends late, so this time compares the speed of
     * two fleets on a mission with no wreck.
     *
     * @param reachedCount           how many simulations with no detection reached it
     * @param undetectedCount        how many simulations ran and ended with no detection
     * @param meanTimeSeconds        the mean time when they reached it, or empty if none did
     * @param meanMissionTimeSeconds the mean end of the mission if the search had stopped there,
     *                               ascent and recovery included, or empty if none did
     */
    public record Threshold(int reachedCount, int undetectedCount,
                            OptionalDouble meanTimeSeconds,
                            OptionalDouble meanMissionTimeSeconds) {

        public Threshold {
            if (reachedCount < 0 || reachedCount > undetectedCount) {
                throw new IllegalArgumentException("reached count must be between 0 and "
                        + undetectedCount + ", got " + reachedCount);
            }
            Objects.requireNonNull(meanTimeSeconds, "meanTimeSeconds");
            Objects.requireNonNull(meanMissionTimeSeconds, "meanMissionTimeSeconds");
        }

        private static Threshold of(List<SimulationResult> results) {
            List<SimulationResult> undetected = results.stream()
                    .filter(ScoringSummary::hasRun)
                    .filter(result -> result.wreckDetectedAtSeconds().isEmpty())
                    .toList();
            List<ThresholdReached> reached = undetected.stream()
                    .flatMap(result -> result.thresholdReached().stream())
                    .toList();
            return new Threshold(reached.size(), undetected.size(),
                    reached.stream().mapToDouble(ThresholdReached::atSeconds).average(),
                    averageOfPresent(reached.stream()
                            .map(ThresholdReached::estimatedMissionEndSeconds).toList()));
        }
    }

    public ScoringSummary {
        if (simulationCount < 1) {
            throw new IllegalArgumentException(
                    "a scoring summary needs at least one simulation, got " + simulationCount);
        }
        if (detectedCount < 0 || detectedCount > simulationCount) {
            throw new IllegalArgumentException("detected count must be between 0 and "
                    + simulationCount + ", got " + detectedCount);
        }
        Objects.requireNonNull(meanDetectionTimeSeconds, "meanDetectionTimeSeconds");
        if (!(meanLostDronesPerSimulation >= 0)) {
            throw new IllegalArgumentException("mean lost drones must be >= 0, got "
                    + meanLostDronesPerSimulation);
        }
        Objects.requireNonNull(meanMissionTimeSeconds, "meanMissionTimeSeconds");
        Objects.requireNonNull(meanCoveragePercent, "meanCoveragePercent");
        meanCoveragePercent.ifPresent(percent -> {
            // "!(x >= 0)" also rejects NaN, which fails every comparison.
            if (!(percent >= 0) || percent > 100) {
                throw new IllegalArgumentException(
                        "mean coverage must be from 0 to 100 %, got " + percent);
            }
        });
        Objects.requireNonNull(threshold, "threshold");
        Objects.requireNonNull(meanDronesLaunched, "meanDronesLaunched");
        Objects.requireNonNull(meanHoursInWater, "meanHoursInWater");
    }

    public static ScoringSummary of(List<SimulationResult> results) {
        if (results.isEmpty()) {
            throw new IllegalArgumentException("a scoring summary needs at least one simulation");
        }
        OptionalDouble meanDetectionTime = averageOfPresent(results.stream()
                .map(SimulationResult::wreckDetectedAtSeconds).toList());
        int detectedCount = (int) results.stream()
                .filter(result -> result.wreckDetectedAtSeconds().isPresent())
                .count();
        double meanLostDrones = results.stream()
                .mapToLong(SimulationResult::lostDroneCount)
                .average()
                .orElseThrow();
        OptionalDouble meanMissionTime = averageOfPresent(results.stream()
                .map(SimulationResult::estimatedMissionEndSeconds).toList());
        OptionalDouble meanCoverage = results.stream()
                .filter(ScoringSummary::hasRun)
                .mapToDouble(SimulationResult::coveragePercent)
                .average();
        List<ResourcesUsed> resources = results.stream()
                .flatMap(result -> result.resourcesUsed().stream())
                .toList();
        return new ScoringSummary(results.size(), detectedCount, meanDetectionTime,
                meanLostDrones, meanMissionTime, meanCoverage, Threshold.of(results),
                resources.stream().mapToInt(ResourcesUsed::dronesLaunched).average(),
                resources.stream().mapToDouble(ResourcesUsed::hoursInWater).average());
    }

    /** The share of simulations that detected the wreck, from 0 to 1. */
    public double detectionRate() {
        return (double) detectedCount / simulationCount;
    }

    /** One line for the log, for example "wreck detected 1/4 (25.0 %) | not detected 3 ...". */
    public String describe() {
        int notDetected = simulationCount - detectedCount;
        return String.format(Locale.ROOT, "wreck detected %d/%d (%.1f %%) | not detected %d "
                        + "(%.1f %%) | mean detection time %s | drones lost %.2f per simulation"
                        + " | mean mission time %s | mean coverage %s"
                        + " | coverage threshold reached %d/%d with no detection, mean time %s"
                        + " (mission could end at %s) | drones launched %s"
                        + " | %s in the water",
                detectedCount, simulationCount, 100 * detectionRate(), notDetected,
                100.0 * notDetected / simulationCount, secondsAsHours(meanDetectionTimeSeconds),
                meanLostDronesPerSimulation, secondsAsHours(meanMissionTimeSeconds),
                oneDecimal(meanCoveragePercent, " %"), threshold.reachedCount(),
                threshold.undetectedCount(),
                secondsAsHours(threshold.meanTimeSeconds()),
                secondsAsHours(threshold.meanMissionTimeSeconds()),
                oneDecimal(meanDronesLaunched, ""),
                oneDecimal(meanHoursInWater, " h"));
    }

    // A configuration that is not possible searched nothing: no coverage, no threshold missed.
    private static boolean hasRun(SimulationResult result) {
        return result.end().reason() != EndReason.CONFIGURATION_NOT_POSSIBLE;
    }

    private static OptionalDouble averageOfPresent(List<OptionalDouble> values) {
        return values.stream()
                .filter(OptionalDouble::isPresent)
                .mapToDouble(OptionalDouble::getAsDouble)
                .average();
    }

    private static String secondsAsHours(OptionalDouble seconds) {
        return oneDecimal(seconds.isPresent()
                ? OptionalDouble.of(seconds.getAsDouble() / SECONDS_PER_HOUR)
                : seconds, " h");
    }

    private static String oneDecimal(OptionalDouble value, String unit) {
        return value.isPresent()
                ? String.format(Locale.ROOT, "%.1f%s", value.getAsDouble(), unit)
                : "-";
    }
}
