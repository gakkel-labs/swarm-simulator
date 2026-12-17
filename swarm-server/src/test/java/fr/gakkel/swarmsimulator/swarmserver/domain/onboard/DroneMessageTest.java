package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DroneMessageTest {

    @Test
    void create_negativeSender_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.StripCenter(-1, 100))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("launch index");
    }

    @Test
    void create_stripCenterNotFinite_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.StripCenter(0, Double.NaN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("strip center");
    }

    @Test
    void create_legNotFinite_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.Leg(0, 0, 10, 10, Double.NaN, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("leg");
    }

    @Test
    void create_legWithNegativeSequence_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.Leg(0, -1, 10, 10, 20, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sequence");
    }

    @Test
    void create_legWithNegativeSender_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.Leg(-1, 0, 10, 10, 20, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("launch index");
    }
}
