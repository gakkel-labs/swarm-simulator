package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.LossCause;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import fr.gakkel.swarmsimulator.swarmserver.simulation.ThresholdReached;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ScoreTest {

    private static final double HOUR = 3600.0;

    /** 12 hours, a coverage threshold of 95 %. */
    static final Mission MISSION = new Mission(new SearchArea(2000, 2000), 1000,
            LossRiskLevel.NONE, Optional.empty(), Optional.of(Duration.ofHours(12)));

    static SimulationResult result(EndReason reason, boolean wreckPresent,
                                           double coveragePercent,
                                           Optional<ThresholdReached> threshold,
                                           double missionEndHours, int lostDrones) {
        List<SimulationEvent> events = new ArrayList<>();
        for (int lost = 0; lost < lostDrones; lost++) {
            events.add(new DroneLost(new UUID(0, lost), LossCause.LOSS_RISK, 10.0));
        }
        RunEnded end = new RunEnded(reason, (missionEndHours - 1) * HOUR);
        events.add(end);
        return new SimulationResult(end, events, wreckPresent, coveragePercent, threshold,
                OptionalDouble.of(missionEndHours * HOUR),
                Optional.of(new ResourcesUsed(10, 8 * missionEndHours)), Optional.empty());
    }

    static SimulationResult wreckFound(double missionEndHours) {
        return result(EndReason.TARGET_DETECTED, true, 40, Optional.empty(), missionEndHours, 0);
    }

    static SimulationResult wreckMissed() {
        return result(EndReason.ALL_DRONES_BACK, true, 60, Optional.empty(), 12, 0);
    }

    private static SimulationResult thresholdReached(double possibleEndHours, double missionEndHours,
                                                 double coveragePercent) {
        return result(EndReason.STOP_COVERAGE_REACHED, false, coveragePercent,
                Optional.of(new ThresholdReached((possibleEndHours - 1) * HOUR,
                        OptionalDouble.of(possibleEndHours * HOUR))), missionEndHours, 0);
    }

    private static SimulationResult thresholdNotReached(double coveragePercent) {
        return result(EndReason.ALL_DRONES_BACK, false, coveragePercent, Optional.empty(), 12, 0);
    }

    private static Score score(SimulationResult... results) {
        return Score.of(MISSION, List.of(results));
    }

    @Nested
    class SuccessProbability {

        @Test
        void of_smallScenarioSet_isTheShareOfSuccessfulScenarios() {
            Score score = score(wreckFound(5), wreckFound(6), wreckMissed(),
                    thresholdReached(8, 10, 99), thresholdNotReached(52));

            assertThat(score.scenarioCount()).isEqualTo(5);
            assertThat(score.successCount()).isEqualTo(3);
            assertThat(score.successPercent()).isCloseTo(60.0, within(1e-9));
        }

        @Test
        void of_wreckAndNoWreckScenarios_countsTheSuccessesOfEach() {
            Score score = score(wreckFound(5), wreckFound(6), wreckMissed(),
                    thresholdReached(8, 10, 99), thresholdNotReached(52));

            assertThat(score.wreckFound()).isEqualTo(new Score.Share(2, 3));
            assertThat(score.noWreckThresholdReached()).isEqualTo(new Score.Share(1, 2));
        }

        @Test
        void of_limitTimeReached_isAFailure() {
            SimulationResult tooLate = result(EndReason.LIMIT_TIME_REACHED, true, 60,
                    Optional.empty(), 12, 0);

            assertThat(score(tooLate).successCount()).isZero();
        }

        @Test
        void of_lastRecoveryAfterTheLimitTime_isAFailure() {
            // The limit time covers the whole mission, recovery included (ADR-0014).
            assertThat(score(wreckFound(12.1)).successCount()).isZero();
            assertThat(score(thresholdReached(9, 12.1, 99)).successCount()).isZero();
        }

        @Test
        void of_lastRecoveryExactlyAtTheLimitTime_isASuccess() {
            assertThat(score(wreckFound(12)).successCount()).isEqualTo(1);
        }

        @Test
        void of_wholeFleetLostAfterTheThreshold_isASuccessWithNoTime() {
            // The answer was known at the threshold. Nobody came back: there is no return time.
            SimulationResult fleetLost = new SimulationResult(
                    new RunEnded(EndReason.NO_DRONE_LEFT, 9 * HOUR),
                    List.of(new RunEnded(EndReason.NO_DRONE_LEFT, 9 * HOUR)), false, 97,
                    Optional.of(new ThresholdReached(7 * HOUR, OptionalDouble.of(8 * HOUR))),
                    OptionalDouble.empty(), Optional.of(new ResourcesUsed(10, 80)),
                    Optional.empty());

            Score score = score(fleetLost);

            assertThat(score.successCount()).isEqualTo(1);
            assertThat(score.estimatedTimeSeconds()).isEmpty();
            assertThat(score.searchAfterThreshold()).isEmpty();
        }

        @Test
        void of_configurationNotPossible_isZeroPercent() {
            Score score = score(SimulationResult.configurationNotPossible(true),
                    SimulationResult.configurationNotPossible(false));

            assertThat(score.successPercent()).isZero();
            assertThat(score.estimatedTimeSeconds()).isEmpty();
            assertThat(score.meanHoursInWater()).isEmpty();
        }
    }

    @Nested
    class MarginOfError {

        private static Score.Share share(int successCount, int scenarioCount) {
            return new Score.Share(successCount, scenarioCount);
        }

        @Test
        void margin_240Of300_isBetween75And84Percent() {
            // Computed apart, from the textbook formula of the Wilson interval.
            assertThat(share(240, 300).lowestPercent()).isCloseTo(75.1, within(0.05));
            assertThat(share(240, 300).highestPercent()).isCloseTo(84.1, within(0.05));
        }

        @Test
        void margin_moreScenarios_isNarrower() {
            assertThat(share(800, 1000).lowestPercent())
                    .isGreaterThan(share(80, 100).lowestPercent());
            assertThat(share(800, 1000).highestPercent())
                    .isLessThan(share(80, 100).highestPercent());
        }

        @Test
        void margin_everyScenarioSucceeds_doesNotPromise100Percent() {
            // 300 successes out of 300 do not prove that the fleet never fails.
            assertThat(share(300, 300).lowestPercent()).isBetween(98.0, 99.0);
            assertThat(share(300, 300).highestPercent()).isEqualTo(100.0);
        }

        @Test
        void margin_noScenarioSucceeds_staysFromZero() {
            assertThat(share(0, 300).lowestPercent()).isZero();
            assertThat(share(0, 300).highestPercent()).isBetween(1.0, 2.0);
        }

        @Test
        void constructor_moreSuccessesThanScenarios_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> share(4, 3)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class EstimatedTime {

        @Test
        void estimatedTime_isTheTimeUnderWhichNineSuccessesOutOfTenEnd() {
            // Successes that end after 1, 2... 10 hours: 9 of them are back after 9 hours.
            List<SimulationResult> results = new ArrayList<>(IntStream.rangeClosed(1, 10)
                    .mapToObj(hours -> wreckFound(hours)).toList());
            Collections.reverse(results);

            Score score = Score.of(MISSION, results);

            assertThat(score.estimatedTimeSeconds()).hasValue(9 * HOUR);
            assertThat(score.meanTimeSeconds()).hasValue(5.5 * HOUR);
        }

        @Test
        void estimatedTime_failures_doNotCount() {
            Score score = score(wreckFound(4), wreckMissed(), thresholdNotReached(52));

            assertThat(score.estimatedTimeSeconds()).hasValue(4 * HOUR);
            assertThat(score.meanTimeSeconds()).hasValue(4 * HOUR);
        }

        @Test
        void estimatedTime_noWreck_isTheRealReturnOfTheFleet() {
            // The mission was already a success at 95 %, but the drones went on to 99 %.
            assertThat(score(thresholdReached(8, 11, 99)).estimatedTimeSeconds())
                    .hasValue(11 * HOUR);
        }

        @Test
        void estimatedTime_noSuccess_isEmpty() {
            Score score = score(wreckMissed());

            assertThat(score.estimatedTimeSeconds()).isEmpty();
            assertThat(score.meanTimeSeconds()).isEmpty();
        }
    }

    @Nested
    class SearchAfterTheThreshold {

        @Test
        void of_thresholdReached_givesWhatTheLastPercentsCost() {
            Score score = score(thresholdReached(8, 11, 99), thresholdReached(9, 10, 97),
                    wreckFound(3), thresholdNotReached(52));

            assertThat(score.searchAfterThreshold()).contains(
                    new Score.SearchAfterThreshold(95, 98, 2 * HOUR));
        }

        @Test
        void of_droneLostAfterTheThreshold_isLeftOut() {
            // One drone less to recover makes the real return earlier: the gap would be wrong.
            SimulationResult lostAfterwards = withDroneLostAt(7.5 * HOUR);

            assertThat(score(lostAfterwards).searchAfterThreshold()).isEmpty();
            assertThat(score(lostAfterwards, thresholdReached(9, 10, 97)).searchAfterThreshold())
                    .contains(new Score.SearchAfterThreshold(95, 97, HOUR));
        }

        @Test
        void of_droneLostBeforeTheThreshold_counts() {
            assertThat(score(withDroneLostAt(2 * HOUR)).searchAfterThreshold())
                    .contains(new Score.SearchAfterThreshold(95, 99, 2 * HOUR));
        }

        // The threshold is reached after 7 hours, with a return possible after 8.
        private static SimulationResult withDroneLostAt(double lostAtSeconds) {
            RunEnded end = new RunEnded(EndReason.STOP_COVERAGE_REACHED, 9 * HOUR);
            return new SimulationResult(end,
                    List.of(new DroneLost(new UUID(0, 1), LossCause.LOSS_RISK, lostAtSeconds),
                            end),
                    false, 99,
                    Optional.of(new ThresholdReached(7 * HOUR, OptionalDouble.of(8 * HOUR))),
                    OptionalDouble.of(10 * HOUR), Optional.of(new ResourcesUsed(10, 80)),
                    Optional.empty());
        }

        @Test
        void describe_searchStoppedAtTheThreshold_doesNotShowThisPart() {
            assertThat(score(thresholdReached(8, 8, 95)).describe())
                    .doesNotContain("of coverage:");
        }

        @Test
        void of_thresholdNeverReached_isEmpty() {
            assertThat(score(wreckFound(3), thresholdNotReached(52)).searchAfterThreshold())
                    .isEmpty();
        }
    }

    @Nested
    class NextToTheScore {

        @Test
        void of_everyScenario_averagesTheLostDronesAndTheResources() {
            Score score = score(
                    result(EndReason.TARGET_DETECTED, true, 40, Optional.empty(), 5, 1),
                    result(EndReason.ALL_DRONES_BACK, true, 60, Optional.empty(), 10, 2));

            assertThat(score.meanLostDrones()).isEqualTo(1.5);
            assertThat(score.meanDronesLaunched()).hasValue(10.0);
            assertThat(score.meanHoursInWater()).hasValue(60.0);
        }

        @Test
        void of_noWreckScenarios_averagesTheirCoverage() {
            // A detection stops the search early: its coverage would say nothing of the fleet.
            Score score = score(wreckFound(2), thresholdNotReached(50), thresholdReached(8, 10, 98));

            assertThat(score.meanNoWreckCoveragePercent()).hasValue(74.0);
        }
    }

    @Nested
    class Description {

        @Test
        void describe_givesTheScoreAndTheValuesNextToIt() {
            Score score = score(wreckFound(5), wreckMissed(), thresholdReached(8, 11, 99),
                    thresholdNotReached(51));

            assertThat(score.describe()).isEqualTo("mission success probability 50.0 % "
                    + "(2/4 scenarios, margin of error: 15.0 to 85.0 %)"
                    + " | wreck found 1/2 | no wreck: coverage threshold reached 1/2,"
                    + " mean coverage 75.0 %"
                    + " | estimated time 11.0 h (mean 8.0 h)"
                    + " | after 95.0 % of coverage: 3.0 h more, up to 99.0 %"
                    + " | drones lost 0.00 | drones launched 10.0 | 80.0 h in the water");
        }

        @Test
        void describe_noSuccess_saysThereIsNoTime() {
            assertThat(score(wreckMissed()).describe())
                    .contains("| wreck found 0/1 | no wreck: coverage threshold reached 0/0,"
                            + " mean coverage -")
                    .contains("| estimated time - (mean -) | drones lost");
        }
    }

    @Test
    void of_noResult_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> Score.of(MISSION, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void of_missionWithoutLimitTime_throwsIllegalArgumentException() {
        Mission demo = new Mission(new SearchArea(2000, 2000), 1000, LossRiskLevel.NONE);

        assertThatThrownBy(() -> Score.of(demo, List.of(wreckMissed())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limit time");
    }
}
