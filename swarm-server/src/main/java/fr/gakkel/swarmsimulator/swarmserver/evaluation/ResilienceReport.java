package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageMap;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.Score.Share;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * How a fleet configuration holds up when it loses drones (#234, ADR-0027). For each loss case,
 * the runs with losses are compared pair by pair with their twin without loss: the same
 * scenario, the same seed. The report counts the <b>broken successes</b>, the scenarios that
 * succeed without loss and fail with it: the difficulty of each scenario cancels out, so this
 * count is far less noisy than the gap between two success rates.
 *
 * @param withoutLoss                    the success of the runs without loss
 * @param meanCoverageWithoutLossPercent their mean coverage of the search area
 * @param rows                           one row for each loss case, in order
 */
public record ResilienceReport(int fleetDroneCount, Share withoutLoss,
                               double meanCoverageWithoutLossPercent, List<Row> rows) {

    // The legend of the map of coverage lost: points of coverage lost by a block.
    private static final double SMALL_DROP_POINTS = 5;
    private static final double MEDIUM_DROP_POINTS = 20;
    private static final double LARGE_DROP_POINTS = 50;

    public ResilienceReport {
        Objects.requireNonNull(withoutLoss, "withoutLoss");
        rows = List.copyOf(Objects.requireNonNull(rows, "rows"));
    }

    /**
     * One loss case. Every value is empty when the case was not run: the fleet cannot lose that
     * many drones and keep one, or the fleet configuration is not possible.
     *
     * @param withLoss               the success of the runs with the losses
     * @param brokenSuccesses        among the successes without loss, those that fail with it
     * @param fixedFailures          failures without loss that succeed with it, by chance: the
     *                               search took another path
     * @param dropPerLostDronePoints the success lost, in points, divided by the mean number of
     *                               drones really lost: a loss that could not happen costs
     *                               nothing; empty when no drone was lost
     * @param coverageLost           the coverage each block lost, in points (mean of the runs)
     * @param lossesNotPossible      losses that did not happen: no drone was in the water during
     *                               their window
     */
    public record Row(LossCase lossCase, Optional<Share> withLoss,
                      Optional<Share> brokenSuccesses, long fixedFailures,
                      OptionalDouble meanCoveragePercent, OptionalDouble dropPerLostDronePoints,
                      Optional<CoverageMap> coverageLost, long lossesNotPossible) {

        public Row {
            Objects.requireNonNull(lossCase, "lossCase");
            Objects.requireNonNull(withLoss, "withLoss");
            Objects.requireNonNull(brokenSuccesses, "brokenSuccesses");
            Objects.requireNonNull(meanCoveragePercent, "meanCoveragePercent");
            Objects.requireNonNull(dropPerLostDronePoints, "dropPerLostDronePoints");
            Objects.requireNonNull(coverageLost, "coverageLost");
        }

        static Row notRun(LossCase lossCase) {
            return new Row(lossCase, Optional.empty(), Optional.empty(), 0,
                    OptionalDouble.empty(), OptionalDouble.empty(), Optional.empty(), 0);
        }
    }

    /**
     * Builds the report from the runs of each scenario.
     *
     * @param lossCases        every case asked, also those the fleet cannot take
     * @param limitTimeSeconds the limit time of the mission: a run that ends after it fails
     */
    public static ResilienceReport of(List<LossCase> lossCases, int fleetDroneCount,
                                      double limitTimeSeconds,
                                      List<ScenarioResilience> scenarios) {
        if (scenarios.isEmpty()) {
            throw new IllegalArgumentException("a resilience report needs at least one scenario");
        }
        List<SimulationResult> withoutLossRuns =
                scenarios.stream().map(ScenarioResilience::withoutLoss).toList();
        Share withoutLoss = successShare(withoutLossRuns, limitTimeSeconds);
        List<Row> rows = new ArrayList<>(lossCases.size());
        for (LossCase lossCase : lossCases) {
            List<ScenarioResilience> run = scenarios.stream()
                    .filter(scenario -> scenario.withLosses().containsKey(lossCase))
                    .toList();
            rows.add(run.isEmpty() ? Row.notRun(lossCase)
                    : row(lossCase, run, limitTimeSeconds));
        }
        return new ResilienceReport(fleetDroneCount, withoutLoss,
                meanCoverage(withoutLossRuns), rows);
    }

    private static Row row(LossCase lossCase, List<ScenarioResilience> scenarios,
                           double limitTimeSeconds) {
        List<SimulationResult> withoutLossRuns =
                scenarios.stream().map(ScenarioResilience::withoutLoss).toList();
        List<SimulationResult> withLossRuns = scenarios.stream()
                .map(scenario -> scenario.withLosses().get(lossCase))
                .toList();
        int successesWithoutLoss = 0;
        int broken = 0;
        int fixed = 0;
        for (int index = 0; index < scenarios.size(); index++) {
            boolean before = Score.isSuccess(withoutLossRuns.get(index), limitTimeSeconds);
            boolean after = Score.isSuccess(withLossRuns.get(index), limitTimeSeconds);
            if (before) {
                successesWithoutLoss++;
                if (!after) {
                    broken++;
                }
            } else if (after) {
                fixed++;
            }
        }
        Share withLoss = successShare(withLossRuns, limitTimeSeconds);
        Share withoutLoss = successShare(withoutLossRuns, limitTimeSeconds);
        long lossesHappened = withLossRuns.stream()
                .mapToLong(SimulationResult::forcedLossCount).sum();
        long lossesAsked = (long) lossCase.droneCount() * withLossRuns.size();
        double meanDronesLost = (double) lossesHappened / withLossRuns.size();
        return new Row(lossCase, Optional.of(withLoss),
                Optional.of(new Share(broken, successesWithoutLoss)), fixed,
                OptionalDouble.of(meanCoverage(withLossRuns)),
                meanDronesLost > 0
                        ? OptionalDouble.of((withoutLoss.percent() - withLoss.percent())
                                / meanDronesLost)
                        : OptionalDouble.empty(),
                meanMap(withoutLossRuns).flatMap(before ->
                        meanMap(withLossRuns).map(before::minus)),
                lossesAsked - lossesHappened);
    }

    private static Share successShare(List<SimulationResult> runs, double limitTimeSeconds) {
        int successes = (int) runs.stream()
                .filter(run -> Score.isSuccess(run, limitTimeSeconds))
                .count();
        return new Share(successes, runs.size());
    }

    private static double meanCoverage(List<SimulationResult> runs) {
        return runs.stream().mapToDouble(SimulationResult::coveragePercent).average()
                .orElseThrow();
    }

    private static Optional<CoverageMap> meanMap(List<SimulationResult> runs) {
        List<CoverageMap> maps = runs.stream()
                .flatMap(run -> run.coverageMap().stream())
                .toList();
        return maps.isEmpty() ? Optional.empty() : Optional.of(CoverageMap.mean(maps));
    }

    /** The report as text, one line for each case, then a map for each profile. */
    public String describe() {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT,
                "without loss: success %s, mean coverage %.1f %%%n", share(withoutLoss),
                meanCoverageWithoutLossPercent));
        for (Row row : rows) {
            text.append(describe(row)).append(System.lineSeparator());
        }
        for (ForcedLossProfile profile : ForcedLossProfile.values()) {
            rows.stream()
                    .filter(row -> row.lossCase().profile() == profile)
                    .filter(row -> row.coverageLost().isPresent())
                    .reduce((first, second) -> second)
                    .ifPresent(row -> text.append(drawMap(row)));
        }
        return text.toString();
    }

    private String describe(Row row) {
        LossCase lossCase = row.lossCase();
        String what = lossCase.profile().settingName() + ", " + drones(lossCase.droneCount())
                + " lost";
        if (row.withLoss().isEmpty()) {
            return what + ": not run, " + (lossCase.fitsFleetOf(fleetDroneCount)
                    ? "the fleet configuration is not possible"
                    : "the fleet has " + drones(fleetDroneCount));
        }
        Share broken = row.brokenSuccesses().orElseThrow();
        return String.format(Locale.ROOT, "%s (%.0f %% of the fleet): success %s, broken %d/%d"
                        + " (%.1f %%, margin of error: %.1f to %.1f %%), fixed %d,"
                        + " mean coverage %.1f %%, drop %s points per lost drone,"
                        + " losses not possible %d",
                what, 100.0 * lossCase.droneCount() / fleetDroneCount,
                share(row.withLoss().orElseThrow()), broken.successCount(),
                broken.scenarioCount(), broken.percent(), broken.lowestPercent(),
                broken.highestPercent(), row.fixedFailures(),
                row.meanCoveragePercent().orElseThrow(),
                dropText(row.dropPerLostDronePoints()), row.lossesNotPossible());
    }

    // North at the top, as on a sea chart.
    private static String drawMap(Row row) {
        CoverageMap lost = row.coverageLost().orElseThrow();
        StringBuilder map = new StringBuilder(String.format(Locale.ROOT,
                "coverage lost, %s, %s (North at the top; '.' %.0f to %.0f points,"
                        + " 'o' %.0f to %.0f, '#' %.0f or more):%n",
                row.lossCase().profile().settingName(), drones(row.lossCase().droneCount()),
                SMALL_DROP_POINTS, MEDIUM_DROP_POINTS, MEDIUM_DROP_POINTS, LARGE_DROP_POINTS,
                LARGE_DROP_POINTS));
        for (int mapRow = lost.rows() - 1; mapRow >= 0; mapRow--) {
            map.append("  ");
            for (int column = 0; column < lost.columns(); column++) {
                map.append(symbol(lost.percentAt(column, mapRow)));
            }
            map.append(System.lineSeparator());
        }
        return map.toString();
    }

    private static String dropText(OptionalDouble dropPoints) {
        return dropPoints.isPresent()
                ? String.format(Locale.ROOT, "%.1f", dropPoints.getAsDouble())
                : "-";
    }

    private static char symbol(double dropPoints) {
        if (dropPoints >= LARGE_DROP_POINTS) {
            return '#';
        }
        if (dropPoints >= MEDIUM_DROP_POINTS) {
            return 'o';
        }
        return dropPoints >= SMALL_DROP_POINTS ? '.' : ' ';
    }

    private static String share(Share share) {
        return String.format(Locale.ROOT, "%.1f %% (%d/%d, margin of error: %.1f to %.1f %%)",
                share.percent(), share.successCount(), share.scenarioCount(),
                share.lowestPercent(), share.highestPercent());
    }

    private static String drones(int count) {
        return count + (count == 1 ? " drone" : " drones");
    }
}
