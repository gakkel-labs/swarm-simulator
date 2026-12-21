package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BoidsSearchPatternTest {

    private static final Motion IN_THE_MIDDLE = atRest(50);
    private static final Motion NEIGHBOR = atRest(55);
    private static final Motion TOO_FAR = atRest(90);

    private static final DroneIdentity IDENTITY = TestIdentities.of(0, 1,
            new MovementLimits(1.5, 10, 1, 1.5, 15, 6000));

    private static Motion atRest(double east) {
        return new Motion(new Vector3D(east, -50, 25), Vector3D.ZERO);
    }

    private static DroneKnowledge knowing(List<Motion> otherDrones) {
        return knowing(otherDrones, List.of(), Optional.empty());
    }

    private static DroneKnowledge knowing(List<Motion> otherDrones, List<Obstacle> obstacles,
                                          Optional<Vector3D> threatPosition) {
        List<KnownDrone> known = new ArrayList<>();
        for (int index = 0; index < otherDrones.size(); index++) {
            known.add(new KnownDrone(index + 1, otherDrones.get(index)));
        }
        return new DroneKnowledge(IDENTITY, IN_THE_MIDDLE, known,
                new SearchArea(100, 50), 100, obstacles, threatPosition, 0, List.of());
    }

    private static Vector3D steer(BoidsConfig config, DroneKnowledge knowledge) {
        return new BoidsSearchPattern(config, new Random(7L)).steer(knowledge);
    }

    /** Only the rules a test asks for: every other weight is 0. */
    private static BoidsConfig.Builder noForce() {
        return BoidsConfig.builder().separationWeight(0).alignmentWeight(0).cohesionWeight(0)
                .boundaryRepulsionWeight(0).obstacleAvoidanceWeight(0).threatFleeWeight(0)
                .wanderWeight(0);
    }

    @Test
    void steer_neighborInThePerceptionRadius_goesTowardsIt() {
        BoidsConfig cohesionOnly = noForce().cohesionWeight(1).build();

        assertThat(steer(cohesionOnly, knowing(List.of(NEIGHBOR))))
                .isEqualTo(new Vector3D(1, 0, 0));
    }

    @Test
    void steer_knownDroneBeyondThePerceptionRadius_isIgnored() {
        BoidsConfig config = BoidsConfig.builder().wanderWeight(0.5).build();

        assertThat(steer(config, knowing(List.of(NEIGHBOR, TOO_FAR))))
                .isEqualTo(steer(config, knowing(List.of(NEIGHBOR))));
    }

    @Test
    void steer_threat_fleesIt() {
        BoidsConfig fleeOnly = noForce().threatFleeWeight(1).build();
        Optional<Vector3D> threatToTheEast = Optional.of(NEIGHBOR.position());

        Vector3D steer = steer(fleeOnly, knowing(List.of(), List.of(), threatToTheEast));

        assertThat(steer.x()).isNegative();
    }

    @Test
    void steer_obstacle_movesAwayFromIt() {
        BoidsConfig avoidanceOnly = noForce().obstacleAvoidanceWeight(1).build();
        List<Obstacle> obstacleToTheEast = List.of(new Obstacle(NEIGHBOR.position(), 2));

        Vector3D steer =
                steer(avoidanceOnly, knowing(List.of(), obstacleToTheEast, Optional.empty()));

        assertThat(steer.x()).isNegative();
    }

    @Test
    void steer_wander_comesFromTheGivenRandomGenerator() {
        BoidsConfig wanderOnly = noForce().wanderWeight(1).build();
        Vector3D expected = new BoidsRules(wanderOnly, new Random(7L)).wander();

        assertThat(steer(wanderOnly, knowing(List.of()))).isEqualTo(expected);
    }
}
