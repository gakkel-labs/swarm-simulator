package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DroneIdentityTest {

    private static final MovementLimits MOVEMENT = new MovementLimits(1.5, 10, 1, 1.5, 15, 6000);
    private static final double MODEM_RANGE = 1000.0;
    // A side-scan drone (100 m) launched first, then a hovering drone (217 m).
    private static final List<Double> MIXED_FLEET = List.of(100.0, 217.0);

    @ParameterizedTest
    @CsvSource({"-1, 3", "3, 3", "0, 0"})
    void create_placeOutsideTheFleet_throwsIllegalArgumentException(int launchIndex,
                                                                    int droneCount) {
        List<Double> fleet = TestIdentities.sameSwath(droneCount);

        assertThatThrownBy(() -> new DroneIdentity(launchIndex, MOVEMENT, MODEM_RANGE, fleet))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void create_modemRangeNotAPositiveDistance_throwsIllegalArgumentException(double range) {
        assertThatThrownBy(() -> new DroneIdentity(0, MOVEMENT, range, MIXED_FLEET))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("modem");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void create_swathWidthNotAPositiveDistance_throwsIllegalArgumentException(double width) {
        List<Double> fleet = List.of(100.0, width);

        assertThatThrownBy(() -> new DroneIdentity(0, MOVEMENT, MODEM_RANGE, fleet))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("swath");
    }

    @Test
    void droneCount_isTheNumberOfDronesOfTheFleet() {
        DroneIdentity identity = new DroneIdentity(1, MOVEMENT, MODEM_RANGE, MIXED_FLEET);

        assertThat(identity.droneCount()).isEqualTo(2);
    }

    @Test
    void separationRadiusWith_aDroneThatSeesWider_isItsSwath() {
        DroneIdentity sideScan = new DroneIdentity(0, MOVEMENT, MODEM_RANGE, MIXED_FLEET);

        double radius = sideScan.separationRadiusWith(1);

        assertThat(radius).isEqualTo(217.0);
    }

    @Test
    void separationRadiusWith_aDroneThatSeesNarrower_isItsOwnSwath() {
        DroneIdentity hovering = new DroneIdentity(1, MOVEMENT, MODEM_RANGE, MIXED_FLEET);

        double radius = hovering.separationRadiusWith(0);

        assertThat(radius).isEqualTo(217.0);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 2})
    void separationRadiusWith_aPlaceOutsideTheFleet_throwsIllegalArgumentException(int place) {
        DroneIdentity identity = new DroneIdentity(0, MOVEMENT, MODEM_RANGE, MIXED_FLEET);

        assertThatThrownBy(() -> identity.separationRadiusWith(place))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void turnRadiusMeters_comesFromTheSpeedAndTheTurnRate() {
        DroneIdentity identity = new DroneIdentity(0, MOVEMENT, MODEM_RANGE, List.of(100.0));

        // A full turn at 10 degrees/s takes 36 s: 54 m around the circle at 1.5 m/s.
        assertThat(identity.turnRadiusMeters()).isCloseTo(54 / (2 * Math.PI), within(1e-9));
    }
}
