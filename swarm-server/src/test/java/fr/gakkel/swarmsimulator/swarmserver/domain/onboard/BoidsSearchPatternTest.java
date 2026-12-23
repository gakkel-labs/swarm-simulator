package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BoidsSearchPatternTest {

    private static final double MIDDLE_EAST = 1500;
    private static final Motion IN_THE_MIDDLE = atRest(MIDDLE_EAST);

    // This drone (place 0) and a second side-scan drone see 100 m; the third drone, a hovering
    // drone, sees 217 m. They all hear each other up to 1 km (#245).
    private static final DroneIdentity SIDE_SCAN = new DroneIdentity(0,
            new MovementLimits(1.5, 10, 1, 1.5, 15, 6000), 1000.0, List.of(100.0, 100.0, 217.0));
    private static final int OTHER_SIDE_SCAN = 1;
    private static final int HOVERING = 2;

    private static Motion atRest(double east) {
        return new Motion(new Vector3D(east, -50, 25), Vector3D.ZERO);
    }

    /** The drone at {@code place}, {@code meters} to the east of this drone. */
    private static KnownDrone eastOf(int place, double meters) {
        return new KnownDrone(place, atRest(MIDDLE_EAST + meters));
    }

    private static DroneKnowledge knowing(List<KnownDrone> otherDrones) {
        return knowing(otherDrones, List.of(), Optional.empty());
    }

    private static DroneKnowledge knowing(List<KnownDrone> otherDrones, List<Obstacle> obstacles,
                                          Optional<Vector3D> threatPosition) {
        return new DroneKnowledge(SIDE_SCAN, IN_THE_MIDDLE, otherDrones,
                new SearchArea(3000, 50), 100, obstacles, threatPosition, 0, List.of());
    }

    private static Vector3D steer(BoidsConfig config, DroneKnowledge knowledge) {
        return new BoidsSearchPattern(config, new PerDroneRandom(7L)).steer(knowledge);
    }

    /** Only the rules a test asks for: every other weight is 0. */
    private static BoidsConfig.Builder noForce() {
        return BoidsConfig.builder().separationWeight(0).alignmentWeight(0).cohesionWeight(0)
                .boundaryRepulsionWeight(0).obstacleAvoidanceWeight(0).threatFleeWeight(0)
                .wanderWeight(0);
    }

    @Nested
    class CohesionAndAlignment {

        @Test
        void steer_droneInModemRange_goesTowardsIt() {
            BoidsConfig cohesionOnly = noForce().cohesionWeight(1).build();

            assertThat(steer(cohesionOnly, knowing(List.of(eastOf(OTHER_SIDE_SCAN, 900)))))
                    .isEqualTo(new Vector3D(1, 0, 0));
        }

        @Test
        void steer_droneBeyondModemRange_isIgnored() {
            BoidsConfig config = BoidsConfig.builder().wanderWeight(0.5).build();
            KnownDrone near = eastOf(OTHER_SIDE_SCAN, 300);

            assertThat(steer(config, knowing(List.of(near, eastOf(HOVERING, 1100)))))
                    .isEqualTo(steer(config, knowing(List.of(near))));
        }

        @Test
        void steer_droneInModemRange_alignsWithIt() {
            BoidsConfig alignmentOnly = noForce().alignmentWeight(1).build();
            KnownDrone goingNorth = new KnownDrone(OTHER_SIDE_SCAN,
                    new Motion(new Vector3D(MIDDLE_EAST + 800, -50, 25), new Vector3D(0, 0, 1)));

            assertThat(steer(alignmentOnly, knowing(List.of(goingNorth))))
                    .isEqualTo(new Vector3D(0, 0, 1));
        }
    }

    @Nested
    class Separation {

        @Test
        void steer_droneCloserThanTheSwath_movesAwayFromIt() {
            BoidsConfig separationOnly = noForce().separationWeight(1).build();

            Vector3D steer = steer(separationOnly, knowing(List.of(eastOf(OTHER_SIDE_SCAN, 60))));

            // 60 m inside the 100 m swath: pushed with (100 - 60) / 100 (#246)
            assertThat(steer.x()).isCloseTo(-0.4, within(1e-9));
            assertThat(steer.y()).isZero();
            assertThat(steer.z()).isZero();
        }

        @Test
        void steer_droneFartherThanTheSwath_doesNotPushAway() {
            BoidsConfig separationOnly = noForce().separationWeight(1).build();

            Vector3D steer =
                    steer(separationOnly, knowing(List.of(eastOf(OTHER_SIDE_SCAN, 300))));

            assertThat(steer).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void steer_droneThatSeesWider_pushesAwayUpToItsSwath() {
            BoidsConfig separationOnly = noForce().separationWeight(1).build();

            // 150 m: farther than the 100 m of this drone, closer than the 217 m of the other.
            Vector3D steer = steer(separationOnly, knowing(List.of(eastOf(HOVERING, 150))));

            assertThat(steer.x()).isNegative();
            assertThat(steer.y()).isZero();
            assertThat(steer.z()).isZero();
        }
    }

    @Test
    void steer_threat_fleesIt() {
        BoidsConfig fleeOnly = noForce().threatFleeWeight(1).build();
        Optional<Vector3D> threatToTheEast = Optional.of(eastOf(OTHER_SIDE_SCAN, 5).position());

        Vector3D steer = steer(fleeOnly, knowing(List.of(), List.of(), threatToTheEast));

        assertThat(steer.x()).isNegative();
    }

    @Test
    void steer_obstacle_movesAwayFromIt() {
        BoidsConfig avoidanceOnly = noForce().obstacleAvoidanceWeight(1).build();
        List<Obstacle> obstacleToTheEast =
                List.of(new Obstacle(eastOf(OTHER_SIDE_SCAN, 5).position(), 2));

        Vector3D steer =
                steer(avoidanceOnly, knowing(List.of(), obstacleToTheEast, Optional.empty()));

        assertThat(steer.x()).isNegative();
    }

    @Test
    void steer_wander_comesFromTheRandomGeneratorOfTheDrone() {
        BoidsConfig wanderOnly = noForce().wanderWeight(1).build();
        Vector3D expected = BoidsRules.wander(new PerDroneRandom(7L).of(SIDE_SCAN.launchIndex()));

        assertThat(steer(wanderOnly, knowing(List.of()))).isEqualTo(expected);
    }

    @Test
    void steer_anotherDroneSteeredBefore_givesTheSameForce() {
        BoidsConfig wanderOnly = noForce().wanderWeight(1).build();
        DroneIdentity otherIdentity = new DroneIdentity(OTHER_SIDE_SCAN, SIDE_SCAN.movement(),
                SIDE_SCAN.modemRangeMeters(), SIDE_SCAN.swathWidthsMeters());
        DroneKnowledge ofTheOther = new DroneKnowledge(otherIdentity, IN_THE_MIDDLE, List.of(),
                new SearchArea(3000, 50), 100, List.of(), Optional.empty(), 0, List.of());
        BoidsSearchPattern pattern =
                new BoidsSearchPattern(wanderOnly, new PerDroneRandom(7L));

        pattern.steer(ofTheOther);

        // The other drone may be lost or not: this one draws the same numbers (#223).
        assertThat(pattern.steer(knowing(List.of())))
                .isEqualTo(steer(wanderOnly, knowing(List.of())));
    }
}
