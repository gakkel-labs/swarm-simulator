package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.PredatorConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class WorldFactoryTest {

    @Test
    void createWorld_twentyDemoDrones_creates20Agents() {
        assertThat(demoWorld().agentCount()).isEqualTo(20);
    }

    @Test
    void createWorld_twoModels_createsEachGroupInOrderWithItsSpecification() {
        DroneSpecification sideScan = TestDrones.detectionDrone("side-scan-a", 1.5, 50.0);
        DroneSpecification fast = TestDrones.detectionDrone("fast-b", 2.5, 30.0);
        List<DroneGroup> groups = List.of(new DroneGroup(sideScan, 2), new DroneGroup(fast, 1));

        World world = WorldFactory.createWorld(groups, new Random(0L));

        assertThat(world.agents().stream()
                .filter(agent -> agent.specification().equals(sideScan)).count())
                .isEqualTo(2);
        assertThat(world.agents().stream()
                .filter(agent -> agent.specification().equals(fast)).count())
                .isEqualTo(1);
    }

    @Test
    void createWorld_sameGroupsAndSeed_givesTheSameDrones() {
        World first = demoWorld();
        World second = demoWorld();

        assertThat(second.agents().stream().map(Agent::position).toList())
                .isEqualTo(first.agents().stream().map(Agent::position).toList());
    }

    @Test
    void createWorld_demoDrones_agentsStartInBounds() {
        World defaultWorld = demoWorld();
        for (Agent agent : defaultWorld.agents()) {
            assertThat(defaultWorld.isInBounds(agent.position()))
                    .as("agent out of bounds: " + agent.position())
                    .isTrue();
        }
    }

    @Test
    void createWorld_scalesObstacleRadiiWithSmallestDimensionRatio() {
        // default dimensions => scale 1.0 => original radii (8/5/6) unchanged
        World defaultWorld = WorldFactory.createWorld(TestDrones.demoDrones(5), new SearchArea(100, 50), 100, new Random(0L));
        assertThat(defaultWorld.obstacles().get(0).radius()).isCloseTo(8.0, within(1e-9));

        // half the depth (the smallest extent) => radii halved so spheres still fit the box
        World smallWorld = WorldFactory.createWorld(TestDrones.demoDrones(5), new SearchArea(100, 25), 100, new Random(0L));
        assertThat(smallWorld.obstacles().get(0).radius()).isCloseTo(4.0, within(1e-9));
    }

    @Test
    void seededId_sameSeed_givesTheSameVersionFourId() {
        UUID firstId = WorldFactory.seededId(new Random(5L));
        UUID secondId = WorldFactory.seededId(new Random(5L));

        assertThat(secondId).isEqualTo(firstId);
        assertThat(firstId.version()).isEqualTo(4);
        assertThat(firstId.variant()).isEqualTo(2);
    }

    @Test
    void createWorld_demoDrones_hasPredator() {
        assertThat(demoWorld().predator()).isNotNull();
    }

    @Test
    void createWorld_withoutPredator_hasNoPredatorAndTheSameDrones() {
        World withPredator = WorldFactory.createWorld(TestDrones.demoDrones(20),
                new SearchArea(100, 50), 100, DemoOptions.withPredator(PredatorConfig.defaults()),
                new Random(42L));
        World withoutPredator = WorldFactory.createWorld(TestDrones.demoDrones(20),
                new SearchArea(100, 50), 100, DemoOptions.withoutPredator(), new Random(42L));

        assertThat(withoutPredator.predator()).isNull();
        // The predator is drawn after the drones: switching it off does not move them.
        assertThat(dronePositions(withoutPredator)).isEqualTo(dronePositions(withPredator));
    }

    @Test
    void createWorld_noDemoObstacles_hasNoObstacleAndTheSameDrones() {
        // A scoring has no obstacle nobody chose: Step 2 searches an open, flat seabed.
        World demo = WorldFactory.createWorld(TestDrones.demoDrones(20), new SearchArea(100, 50),
                100, DemoOptions.withPredator(PredatorConfig.defaults()), new Random(42L));
        World scoring = WorldFactory.createWorld(TestDrones.demoDrones(20),
                new SearchArea(100, 50), 100, DemoOptions.none(), new Random(42L));

        assertThat(demo.obstacles()).hasSize(3);
        assertThat(scoring.obstacles()).isEmpty();
        assertThat(dronePositions(scoring)).isEqualTo(dronePositions(demo));
    }

    private static List<String> dronePositions(World world) {
        return world.agents().stream().map(agent -> agent.id() + " " + agent.position()).toList();
    }

    private static World demoWorld() {
        return WorldFactory.createWorld(TestDrones.demoDrones(20), new Random(42L));
    }
}
