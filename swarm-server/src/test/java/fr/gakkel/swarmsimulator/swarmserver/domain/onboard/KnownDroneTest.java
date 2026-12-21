package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.Test;

class KnownDroneTest {

    private static final Motion AT_REST = new Motion(new Vector3D(10, -50, 20), Vector3D.ZERO);

    @Test
    void create_negativeLaunchIndex_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new KnownDrone(-1, AT_REST))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("launch index");
    }

    @Test
    void create_noMotion_throwsNullPointerException() {
        assertThatThrownBy(() -> new KnownDrone(0, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void position_isWhereTheDroneIs() {
        KnownDrone known = new KnownDrone(3, AT_REST);

        assertThat(known.position()).isEqualTo(new Vector3D(10, -50, 20));
    }
}
