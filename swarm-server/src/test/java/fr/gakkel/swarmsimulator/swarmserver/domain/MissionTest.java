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
    class CoverageThreshold {

        @Test
        void constructor_noThresholdGiven_takesTheDefaultOf95Percent() {
            Mission mission = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE);

            assertThat(mission.coverageThresholdPercent()).isEqualTo(95.0);
        }

        @ParameterizedTest
        @ValueSource(doubles = {0.1, 80, 100})
        void constructor_thresholdChosenByTheOperator_keepsIt(double thresholdPercent) {
            assertThat(missionWithThreshold(thresholdPercent).coverageThresholdPercent())
                    .isEqualTo(thresholdPercent);
        }

        @ParameterizedTest
        @ValueSource(doubles = {0, -5, 100.1, Double.NaN})
        void constructor_thresholdOutOfRange_throwsIllegalArgumentException(
                double thresholdPercent) {
            assertThatThrownBy(() -> missionWithThreshold(thresholdPercent))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("coverage threshold");
        }

        private static Mission missionWithThreshold(double thresholdPercent) {
            return new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE, Optional.empty(),
                    Optional.empty(), thresholdPercent);
        }
    }
}
