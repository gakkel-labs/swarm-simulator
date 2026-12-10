package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DronePoseTest {

    @Test
    void directions_droneHeadingEast_pointEastAndNorth() {
        DronePose pose = new DronePose(Vector3D.ZERO, 0.0);

        assertThat(pose.headingDirection()).isEqualTo(new Vector3D(1.0, 0.0, 0.0));
        assertThat(pose.leftDirection().x()).isCloseTo(0.0, within(1e-12));
        assertThat(pose.leftDirection().z()).isEqualTo(1.0);
    }

}
