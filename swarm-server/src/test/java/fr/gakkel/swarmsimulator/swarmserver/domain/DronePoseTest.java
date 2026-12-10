package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DronePoseTest {

    @Test
    void of_droneGoingNorth_pointsNorth() {
        DronePose pose = DronePose.of(Vector3D.ZERO, new Vector3D(0.0, 0.0, 1.5));

        assertThat(pose.headingRadians()).isCloseTo(Math.PI / 2, within(1e-12));
    }

    @Test
    void of_droneGoingDownWhileHeadingWest_ignoresTheVerticalSpeed() {
        DronePose pose = DronePose.of(Vector3D.ZERO, new Vector3D(-1.0, -3.0, 0.0));

        assertThat(pose.headingRadians()).isCloseTo(Math.PI, within(1e-12));
    }

    @Test
    void directions_droneHeadingEast_pointEastAndNorth() {
        DronePose pose = new DronePose(Vector3D.ZERO, 0.0);

        assertThat(pose.headingDirection()).isEqualTo(new Vector3D(1.0, 0.0, 0.0));
        assertThat(pose.leftDirection().x()).isCloseTo(0.0, within(1e-12));
        assertThat(pose.leftDirection().z()).isEqualTo(1.0);
    }

    @Nested
    class AfterStep {

        @Test
        void afterStep_droneThatMoved_pointsWhereItWent() {
            // The velocity was turned back by a wall after the move: the move says where the
            // beam went.
            Optional<DronePose> pose = DronePose.afterStep(
                    Vector3D.ZERO, new Vector3D(0.0, 0.0, 2.0), new Vector3D(0.0, 0.0, -1.0));

            assertThat(pose).isPresent();
            assertThat(pose.get().headingRadians()).isCloseTo(Math.PI / 2, within(1e-12));
        }

        @Test
        void afterStep_droneThatDidNotMove_takesTheHeadingOfItsVelocity() {
            Optional<DronePose> pose = DronePose.afterStep(
                    Vector3D.ZERO, Vector3D.ZERO, new Vector3D(-1.0, 0.0, 0.0));

            assertThat(pose).isPresent();
            assertThat(pose.get().headingRadians()).isCloseTo(Math.PI, within(1e-12));
        }

        @Test
        void afterStep_droneGoingStraightDown_hasNoHeading() {
            Optional<DronePose> pose = DronePose.afterStep(Vector3D.ZERO,
                    new Vector3D(0.0, -1.0, 0.0), new Vector3D(0.0, -1.0, 0.0));

            assertThat(pose).isEmpty();
        }
    }
}
