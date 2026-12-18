package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MissionTest {

    private static final SearchArea SEARCH_AREA = new SearchArea(7000, 7000);

    @Test
    void equals_sameValues_returnsTrue() {
        assertThat(new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE))
                .isEqualTo(new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void constructor_badSeabedDepth_throwsIllegalArgumentException(double seabedDepth) {
        assertThatThrownBy(() -> new Mission(SEARCH_AREA, seabedDepth, LossRiskLevel.NONE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("seabed depth");
    }

    @Test
    void constructor_noSearchArea_throwsNullPointerException() {
        assertThatThrownBy(() -> new Mission(null, 1000, LossRiskLevel.NONE))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_noLossRisk_throwsNullPointerException() {
        assertThatThrownBy(() -> new Mission(SEARCH_AREA, 1000, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Nested
    class DropPointAndLimitTime {

        private static final DropPoint CENTER = new DropPoint(3500, 3500);
        private static final Duration TWELVE_HOURS = Duration.ofHours(12);

        @Test
        void liveDemoMission_hasNoDropPointAndNoLimitTime() {
            // The live demo has no drone carrier and never ends.
            Mission demo = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE);

            assertThat(demo.dropPoint()).isEmpty();
            assertThat(demo.limitTime()).isEmpty();
        }

        @Test
        void constructor_dropPointInTheSearchArea_keepsItWithTheLimitTime() {
            Mission mission = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    Optional.of(CENTER), Optional.of(TWELVE_HOURS));

            assertThat(mission.dropPoint()).contains(CENTER);
            assertThat(mission.limitTime()).contains(TWELVE_HOURS);
        }

        @Test
        void constructor_dropPointOutsideTheSearchArea_throwsNamingBoth() {
            Optional<DropPoint> outside = Optional.of(new DropPoint(8000, 3500));

            assertThatThrownBy(() -> new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    outside, Optional.of(TWELVE_HOURS)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drop point east 8000 m, north 3500 m")
                    .hasMessageContaining("7000 x 7000 m");
        }

        @Test
        void constructor_zeroLimitTime_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    Optional.of(CENTER), Optional.of(Duration.ZERO)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void constructor_negativeLimitTime_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    Optional.of(CENTER), Optional.of(Duration.ofHours(-1))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void constructor_noOptional_throwsNullPointerException() {
            assertThatThrownBy(() -> new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    null, Optional.of(TWELVE_HOURS)))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    class Coverage {

        @Test
        void constructor_noCoverageGoalsGiven_takesTheDefaultOnes() {
            Mission mission = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE);

            assertThat(mission.coverageGoals()).isEqualTo(CoverageGoals.DEFAULT);
        }

        @Test
        void constructor_goalsChosenByTheOperator_keepsThem() {
            CoverageGoals goals = new CoverageGoals(80, 90);

            Mission mission = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE, Optional.empty(),
                    Optional.empty(), goals);

            assertThat(mission.coverageGoals()).isEqualTo(goals);
        }
    }

    @Nested
    class NoWreckShare {

        private static Mission missionWithShare(double noWreckSharePercent) {
            return new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE, Optional.empty(),
                    Optional.empty(), CoverageGoals.DEFAULT, noWreckSharePercent);
        }

        @Test
        void constructor_noShareGiven_takesTheDefaultOf20Percent() {
            Mission mission = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE);

            assertThat(mission.noWreckSharePercent()).isEqualTo(20.0);
        }

        @ParameterizedTest
        @ValueSource(doubles = {0, 35.5, 99.9})
        void constructor_shareChosenByTheOperator_keepsIt(double sharePercent) {
            assertThat(missionWithShare(sharePercent).noWreckSharePercent())
                    .isEqualTo(sharePercent);
        }

        // At 100 % no scenario would have a wreck: nothing to find (#161).
        @ParameterizedTest
        @ValueSource(doubles = {-1, 100, 150, Double.NaN})
        void constructor_impossibleShare_throwsIllegalArgumentException(double sharePercent) {
            assertThatThrownBy(() -> missionWithShare(sharePercent))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("share of no-wreck scenarios");
        }
    }

    /** The rules of each value, also used to name the field of the mission file (#161). */
    @Nested
    class Problems {

        @Test
        void seabedDepth_negative_givesTheValueAndWhatIsExpected() {
            assertThat(Mission.seabedDepthProblem(-5))
                    .contains("-5 is not valid, expected a depth in metres above 0");
        }

        @Test
        void seabedDepth_positive_hasNoProblem() {
            assertThat(Mission.seabedDepthProblem(3900)).isEmpty();
        }

        @Test
        void limitTime_underOneSecond_isNotValid() {
            assertThat(Mission.limitTimeProblem(Duration.ofMillis(500)))
                    .contains("0.5 s is not valid, expected from 1 s to one year");
        }

        @Test
        void limitTime_overOneYear_isNotValid() {
            assertThat(Mission.limitTimeProblem(Duration.ofDays(366)))
                    .contains("8784 h is not valid, expected from 1 s to one year");
        }

        @Test
        void limitTime_twelveHours_hasNoProblem() {
            assertThat(Mission.limitTimeProblem(Duration.ofHours(12))).isEmpty();
        }

        @Test
        void constructor_limitTimeOverOneYear_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    Optional.of(new DropPoint(3500, 3500)), Optional.of(Duration.ofDays(400))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void noWreckShare_hundredPercent_givesTheValueAndWhatIsExpected() {
            assertThat(Mission.noWreckShareProblem(100))
                    .contains("100 is not valid, expected a percentage from 0 to less than 100");
        }
    }
}
