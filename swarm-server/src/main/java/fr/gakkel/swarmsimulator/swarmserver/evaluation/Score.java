package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The score of a fleet configuration on a mission (#82): its <strong>mission success
 * probability</strong>, the share of successful scenarios in the common set. There is no weight:
 * the other values are shown next to it and never change it. It reads only how each simulation
 * ended, so it measures the same thing for every search pattern.
 *
 * <p>A value object: no id, never changes. Two scores with the same numbers are the same score.
 *
 * @param wreckFound                 the successes among the scenarios with a wreck
 * @param noWreckThresholdReached    the successes among the scenarios with no wreck: the coverage
 *                                   threshold was reached in time
 * @param estimatedTimeSeconds       the time under which 9 successful scenarios out of 10 end,
 *                                   from the first launch to the last recovery, or empty if no
 *                                   successful fleet came back
 * @param meanTimeSeconds            the mean of the same times, or empty in the same case
 * @param searchAfterThreshold       what the search cost after the coverage threshold, or empty
 *                                   if no successful scenario with no wreck can tell it
 * @param meanNoWreckCoveragePercent the mean coverage of the scenarios with no wreck, or empty if
 *                                   none ran
 * @param meanLostDrones             the mean number of drones lost in one scenario
 * @param meanDronesLaunched         the mean number of drones launched, or empty if no scenario
 *                                   ran
 * @param meanHoursInWater           the mean hours in the water of the whole fleet, or empty if
 *                                   no scenario ran
 */
public record Score(Share wreckFound, Share noWreckThresholdReached,
                    OptionalDouble estimatedTimeSeconds, OptionalDouble meanTimeSeconds,
                    Optional<SearchAfterThreshold> searchAfterThreshold,
                    OptionalDouble meanNoWreckCoveragePercent, double meanLostDrones,
                    OptionalDouble meanDronesLaunched, OptionalDouble meanHoursInWater) {

    private static final double SECONDS_PER_HOUR = 3600.0;
    // Room for the rounding of the recovery times added one by one.
    private static final double TIME_TOLERANCE_SECONDS = 1e-6;

    /**
     * Some successful scenarios among others. The true probability is not known exactly: with 300
     * scenarios, the luck of the draw moves the share by a few points. {@link #lowestPercent} and
     * {@link #highestPercent} say between which values it lies, 95 times out of 100.
     *
     * @param successCount  how many scenarios are a success
     * @param scenarioCount how many scenarios there are, maybe none
     */
    public record Share(int successCount, int scenarioCount) {

        // A normal law stays within 1.96 standard deviations 95 times out of 100.
        private static final double DEVIATIONS_FOR_95_PERCENT = 1.96;

        public Share {
            if (successCount < 0 || successCount > scenarioCount) {
                throw new IllegalArgumentException("success count must be between 0 and "
                        + scenarioCount + ", got " + successCount);
            }
        }

        /** The share of successes, from 0 to 100, and 0 when there is no scenario. */
        public double percent() {
            return scenarioCount == 0 ? 0 : 100.0 * successCount / scenarioCount;
        }

        public double lowestPercent() {
            return Math.max(0, wilsonCenter() - wilsonHalfWidth());
        }

        public double highestPercent() {
            return successCount == scenarioCount ? 100
                    : Math.min(100, wilsonCenter() + wilsonHalfWidth());
        }

        // The Wilson interval. Unlike the usual "plus or minus", it stays right near 0 and
        // 100 %: 300 successes out of 300 give "from 98.7 %", not "100 % for sure".
        private double wilsonCenter() {
            double squared = DEVIATIONS_FOR_95_PERCENT * DEVIATIONS_FOR_95_PERCENT;
            return 100 * (successCount + squared / 2) / (scenarioCount + squared);
        }

        private double wilsonHalfWidth() {
            if (scenarioCount == 0) {
                return 100;
            }
            double squared = DEVIATIONS_FOR_95_PERCENT * DEVIATIONS_FOR_95_PERCENT;
            double failures = scenarioCount - successCount;
            return 100 * DEVIATIONS_FOR_95_PERCENT
                    * Math.sqrt((double) successCount * failures / scenarioCount + squared / 4)
                    / (scenarioCount + squared);
        }

        private String outOf() {
            return successCount + "/" + scenarioCount;
        }
    }

    /**
     * What the drones did after the coverage threshold, where a mission with no wreck is already
     * a success: the operator sees what the last percents cost, and may lower the stop coverage.
     *
     * @param thresholdPercent    the coverage threshold of the mission
     * @param meanCoveragePercent the mean coverage at the end of these scenarios
     * @param meanExtraSeconds    the mean time between the return the fleet could have had at the
     *                            threshold and its real return
     */
    public record SearchAfterThreshold(double thresholdPercent, double meanCoveragePercent,
                                       double meanExtraSeconds) {}

    public Score {
        Objects.requireNonNull(wreckFound, "wreckFound");
        Objects.requireNonNull(noWreckThresholdReached, "noWreckThresholdReached");
        Objects.requireNonNull(estimatedTimeSeconds, "estimatedTimeSeconds");
        Objects.requireNonNull(meanTimeSeconds, "meanTimeSeconds");
        Objects.requireNonNull(searchAfterThreshold, "searchAfterThreshold");
        Objects.requireNonNull(meanNoWreckCoveragePercent, "meanNoWreckCoveragePercent");
        Objects.requireNonNull(meanDronesLaunched, "meanDronesLaunched");
        Objects.requireNonNull(meanHoursInWater, "meanHoursInWater");
    }

    /**
     * The score from the results of every scenario of the common set.
     *
     * @throws IllegalArgumentException if there is no result, or if {@code mission} has no limit
     *                                  time
     */
    public static Score of(Mission mission, List<SimulationResult> results) {
        if (results.isEmpty()) {
            throw new IllegalArgumentException("a score needs at least one scenario");
        }
        double limitTimeSeconds = mission.limitTime()
                .orElseThrow(() -> new IllegalArgumentException(
                        "a score needs a mission with a limit time"))
                .toMillis() / 1000.0;
        List<SimulationResult> successes = results.stream()
                .filter(result -> isSuccess(result, limitTimeSeconds))
                .toList();
        double[] sortedTimes = successes.stream()
                .flatMapToDouble(result -> result.estimatedMissionEndSeconds().stream())
                .sorted()
                .toArray();
        List<SimulationResult> noWreckRuns = results.stream()
                .filter(result -> !result.wreckPresent())
                .filter(result ->
                        result.end().reason() != EndReason.CONFIGURATION_NOT_POSSIBLE)
                .toList();
        List<ResourcesUsed> resources = results.stream()
                .flatMap(result -> result.resourcesUsed().stream())
                .toList();
        return new Score(share(results, successes, true), share(results, successes, false),
                timeOfNineOutOfTen(sortedTimes), Arrays.stream(sortedTimes).average(),
                searchAfterThreshold(mission, successes),
                noWreckRuns.stream().mapToDouble(SimulationResult::coveragePercent).average(),
                results.stream().mapToLong(SimulationResult::lostDroneCount).average()
                        .orElseThrow(),
                resources.stream().mapToInt(ResourcesUsed::dronesLaunched).average(),
                resources.stream().mapToDouble(ResourcesUsed::hoursInWater).average());
    }

    /** Every scenario of the common set, with a wreck or not. */
    private Share total() {
        return new Share(wreckFound.successCount() + noWreckThresholdReached.successCount(),
                wreckFound.scenarioCount() + noWreckThresholdReached.scenarioCount());
    }

    public int scenarioCount() {
        return total().scenarioCount();
    }

    public int successCount() {
        return total().successCount();
    }

    /** The mission success probability, from 0 to 100. */
    public double successPercent() {
        return total().percent();
    }

    /** One line for the log, starting with the mission success probability. */
    public String describe() {
        Share total = total();
        String afterThreshold = searchAfterThreshold
                .filter(search -> search.meanExtraSeconds() > 0)
                .map(search -> String.format(Locale.ROOT,
                        " | after %.1f %% of coverage: %.1f h more, up to %.1f %%",
                        search.thresholdPercent(), search.meanExtraSeconds() / SECONDS_PER_HOUR,
                        search.meanCoveragePercent()))
                .orElse("");
        return String.format(Locale.ROOT, "mission success probability %.1f %% (%s scenarios,"
                        + " between %.1f and %.1f %% at 95 %% confidence)"
                        + " | wreck found %s | no wreck: coverage threshold reached %s,"
                        + " mean coverage %s"
                        + " | estimated time %s (mean %s)%s"
                        + " | drones lost %.2f | drones launched %s | %s in the water",
                total.percent(), total.outOf(), total.lowestPercent(), total.highestPercent(),
                wreckFound.outOf(), noWreckThresholdReached.outOf(),
                oneDecimal(meanNoWreckCoveragePercent, 1, " %"),
                oneDecimal(estimatedTimeSeconds, SECONDS_PER_HOUR, " h"),
                oneDecimal(meanTimeSeconds, SECONDS_PER_HOUR, " h"), afterThreshold,
                meanLostDrones, oneDecimal(meanDronesLaunched, 1, ""),
                oneDecimal(meanHoursInWater, 1, " h"));
    }

    // The limit time covers the whole mission (ADR-0014): a wreck found, but a drone recovered
    // after the limit time, is a failure. A fleet lost after the coverage threshold has no
    // return, but its answer was known: still a success, and the lost drones show the price.
    private static boolean isSuccess(SimulationResult result, double limitTimeSeconds) {
        OptionalDouble missionEnd = result.estimatedMissionEndSeconds();
        return result.isSuccess() && (missionEnd.isEmpty()
                || missionEnd.getAsDouble() <= limitTimeSeconds + TIME_TOLERANCE_SECONDS);
    }

    private static Share share(List<SimulationResult> results, List<SimulationResult> successes,
                               boolean wreckPresent) {
        return new Share(count(successes, wreckPresent), count(results, wreckPresent));
    }

    private static int count(List<SimulationResult> results, boolean wreckPresent) {
        return (int) results.stream()
                .filter(result -> result.wreckPresent() == wreckPresent)
                .count();
    }

    // The smallest time that at least 9 times out of 10 do not exceed. In whole numbers:
    // 0.9 x 10 is not always 9 as a double.
    private static OptionalDouble timeOfNineOutOfTen(double[] sortedTimes) {
        if (sortedTimes.length == 0) {
            return OptionalDouble.empty();
        }
        int rank = (int) ((9L * sortedTimes.length + 9) / 10);
        return OptionalDouble.of(sortedTimes[rank - 1]);
    }

    // Only the successes with no wreck: a wreck found after the threshold is what the search
    // went on for, not a cost. Not the ones that lost a drone after the threshold either: with
    // one drone less to recover, the real return cannot be compared with the possible one.
    private static Optional<SearchAfterThreshold> searchAfterThreshold(
            Mission mission, List<SimulationResult> successes) {
        List<SimulationResult> noWreckSuccesses = successes.stream()
                .filter(result -> !result.wreckPresent())
                .filter(result -> result.estimatedMissionEndSeconds().isPresent())
                .filter(result -> possibleReturnSeconds(result).isPresent())
                .filter(result -> !lostDroneAfterThreshold(result))
                .toList();
        if (noWreckSuccesses.isEmpty()) {
            return Optional.empty();
        }
        double meanCoverage = noWreckSuccesses.stream()
                .mapToDouble(SimulationResult::coveragePercent).average().orElseThrow();
        double meanExtra = noWreckSuccesses.stream()
                .mapToDouble(result -> result.estimatedMissionEndSeconds().getAsDouble()
                        - possibleReturnSeconds(result).getAsDouble())
                .average().orElseThrow();
        return Optional.of(new SearchAfterThreshold(
                mission.coverageGoals().thresholdPercent(), meanCoverage, meanExtra));
    }

    private static OptionalDouble possibleReturnSeconds(SimulationResult result) {
        return result.thresholdReached().isPresent()
                ? result.thresholdReached().get().estimatedMissionEndSeconds()
                : OptionalDouble.empty();
    }

    private static boolean lostDroneAfterThreshold(SimulationResult result) {
        double thresholdAtSeconds = result.thresholdReached().orElseThrow().atSeconds();
        return result.events().stream().anyMatch(event ->
                event instanceof DroneLost lost && lost.atSeconds() > thresholdAtSeconds);
    }

    private static String oneDecimal(OptionalDouble value, double divisor, String unit) {
        return value.isPresent()
                ? String.format(Locale.ROOT, "%.1f%s", value.getAsDouble() / divisor, unit)
                : "-";
    }
}
