package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DroneIdentityTest {

    private static final MovementLimits MOVEMENT = new MovementLimits(1.5, 10, 1, 1.5, 15, 6000);

    @ParameterizedTest
    @CsvSource({"-1, 3", "3, 3", "0, 0"})
    void create_placeOutsideTheFleet_throwsIllegalArgumentException(int launchIndex,
                                                                    int droneCount) {
        assertThatThrownBy(() -> new DroneIdentity(launchIndex, droneCount, MOVEMENT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void turnRadiusMeters_comesFromTheSpeedAndTheTurnRate() {
        // A full turn at 10 degrees/s takes 36 s: 54 m around the circle at 1.5 m/s.
        assertThat(new DroneIdentity(0, 1, MOVEMENT).turnRadiusMeters())
                .isCloseTo(54 / (2 * Math.PI), within(1e-9));
    }
}
