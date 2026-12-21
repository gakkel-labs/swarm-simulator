package fr.gakkel.swarmsimulator.swarmserver.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneIdentity;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneKnowledge;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneMessage;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.KnownDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.TestIdentities;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class PerfectKnowledgeTest {

    private final World world = new World(new SearchArea(100, 50), 80);
    private final Agent first = drone(1, 10);
    private final Agent second = drone(2, 20);
    private final Agent third = drone(3, 30);

    private final Function<Agent, DroneIdentity> identities =
            agent -> TestIdentities.of((int) agent.id().getLeastSignificantBits() - 1, 3,
                    agent.specification().movement());

    private static Agent drone(long id, double east) {
        return new Agent(new UUID(0, id), TestDrones.DEMO_DETECTION_DRONE,
                new Vector3D(east, -40, 25), new Vector3D(id, 0, 0));
    }

    @Test
    void ofEach_givesEachDroneItsTrueMotionAndTheOthersInOrder() {
        List<DroneKnowledge> knowledge =
                PerfectKnowledge.ofEach(List.of(first, second, third), world, identities, 0,
                        List.of());

        assertThat(knowledge).extracting(DroneKnowledge::estimatedMotion)
                .containsExactly(first.motion(), second.motion(), third.motion());
        assertThat(knowledge.get(1).otherDrones()).containsExactly(
                new KnownDrone(0, first.motion()), new KnownDrone(2, third.motion()));
    }

    @Test
    void ofEach_givesEachDroneItsOwnIdentity() {
        List<DroneKnowledge> knowledge =
                PerfectKnowledge.ofEach(List.of(third, first), world, identities, 0, List.of());

        assertThat(knowledge).extracting(DroneKnowledge::identity)
                .containsExactly(identities.apply(third), identities.apply(first));
    }

    @Test
    void ofEach_givesTheLimitsOfTheSearchAreaAndTheObstacles() {
        Obstacle rock = new Obstacle(new Vector3D(50, -40, 25), 5);
        world.addObstacle(rock);

        DroneKnowledge knowledge =
                PerfectKnowledge.ofEach(List.of(first), world, identities, 0, List.of())
                        .get(0);

        assertThat(knowledge.searchArea()).isEqualTo(new SearchArea(100, 50));
        assertThat(knowledge.seabedDepthMeters()).isEqualTo(80);
        assertThat(knowledge.obstacles()).containsExactly(rock);
    }

    @Test
    void ofEach_noPredator_givesNoThreat() {
        DroneKnowledge knowledge =
                PerfectKnowledge.ofEach(List.of(first), world, identities, 0, List.of())
                        .get(0);

        assertThat(knowledge.threatPosition()).isEmpty();
    }

    @Test
    void ofEach_demoPredator_givesItsPositionAsTheThreat() {
        Vector3D predatorPosition = new Vector3D(5, -5, 5);
        world.setPredator(TestDrones.predatorAt(predatorPosition));

        DroneKnowledge knowledge =
                PerfectKnowledge.ofEach(List.of(first), world, identities, 0, List.of())
                        .get(0);

        assertThat(knowledge.threatPosition()).contains(predatorPosition);
    }

    @Test
    void ofEach_givesTheClockToEachDrone() {
        List<DroneKnowledge> knowledge =
                PerfectKnowledge.ofEach(List.of(first, second), world, identities, 90, List.of());

        assertThat(knowledge).extracting(DroneKnowledge::clockSeconds).containsExactly(90.0, 90.0);
    }

    @Test
    void ofEach_eachDroneHearsTheMessagesOfTheOthers_notItsOwn() {
        DroneMessage fromFirst = new DroneMessage.StripCenter(0, 10);
        DroneMessage fromSecond = new DroneMessage.StripCenter(1, 20);
        DroneMessage fromThird = new DroneMessage.StripCenter(2, 30);

        List<DroneKnowledge> knowledge = PerfectKnowledge.ofEach(List.of(first, second, third),
                world, identities, 0, List.of(fromFirst, fromSecond, fromThird));

        assertThat(knowledge.get(1).messagesHeard()).containsExactly(fromFirst, fromThird);
    }
}
