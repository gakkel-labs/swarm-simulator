package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DroneSpecificationTest {

    private static final DroneSpecification SCORING_DRONE = TestDrones.scoringDetectionDrone();

    @Test
    void equals_sameValues_returnsTrue() {
        // A value object: two specifications with the same values are the same specification.
        DroneSpecification first = TestDrones.scoringDetectionDrone();
        DroneSpecification second = TestDrones.scoringDetectionDrone();

        assertThat(first).isEqualTo(second);
    }

    @Test
    void cruiseSpeedMetersPerSecond_scoringDrone_readsTheMovementLimits() {
        double cruiseSpeed = SCORING_DRONE.cruiseSpeedMetersPerSecond();

        assertThat(cruiseSpeed).isEqualTo(1.5);
    }

    @Nested
    class Model {

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void constructor_blankModel_throwsIllegalArgumentException(String model) {
            assertThatThrownBy(() -> builder().model(model).build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("model");
        }

        @Test
        void constructor_nullModel_throwsNullPointerException() {
            assertThatThrownBy(() -> builder().model(null).build())
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    class Energy {

        @Test
        void constructor_zeroEndurance_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> builder().endurance(Duration.ZERO).build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("endurance");
        }

        @Test
        void constructor_negativeEndurance_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> builder().endurance(Duration.ofHours(-1)).build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("endurance");
        }

        @Test
        void energyReservePercent_scoringDrone_keeps15Percent() {
            assertThat(SCORING_DRONE.energyReservePercent()).isEqualTo(15.0);
        }

        @Test
        void constructor_noReserve_isAllowed() {
            DroneSpecification noReserve = builder().energyReservePercent(0.0).build();

            assertThat(noReserve.energyReservePercent()).isZero();
        }

        @Test
        void usableEndurance_scoringDrone_keepsTheReserveOut() {
            // 16 h with 15 % kept for safety: 13 h 36 min from the launch to the surface.
            assertThat(SCORING_DRONE.usableEndurance())
                    .isEqualTo(Duration.ofHours(13).plusMinutes(36));
        }

        @Test
        void usableEndurance_noReserve_isTheWholeEndurance() {
            DroneSpecification noReserve = builder().energyReservePercent(0.0).build();

            assertThat(noReserve.usableEndurance()).isEqualTo(Duration.ofHours(16));
        }

        @ParameterizedTest
        @ValueSource(doubles = {-1.0, 100.0, 150.0, Double.NaN, Double.POSITIVE_INFINITY})
        void constructor_badReserve_throwsIllegalArgumentExceptionNamingTheValue(double reserve) {
            // 100 % of reserve would leave no energy at all to search.
            assertThatThrownBy(() -> builder().energyReservePercent(reserve).build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("energyReservePercent");
        }
    }

    @Nested
    class LaunchAndRecoveryTimes {

        @Test
        void launchAndRecovery_scoringDrone_keepsTheTimesOfAdr14() {
            assertThat(SCORING_DRONE.launchAndRecovery()).isEqualTo(
                    new LaunchAndRecovery(Duration.ofSeconds(120), Duration.ofMinutes(20)));
        }

        @Test
        void constructor_noLaunchAndRecovery_throwsNullPointerException() {
            assertThatThrownBy(() -> builder().launchAndRecovery(null).build())
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Test
    void constructor_noSearchSensor_throwsNullPointerException() {
        assertThatThrownBy(() -> builder().searchSensor(null).build())
                .isInstanceOf(NullPointerException.class);
    }

    private static TestDrones.Builder builder() {
        return TestDrones.builder(SCORING_DRONE);
    }
}
