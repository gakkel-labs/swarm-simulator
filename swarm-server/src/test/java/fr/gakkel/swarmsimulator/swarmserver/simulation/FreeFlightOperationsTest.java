package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.OnboardSoftware;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PlannedAscent;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class FreeFlightOperationsTest {

    private static final OnboardSoftware STAND_STILL =
            new OnboardSoftware(anyKnowledge -> Vector3D.ZERO, new PlannedAscent());

    @Nested
    class HeadingOf {

        private final World world = new World(100, 100, 50);
        private final FreeFlightOperations operations = new FreeFlightOperations();

        private Agent droneWithVelocity(Vector3D velocity) {
            Agent drone = new Agent(UUID.randomUUID(), TestDrones.DEMO_DETECTION_DRONE,
                    new Vector3D(50, -50, 25), velocity);
            world.addAgent(drone);
            return drone;
        }

        @Test
        void headingOf_movingDrone_pointsWhereItGoes() {
            Agent drone = droneWithVelocity(new Vector3D(0, 0, 2));

            operations.move(world, STAND_STILL, 0, 1.0);

            assertThat(operations.headingOf(drone)).isCloseTo(Math.PI / 2, within(1e-12));
        }

        @Test
        void headingOf_droneThatStops_keepsItsLastHeading() {
            // A free drone with no horizontal speed still points somewhere: where it last went.
            Agent drone = droneWithVelocity(new Vector3D(0, 0, 2));
            operations.move(world, STAND_STILL, 0, 1.0);
            drone.update(drone.position(), new Vector3D(0, -1, 0));

            operations.move(world, STAND_STILL, 0, 1.0);

            assertThat(operations.headingOf(drone)).isCloseTo(Math.PI / 2, within(1e-12));
        }

        @Test
        void headingOf_droneStoppedByAWall_keepsPointingWhereItWent() {
            // The wall stops the East speed after the move: only a tiny North drift is left,
            // but the drone went East and still points East.
            Agent drone = droneWithVelocity(new Vector3D(1.0, 0, 0.001));
            drone.update(new Vector3D(99.5, -50, 25), drone.velocity());

            operations.move(world, STAND_STILL, 0, 1.0);

            assertThat(operations.headingOf(drone)).isCloseTo(0.0, within(0.01));
        }

        @Test
        void headingOf_droneThatNeverMovedSideways_pointsEast() {
            Agent drone = droneWithVelocity(Vector3D.ZERO);

            assertThat(operations.headingOf(drone)).isZero();
        }
    }
}
