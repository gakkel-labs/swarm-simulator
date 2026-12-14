package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.LossCause;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import fr.gakkel.swarmsimulator.swarmserver.simulation.ThresholdReached;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ScoringSummaryTest {

    private static final ScoringSummary.Threshold NO_THRESHOLD = new ScoringSummary.Threshold(
            0, 0, OptionalDouble.empty(), OptionalDouble.empty());

    private static SimulationResult result(EndReason reason, double endSeconds, int lostDrones) {
        List<SimulationEvent> events = new ArrayList<>();
        for (int lost = 0; lost < lostDrones; lost++) {
            events.add(new DroneLost(UUID.randomUUID(), LossCause.LOSS_RISK, 10.0));
        }
        RunEnded end = new RunEnded(reason, endSeconds);
        events.add(end);
        return new SimulationResult(end, events, true, 0, Optional.empty(),
                OptionalDouble.empty(), Optional.empty());
    }

    @Test
    void of_countsDetectionsAndAveragesTheirTimeAndTheLostDrones() {
        // Two detections (after 1 h and 3 h), two misses, 4 drones lost in all.
        List<SimulationResult> results = List.of(
                result(EndReason.TARGET_DETECTED, 3600, 0),
                result(EndReason.TARGET_DETECTED, 10800, 1),
                result(EndReason.LIMIT_TIME_REACHED, 57600, 3),
                result(EndReason.NO_DRONE_LEFT, 20000, 0));

        ScoringSummary summary = ScoringSummary.of(results);

        assertThat(summary.simulationCount()).isEqualTo(4);
        assertThat(summary.detectedCount()).isEqualTo(2);
        assertThat(summary.detectionRate()).isEqualTo(0.5);
        assertThat(summary.meanDetectionTimeSeconds()).hasValue(7200.0);
        assertThat(summary.meanLostDronesPerSimulation()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void of_noDetection_hasNoMeanDetectionTime() {
        ScoringSummary summary =
                ScoringSummary.of(List.of(result(EndReason.LIMIT_TIME_REACHED, 57600, 0)));

        assertThat(summary.detectedCount()).isZero();
        assertThat(summary.meanDetectionTimeSeconds()).isEmpty();
    }

    @Test
    void describe_givesPercentagesAndHoursForTheLog() {
        ScoringSummary summary = ScoringSummary.of(List.of(
                result(EndReason.TARGET_DETECTED, 3600, 0),
                result(EndReason.LIMIT_TIME_REACHED, 57600, 1),
                result(EndReason.LIMIT_TIME_REACHED, 57600, 0),
                result(EndReason.LIMIT_TIME_REACHED, 57600, 0)));

        assertThat(summary.describe()).isEqualTo("wreck detected 1/4 (25.0 %) | not detected 3 "
                + "(75.0 %) | mean detection time 1.0 h | drones lost 0.25 per simulation"
                + " | mean mission time - | mean coverage 0.0 %"
                + " | coverage threshold reached 0/3 with no detection, mean time -"
                + " (mission could end at -)"
                + " | drones launched -"
                + " | - in the water");
    }

    @Test
    void of_runsWithADroneCarrier_averageTheMissionTimeTheCoverageAndTheResources() {
        // The mission ends with the last recovery, after the detection (ADR-0014).
        RunEnded detected = new RunEnded(EndReason.TARGET_DETECTED, 3600);
        RunEnded allBack = new RunEnded(EndReason.ALL_DRONES_BACK, 30000);
        List<SimulationResult> results = List.of(
                new SimulationResult(detected, List.of(detected), true, 30, Optional.empty(),
                        OptionalDouble.of(7200), Optional.of(new ResourcesUsed(2, 4.0))),
                new SimulationResult(allBack, List.of(allBack), true, 50, Optional.empty(),
                        OptionalDouble.of(36000), Optional.of(new ResourcesUsed(3, 24.0))));

        ScoringSummary summary = ScoringSummary.of(results);

        assertThat(summary.meanMissionTimeSeconds()).hasValue(21600.0);
        assertThat(summary.meanCoveragePercent()).hasValue(40.0);
        assertThat(summary.meanDronesLaunched()).hasValue(2.5);
        assertThat(summary.meanHoursInWater()).hasValue(14.0);
        assertThat(summary.describe()).endsWith(
                "| mean coverage 40.0 %"
                        + " | coverage threshold reached 0/1 with no detection, mean time -"
                        + " (mission could end at -) | drones launched 2.5"
                        + " | 14.0 h in the water");
        assertThat(summary.describe()).contains("| mean mission time 6.0 h |");
    }

    @Test
    void of_configurationNotPossible_isNeverDetectedAndHasNoMissionTime() {
        ScoringSummary summary = ScoringSummary.of(List.of(
                SimulationResult.configurationNotPossible(true),
                SimulationResult.configurationNotPossible(true)));

        assertThat(summary.detectedCount()).isZero();
        assertThat(summary.meanMissionTimeSeconds()).isEmpty();
    }

    @Test
    void describe_noDetection_saysThereIsNoDetectionTime() {
        ScoringSummary summary =
                ScoringSummary.of(List.of(result(EndReason.LIMIT_TIME_REACHED, 57600, 0)));

        assertThat(summary.describe()).contains("mean detection time -");
    }

    private static ScoringSummary summary(int simulationCount, int detectedCount,
                                          OptionalDouble meanDetectionTimeSeconds,
                                          double meanLostDrones,
                                          OptionalDouble meanMissionTimeSeconds) {
        return new ScoringSummary(simulationCount, detectedCount, meanDetectionTimeSeconds,
                meanLostDrones, meanMissionTimeSeconds, OptionalDouble.of(50),
                NO_THRESHOLD, OptionalDouble.empty(), OptionalDouble.empty());
    }

    @Test
    void of_thresholdReachedInSomeRuns_averagesItsTimeOverTheseRuns() {
        List<SimulationResult> results = List.of(
                resultWithThreshold(Optional.of(
                        new ThresholdReached(7200, OptionalDouble.of(10800)))),
                resultWithThreshold(Optional.of(
                        new ThresholdReached(14400, OptionalDouble.of(18000)))),
                resultWithThreshold(Optional.empty()));

        ScoringSummary summary = ScoringSummary.of(results);

        assertThat(summary.threshold().reachedCount()).isEqualTo(2);
        assertThat(summary.threshold().meanTimeSeconds()).hasValue(10800.0);
        assertThat(summary.threshold().meanMissionTimeSeconds()).hasValue(14400.0);
        assertThat(summary.describe()).contains(
                "| coverage threshold reached 2/3 with no detection,"
                + " mean time 3.0 h (mission could end at 4.0 h) |");
    }

    @Test
    void of_wreckDetected_leavesTheRunOutOfTheThreshold() {
        // A detection stops the run, most often before the threshold: counted as "not reached",
        // it would make the best fleets look slow.
        RunEnded detected = new RunEnded(EndReason.TARGET_DETECTED, 9000);
        List<SimulationResult> results = List.of(
                new SimulationResult(detected, List.of(detected), true, 96,
                        Optional.of(new ThresholdReached(8000, OptionalDouble.of(9999))),
                        OptionalDouble.of(10800), Optional.empty()),
                resultWithThreshold(Optional.of(
                        new ThresholdReached(7200, OptionalDouble.of(10800)))));

        ScoringSummary.Threshold threshold = ScoringSummary.of(results).threshold();

        assertThat(threshold.reachedCount()).isEqualTo(1);
        assertThat(threshold.undetectedCount()).isEqualTo(1);
        assertThat(threshold.meanTimeSeconds()).hasValue(7200.0);
    }

    private static SimulationResult resultWithThreshold(Optional<ThresholdReached> threshold) {
        RunEnded allBack = new RunEnded(EndReason.ALL_DRONES_BACK, 36000);
        return new SimulationResult(allBack, List.of(allBack), false, 96, threshold,
                OptionalDouble.of(39600), Optional.empty());
    }

    @Test
    void of_configurationNotPossible_hasNoCoverageToAverage() {
        ScoringSummary summary = ScoringSummary.of(
                List.of(SimulationResult.configurationNotPossible(false)));

        assertThat(summary.meanCoveragePercent()).isEmpty();
        assertThat(summary.threshold().undetectedCount()).isZero();
        assertThat(summary.describe()).contains("| mean coverage - |");
    }

    @Test
    void constructor_moreDetectionsThanSimulations_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> summary(4, 6, OptionalDouble.of(10), 0,
                OptionalDouble.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_noSimulation_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> summary(0, 0, OptionalDouble.empty(), 0,
                OptionalDouble.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_negativeLostDrones_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> summary(1, 0, OptionalDouble.empty(), -1,
                OptionalDouble.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-5, 250, Double.NaN})
    void constructor_impossibleCoverage_throwsIllegalArgumentException(double coveragePercent) {
        assertThatThrownBy(() -> new ScoringSummary(1, 0, OptionalDouble.empty(), 0,
                OptionalDouble.empty(), OptionalDouble.of(coveragePercent),
                NO_THRESHOLD, OptionalDouble.empty(), OptionalDouble.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("coverage");
    }

    @Test
    void constructor_noDetectionTimeObject_throwsNullPointerException() {
        assertThatThrownBy(() -> summary(1, 0, null, 0, OptionalDouble.empty()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_noMissionTimeObject_throwsNullPointerException() {
        assertThatThrownBy(() -> summary(1, 0, OptionalDouble.empty(), 0, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void of_noResult_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> ScoringSummary.of(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
