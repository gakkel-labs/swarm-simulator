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
    void create_positionNotFinite_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.Position(0, 10, Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("position");
    }

    @Test
    void create_positionWithNegativeSender_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DroneMessage.Position(-1, 10, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("launch index");
    }
}
