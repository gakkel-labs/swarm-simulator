package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorldTest {

    private World world;

    @BeforeEach
    void setUp() {
        world = new World(100, 100, 50);
    }

    @Test
    void addAgent_agentAppearsInAgentsList() {
        var agent = TestDrones.droneAt(new Vector3D(10, 10, 5));

        world.addAgent(agent);

        assertThat(world.agents()).contains(agent);
    }

    @Test
    void addAgent_duplicateAgent_throwsIllegalArgumentException() {
        var agent = TestDrones.droneAt(new Vector3D(10, 10, 5));
        world.addAgent(agent);

        assertThatThrownBy(() -> world.addAgent(agent))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void removeAgent_presentAgent_removesAndReturnsTrue() {
        var agent = TestDrones.droneAt(new Vector3D(5, 5, 5));
        world.addAgent(agent);

        boolean removed = world.removeAgent(agent);

        assertThat(removed).isTrue();
        assertThat(world.agents()).doesNotContain(agent);
    }

    @Test
    void removeAgent_absentAgent_returnsFalse() {
        var agent = TestDrones.droneAt(Vector3D.ZERO);

        boolean removed = world.removeAgent(agent);

        assertThat(removed).isFalse();
    }

    @Test
    void agentCount_reflectsAdditionsAndRemovals() {
        var a1 = TestDrones.droneAt(Vector3D.ZERO);
        var a2 = TestDrones.droneAt(new Vector3D(1, 0, 0));
        world.addAgent(a1);
        world.addAgent(a2);

        assertThat(world.agentCount()).isEqualTo(2);

        world.removeAgent(a1);
        assertThat(world.agentCount()).isEqualTo(1);
    }

    @Test
    void isInBounds_positionInsideWorld_returnsTrue() {
        // Y=0 is surface, Y=-100 is sea floor; Y=-50 is valid underwater
        assertThat(world.isInBounds(new Vector3D(50, -50, 25))).isTrue();
    }

    @Test
    void isInBounds_positionOnBoundary_returnsTrue() {
        assertThat(world.isInBounds(new Vector3D(0, 0, 0))).isTrue();           // surface corner
        assertThat(world.isInBounds(new Vector3D(100, -100, 50))).isTrue();     // sea floor corner
    }

    @Test
    void isInBounds_positionOutsideWorld_returnsFalse() {
        assertThat(world.isInBounds(new Vector3D(-1, -50, 25))).isFalse();      // X out
        assertThat(world.isInBounds(new Vector3D(50, 1, 25))).isFalse();        // above surface
        assertThat(world.isInBounds(new Vector3D(50, -101, 25))).isFalse();     // below sea floor
        assertThat(world.isInBounds(new Vector3D(50, -50, 51))).isFalse();      // Z out
    }

    @Test
    void clamp_positionOutsideWorld_clampsToBoundary() {
        // below floor + outside horizontal → clamp to sea-floor corner
        assertThat(world.clamp(new Vector3D(-10, -105, -1))).isEqualTo(new Vector3D(0, -100, 0));
        // above surface + outside horizontal → clamp to surface corner
        assertThat(world.clamp(new Vector3D(200, 10, 99))).isEqualTo(new Vector3D(100, 0, 50));
    }

    @Test
    void constructor_negativeWidth_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new World(-1, 100, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_zeroHeight_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new World(100, 0, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_negativeDepth_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new World(100, 100, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addObstacle_obstacleAppearsInObstaclesList() {
        var obstacle = new Obstacle(new Vector3D(50, 50, 25), 5.0);

        world.addObstacle(obstacle);

        assertThat(world.obstacles()).contains(obstacle);
        assertThat(world.obstacles()).hasSize(1);
    }

    @Test
    @SuppressWarnings("DataFlowIssue")  // intentional: verify the view is truly unmodifiable
    void obstacles_returnsUnmodifiableView() {
        var obstacle = new Obstacle(new Vector3D(10, 10, 10), 2.0);
        var view = world.obstacles();

        assertThatThrownBy(() -> view.add(obstacle))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void addObstacle_nullObstacle_throwsNullPointerException() {
        assertThatThrownBy(() -> world.addObstacle(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void predator_defaultIsNull() {
        assertThat(world.predator()).isNull();
    }

    @Test
    void setPredator_predatorAppearsInPredatorField() {
        var predator = TestDrones.predatorAt(new Vector3D(10, -50, 25));

        world.setPredator(predator);

        assertThat(world.predator()).isSameAs(predator);
    }

    @Test
    void setPredator_nullClearsPredator() {
        world.setPredator(TestDrones.predatorAt(new Vector3D(10, -50, 25)));

        world.setPredator(null);

        assertThat(world.predator()).isNull();
    }

    // The simulation thread adds and removes drones (predator eats, respawn) while the broadcast
    // thread reads world.agents() to build the WorldState. Reading must never fail.
    @Test
    void agents_droneAddedDuringIteration_iterationDoesNotFail() {
        world.addAgent(TestDrones.droneAt(new Vector3D(10, -10, 5)));
        world.addAgent(TestDrones.droneAt(new Vector3D(20, -20, 5)));

        assertThatCode(() -> {
            for (Agent ignored : world.agents()) {
                world.addAgent(TestDrones.droneAt(new Vector3D(30, -30, 5)));
            }
        }).doesNotThrowAnyException();
    }

    @Test
    void agents_readByOneThreadWhileAnotherAddsAndRemoves_neverFails() throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            world.addAgent(TestDrones.droneAt(new Vector3D(i, -i, 5)));
        }
        var stopWriter = new AtomicBoolean(false);
        var writerStarted = new CountDownLatch(1);
        Thread writer = new Thread(() -> {
            writerStarted.countDown();
            while (!stopWriter.get()) {
                var drone = TestDrones.droneAt(new Vector3D(1, -1, 1));
                world.addAgent(drone);
                world.removeAgent(drone);
            }
        }, "test-simulation-writer");
        var readerFailure = new AtomicReference<Throwable>();

        writer.start();
        assertThat(writerStarted.await(1, TimeUnit.SECONDS)).isTrue();
        try {
            for (int round = 0; round < 20_000; round++) {
                for (Agent drone : world.agents()) {
                    drone.position();
                }
            }
        } catch (Throwable failure) {
            readerFailure.set(failure);
        } finally {
            stopWriter.set(true);
            writer.join();
        }

        assertThat(readerFailure.get()).as(() -> "reader failed: " + readerFailure.get()).isNull();
    }

    @Test
    void agents_areKeptInIdOrder_whateverTheOrderTheyWereAdded() {
        World world = new World(100, 100, 50);
        Agent first  = new Agent(new UUID(0, 1), TestDrones.DEMO_DETECTION_DRONE, Vector3D.ZERO, Vector3D.ZERO);
        Agent second = new Agent(new UUID(0, 2), TestDrones.DEMO_DETECTION_DRONE, Vector3D.ZERO, Vector3D.ZERO);
        Agent third  = new Agent(new UUID(0, 3), TestDrones.DEMO_DETECTION_DRONE, Vector3D.ZERO, Vector3D.ZERO);

        world.addAgent(third);
        world.addAgent(first);
        world.addAgent(second);

        assertThat(world.agents()).isEqualTo(List.of(first, second, third));
    }
}
