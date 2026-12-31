package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentTest {

    private static final Vector3D ORIGIN = new Vector3D(0, 0, 0);
    private static final Vector3D SOME_POS = new Vector3D(1, 2, 3);
    private static final Vector3D SOME_VEL = new Vector3D(0.1, 0.2, 0.3);

    @Test
    void constructor_keepsTheGivenIdSpecificationPositionAndVelocity() {
        // Arrange
        var id = new UUID(0L, 1L);

        // Act
        var agent = new Agent(id, TestDrones.DEMO_DETECTION_DRONE, SOME_POS, SOME_VEL);

        // Assert
        assertThat(agent.id()).isEqualTo(id);
        assertThat(agent.specification()).isEqualTo(TestDrones.DEMO_DETECTION_DRONE);
        assertThat(agent.position()).isEqualTo(SOME_POS);
        assertThat(agent.velocity()).isEqualTo(SOME_VEL);
    }

    @Test
    void update_changesPositionAndVelocity() {
        // Arrange
        var agent = TestDrones.droneAt(ORIGIN);

        // Act
        agent.update(SOME_POS, SOME_VEL);

        // Assert
        assertThat(agent.position()).isEqualTo(SOME_POS);
        assertThat(agent.velocity()).isEqualTo(SOME_VEL);
    }

    @Test
    void equals_sameId_returnsTrue() {
        var id = UUID.randomUUID();
        var a1 = new Agent(id, TestDrones.DEMO_DETECTION_DRONE, ORIGIN, Vector3D.ZERO);
        var a2 = new Agent(id, TestDrones.scoringDetectionDrone(), SOME_POS, SOME_VEL);

        assertThat(a2).isEqualTo(a1);
    }

    @Test
    void equals_differentId_returnsFalse() {
        var a1 = TestDrones.droneAt(ORIGIN);
        var a2 = TestDrones.droneAt(ORIGIN);

        assertThat(a2).isNotEqualTo(a1);
    }

    @Test
    void hashCode_sameId_returnsSameValue() {
        var id = UUID.randomUUID();
        var a1 = new Agent(id, TestDrones.DEMO_DETECTION_DRONE, ORIGIN, Vector3D.ZERO);
        var a2 = new Agent(id, TestDrones.DEMO_DETECTION_DRONE, ORIGIN, Vector3D.ZERO);

        assertThat(a2.hashCode()).isEqualTo(a1.hashCode());
    }

    @Test
    void constructor_nullId_throwsNullPointerException() {
        assertThatThrownBy(
                () -> new Agent(null, TestDrones.DEMO_DETECTION_DRONE, ORIGIN, Vector3D.ZERO))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void type_detectionDrone_comesFromTheSpecification() {
        var agent = TestDrones.droneAt(ORIGIN);

        assertThat(agent.type()).isEqualTo(AgentType.EXPLORER);
    }

    @Test
    void constructor_nullSpecification_throwsNullPointerException() {
        var id = UUID.randomUUID();
        assertThatThrownBy(() -> new Agent(id, null, ORIGIN, Vector3D.ZERO))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void update_nullPosition_throwsNullPointerException() {
        var agent = TestDrones.droneAt(ORIGIN);

        assertThatThrownBy(() -> agent.update(null, Vector3D.ZERO))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void update_nullVelocity_throwsNullPointerException() {
        var agent = TestDrones.droneAt(ORIGIN);

        assertThatThrownBy(() -> agent.update(ORIGIN, null))
                .isInstanceOf(NullPointerException.class);
    }


    @Test
    void update_motionGivesPositionAndVelocityOfTheSameStep() {
        // Another thread (the broadcaster) must never read a position from one step and a
        // velocity from another: both are kept in one Motion value.
        var agent = TestDrones.droneAt(ORIGIN);

        agent.update(SOME_POS, SOME_VEL);
        Motion motion = agent.motion();

        assertThat(motion.position()).isEqualTo(SOME_POS);
        assertThat(motion.velocity()).isEqualTo(SOME_VEL);
    }
}
