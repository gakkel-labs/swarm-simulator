package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DroneCarrierSpecificationTest {

    @Test
    void constructor_stepTwoValues_keepsThem() {
        DroneCarrierSpecification carrier =
                new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);

        assertThat(carrier.model()).isEqualTo("swarm-carrier");
        assertThat(carrier.capacity()).isEqualTo(20);
        assertThat(carrier.launchStations()).isEqualTo(1);
        assertThat(carrier.recoveryStations()).isEqualTo(1);
    }

    @Test
    void constructor_moreLaunchStationsThanRecoveryStations_isAllowed() {
        // The two numbers are independent: 4 launch tubes and one recovery ramp, for example.
        DroneCarrierSpecification carrier = new DroneCarrierSpecification("tube-carrier", 20, 4, 1);

        assertThat(carrier.launchStations()).isEqualTo(4);
        assertThat(carrier.recoveryStations()).isEqualTo(1);
    }

    @Test
    void equals_sameValues_returnsTrue() {
        assertThat(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1))
                .isEqualTo(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void constructor_blankModel_throwsIllegalArgumentException(String model) {
        assertThatThrownBy(() -> new DroneCarrierSpecification(model, 20, 1, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("model");
    }

    @Test
    void constructor_noCapacity_throwsIllegalArgumentExceptionNamingTheValue() {
        assertThatThrownBy(() -> new DroneCarrierSpecification("swarm-carrier", 0, 1, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("capacity");
    }

    @Test
    void constructor_noLaunchStation_throwsIllegalArgumentExceptionNamingTheValue() {
        assertThatThrownBy(() -> new DroneCarrierSpecification("swarm-carrier", 20, 0, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("launchStations");
    }

    @Test
    void constructor_negativeRecoveryStations_throwsIllegalArgumentExceptionNamingTheValue() {
        assertThatThrownBy(() -> new DroneCarrierSpecification("swarm-carrier", 20, 1, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("recoveryStations");
    }
}
