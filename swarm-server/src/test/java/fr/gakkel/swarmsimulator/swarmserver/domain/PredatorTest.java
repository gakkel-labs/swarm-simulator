package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class PredatorTest {

    private World world;

    @BeforeEach
    void setUp() {
        world = new World(100, 100, 50);
    }

    @Test
    void predatorUpdate_movesTowardNearestAgent() {
        var predator = TestDrones.predatorAt(new Vector3D(10, -50, 25));
        var agent = TestDrones.droneAt(new Vector3D(20, -50, 25));
        world.addAgent(agent);

        predator.update(world, 1.0);

        assertThat(predator.position().x() > 10)
                .as("predator should have moved toward agent (x+)")
                .isTrue();
        assertThat(predator.position().y()).isCloseTo(-50, within(1e-9));
        assertThat(predator.position().z()).isCloseTo(25, within(1e-9));
    }

    @Test
    void predatorUpdate_noAgents_doesNotMove() {
        var initial = new Vector3D(10, -50, 25);
        var predator = TestDrones.predatorAt(initial);

        predator.update(world, 1.0);

        assertThat(predator.position()).isEqualTo(initial);
    }

    @Test
    void predatorTryEat_whenInEatRadius_removesAgentFromWorld() {
        var predator = TestDrones.predatorAt(new Vector3D(10, -50, 25));
        double eatRadius = PredatorConfig.defaults().eatRadius();
        var agent = TestDrones.droneAt(new Vector3D(10 + eatRadius * 0.5, -50, 25));
        world.addAgent(agent);

        Agent eaten = predator.tryEat(world);

        assertThat(eaten).isSameAs(agent);
        assertThat(world.agents()).isEmpty();
    }

    @Test
    void predatorTryEat_whenOutsideEatRadius_returnsNull() {
        var predator = TestDrones.predatorAt(new Vector3D(10, -50, 25));
        double eatRadius = PredatorConfig.defaults().eatRadius();
        var agent = TestDrones.droneAt(new Vector3D(10 + eatRadius * 2, -50, 25));
        world.addAgent(agent);

        Agent eaten = predator.tryEat(world);

        assertThat(eaten).isNull();
        assertThat(world.agentCount()).isEqualTo(1);
    }

    @Test
    void predatorUpdate_movesAtTheConfiguredSpeed() {
        var predator = new Predator(UUID.randomUUID(), new Vector3D(10, -50, 25), Vector3D.ZERO,
                new PredatorConfig(2.0, 1.5));
        world.addAgent(TestDrones.droneAt(new Vector3D(40, -50, 25)));

        predator.update(world, 1.0);

        assertThat(predator.position().x()).isCloseTo(12, within(1e-9));
        assertThat(predator.velocity().magnitude()).isCloseTo(2.0, within(1e-9));
    }

    @Test
    void predatorTryEat_usesTheConfiguredEatRadius() {
        var predator = new Predator(UUID.randomUUID(), new Vector3D(10, -50, 25), Vector3D.ZERO,
                new PredatorConfig(3.0, 5.0));
        world.addAgent(TestDrones.droneAt(new Vector3D(14, -50, 25)));

        Agent eaten = predator.tryEat(world);

        assertThat(eaten).isNotNull();
    }

    @Test
    void predatorUpdate_motionGivesPositionAndVelocityOfTheSameStep() {
        var predator = TestDrones.predatorAt(new Vector3D(10, -50, 25));
        world.addAgent(TestDrones.droneAt(new Vector3D(20, -50, 25)));

        predator.update(world, 1.0);
        Motion motion = predator.motion();

        assertThat(motion.position()).isEqualTo(predator.position());
        assertThat(motion.velocity()).isEqualTo(predator.velocity());
    }

    @Test
    void predatorConfig_nonPositiveValues_throw() {
        assertThatThrownBy(() -> new PredatorConfig(0, 1.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PredatorConfig(3.0, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void predator_keepsTheIdItIsGiven() {
        var id = new UUID(0L, 7L);

        var predator = new Predator(id, new Vector3D(10, -50, 25), Vector3D.ZERO,
                PredatorConfig.defaults());

        assertThat(predator.id()).isEqualTo(id);
    }
}
