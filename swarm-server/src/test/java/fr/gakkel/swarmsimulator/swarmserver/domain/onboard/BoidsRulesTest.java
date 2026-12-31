package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BoidsRulesTest {

    private static final double DELTA = 1e-9;
    private static final BoidsConfig DEFAULT_CONFIG = BoidsConfig.builder().build();

    private BoidsRules rules;
    private Vector3D dronePosition;

    @BeforeEach
    void setUp() {
        rules = new BoidsRules(DEFAULT_CONFIG, new PerDroneRandom(0L));
        dronePosition = new Vector3D(0, 0, 0);
    }

    private static Motion atRest(Vector3D position) {
        return new Motion(position, Vector3D.ZERO);
    }

    private static TooCloseNeighbor tooClose(Vector3D position, double separationRadiusMeters) {
        return new TooCloseNeighbor(position, separationRadiusMeters);
    }

    @Nested
    class Separation {

        private static final double RADIUS = 100.0;

        @Test
        void noNeighbors_returnsZero() {
            assertThat(rules.separation(dronePosition, List.of())).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void coLocatedNeighbor_returnsZero() {
            var coLocated = tooClose(new Vector3D(0, 0, 0), RADIUS);

            assertThat(rules.separation(dronePosition, List.of(coLocated)))
                    .isEqualTo(Vector3D.ZERO);
        }

        @Test
        void neighborAtHalfTheRadius_pushesAwayWithHalfTheStrength() {
            var neighbor = tooClose(new Vector3D(50, 0, 0), RADIUS);

            var result = rules.separation(dronePosition, List.of(neighbor));

            assertThat(result.x()).isCloseTo(-0.5, within(DELTA));
            assertThat(result.y()).isCloseTo(0.0, within(DELTA));
            assertThat(result.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void closerNeighbor_pushesHarder() {
            var close = rules.separation(dronePosition,
                    List.of(tooClose(new Vector3D(25, 0, 0), RADIUS)));
            var far = rules.separation(dronePosition,
                    List.of(tooClose(new Vector3D(75, 0, 0), RADIUS)));

            assertThat(close.magnitude() > far.magnitude()).isTrue();
        }

        @Test
        void neighborAtTheEdgeOfTheRadius_barelyPushes() {
            var neighbor = tooClose(new Vector3D(99.9, 0, 0), RADIUS);

            var result = rules.separation(dronePosition, List.of(neighbor));

            assertThat(result.magnitude() < 0.01).isTrue();
        }

        @Test
        void eachNeighborUsesTheRadiusOfItsPair() {
            // 50 m inside a 100 m radius is half; inside a 200 m radius it is three quarters
            var neighbor = tooClose(new Vector3D(50, 0, 0), 200.0);

            var result = rules.separation(dronePosition, List.of(neighbor));

            assertThat(result.x()).isCloseTo(-0.75, within(DELTA));
        }

        @Test
        void twoNeighborsOnTheSameSide_addUp() {
            var first  = tooClose(new Vector3D(75, 0, 0), RADIUS);
            var second = tooClose(new Vector3D(75, 0, 0), RADIUS);

            var result = rules.separation(dronePosition, List.of(first, second));

            assertThat(result.x()).isCloseTo(-0.5, within(DELTA));
        }

        @Test
        void manyCloseNeighbors_pushNoHarderThanOne() {
            var first  = tooClose(new Vector3D(10, 0, 0), RADIUS);
            var second = tooClose(new Vector3D(10, 0, 0), RADIUS);

            var result = rules.separation(dronePosition, List.of(first, second));

            assertThat(result.x()).isCloseTo(-1.0, within(DELTA));
        }

        @Test
        void twoSymmetricNeighbors_forcesCancel() {
            var left  = tooClose(new Vector3D(-5, 0, 0), RADIUS);
            var right = tooClose(new Vector3D( 5, 0, 0), RADIUS);

            var result = rules.separation(dronePosition, List.of(left, right));

            assertThat(result).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void twoDronesTooClose_generateOpposingForces() {
            var first  = new Vector3D(0, 0, 0);
            var second = new Vector3D(50, 0, 0);

            var forceOnFirst  = rules.separation(first, List.of(tooClose(second, RADIUS)));
            var forceOnSecond = rules.separation(second, List.of(tooClose(first, RADIUS)));

            assertThat(forceOnFirst.x()).isCloseTo(-0.5, within(DELTA));
            assertThat(forceOnSecond.x()).isCloseTo(0.5, within(DELTA));
        }
    }

    @Nested
    class Alignment {

        @Test
        void noNeighbors_returnsZero() {
            assertThat(rules.alignment(List.of())).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void neighborsWithSameVelocity_returnsThatDirection() {
            var n1 = new Motion(new Vector3D(5, 0, 0), new Vector3D(3, 0, 0));
            var n2 = new Motion(new Vector3D(-5, 0, 0), new Vector3D(3, 0, 0));

            var result = rules.alignment(List.of(n1, n2));

            assertThat(result.x()).isCloseTo(1.0, within(DELTA));
            assertThat(result.y()).isCloseTo(0.0, within(DELTA));
            assertThat(result.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void neighborsWithOppositeVelocities_forcesCancel() {
            var n1 = new Motion(new Vector3D(5, 0, 0), new Vector3D(1, 0, 0));
            var n2 = new Motion(new Vector3D(-5, 0, 0), new Vector3D(-1, 0, 0));

            var result = rules.alignment(List.of(n1, n2));

            assertThat(result).isEqualTo(Vector3D.ZERO);
        }
    }

    @Nested
    class Cohesion {

        @Test
        void noNeighbors_returnsZero() {
            assertThat(rules.cohesion(dronePosition, List.of())).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void oneNeighbor_returnsDirectionTowardNeighbor() {
            var neighbor = atRest(new Vector3D(10, 0, 0));

            var result = rules.cohesion(dronePosition, List.of(neighbor));

            assertThat(result.x()).isCloseTo(1.0, within(DELTA));
            assertThat(result.y()).isCloseTo(0.0, within(DELTA));
            assertThat(result.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void twoNeighbors_returnsDirectionTowardCentroid() {
            var n1 = atRest(new Vector3D(4, 0, 0));
            var n2 = atRest(new Vector3D(6, 0, 0));

            var result = rules.cohesion(dronePosition, List.of(n1, n2));

            assertThat(result.x()).isCloseTo(1.0, within(DELTA));
            assertThat(result.y()).isCloseTo(0.0, within(DELTA));
            assertThat(result.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void threeAgentsInLine_outerAgentPulledTowardSwarmCenter() {
            // agent A at (0,0,0), neighbours B(10,0,0) and C(20,0,0)
            // centroid of neighbours = (15,0,0) → cohesion force points +x
            var b = atRest(new Vector3D(10, 0, 0));
            var c = atRest(new Vector3D(20, 0, 0));

            var result = rules.cohesion(dronePosition, List.of(b, c));

            assertThat(result.x()).isCloseTo(1.0, within(DELTA));
            assertThat(result.y()).isCloseTo(0.0, within(DELTA));
            assertThat(result.z()).isCloseTo(0.0, within(DELTA));
        }
    }

    @Nested
    class Steer {

        @Test
        void onlySeparationActive_equalsWeightedSeparation() {
            var config = BoidsConfig.builder().separationWeight(2.0).alignmentWeight(0.0).cohesionWeight(0.0).boundaryRepulsionWeight(0.0).build();
            var separationOnlyRules = new BoidsRules(config, new PerDroneRandom(0L));
            var neighbor = tooClose(new Vector3D(5, 0, 0), 10.0);

            var steer = separationOnlyRules.steer(dronePosition, List.of(neighbor),
                    List.of(atRest(neighbor.position())));
            var expected = separationOnlyRules.separation(dronePosition, List.of(neighbor)).scale(2.0);

            assertThat(steer.x()).isCloseTo(expected.x(), within(DELTA));
            assertThat(steer.y()).isCloseTo(expected.y(), within(DELTA));
            assertThat(steer.z()).isCloseTo(expected.z(), within(DELTA));
        }

        @Test
        void steer_neighborTooCloseAndHeard_producesExpectedVector() {
            // agent at origin, neighbor at (5,0,0) moving up (0,1,0)
            // separation → (-0.5,0,0)*1.8 = (-0.9, 0,0)  (5 m inside a 10 m radius)
            // alignment  → ( 0,1,0)*1.5   = ( 0.0,1.5,0)
            // cohesion   → ( 1,0,0)*1.5   = ( 1.5, 0,0)
            // steer      → (0.6, 1.5, 0.0)
            var config = BoidsConfig.builder()
                    .separationWeight(1.8).alignmentWeight(1.5).cohesionWeight(1.5)
                    .boundaryRepulsionWeight(0.0).build();
            var fixedRules = new BoidsRules(config, new PerDroneRandom(0L));
            var neighbor = new Motion(new Vector3D(5, 0, 0), new Vector3D(0, 1, 0));

            var steer = fixedRules.steer(dronePosition,
                    List.of(tooClose(neighbor.position(), 10.0)), List.of(neighbor));

            assertThat(steer.x()).isCloseTo(0.6, within(DELTA));
            assertThat(steer.y()).isCloseTo(1.5, within(DELTA));
            assertThat(steer.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void steer_neighborHeardButNotTooClose_onlyAlignsAndJoins() {
            var config = BoidsConfig.builder()
                    .separationWeight(1.8).alignmentWeight(1.5).cohesionWeight(1.5)
                    .boundaryRepulsionWeight(0.0).build();
            var fixedRules = new BoidsRules(config, new PerDroneRandom(0L));
            var neighbor = new Motion(new Vector3D(5, 0, 0), new Vector3D(0, 1, 0));

            var steer = fixedRules.steer(dronePosition, List.of(), List.of(neighbor));

            // alignment (0, 1.5, 0) + cohesion (1.5, 0, 0), no separation
            assertThat(steer.x()).isCloseTo(1.5, within(DELTA));
            assertThat(steer.y()).isCloseTo(1.5, within(DELTA));
            assertThat(steer.z()).isCloseTo(0.0, within(DELTA));
        }
    }

    @Nested
    class BoundaryRepulsion {

        private static final SearchArea SEARCH_AREA = new SearchArea(100, 50);
        private static final double SEABED_DEPTH = 100;

        @Test
        void farFromWalls_returnsZero() {
            var position = new Vector3D(50, -50, 25);
            assertThat(rules.boundaryRepulsion(position, SEARCH_AREA, SEABED_DEPTH))
                    .isEqualTo(Vector3D.ZERO);
        }

        @Test
        void nearXMinWall_forcePushesPositiveX() {
            var position = new Vector3D(5, -50, 25);
            var force = rules.boundaryRepulsion(position, SEARCH_AREA, SEABED_DEPTH);
            assertThat(force.x() > 0).as("force should push away from x=0 wall").isTrue();
            assertThat(force.y()).isCloseTo(0.0, within(DELTA));
            assertThat(force.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void atExactRadiusBoundary_returnsZero() {
            var position = new Vector3D(DEFAULT_CONFIG.boundaryRepulsionRadius(), -50, 25);
            assertThat(rules.boundaryRepulsion(position, SEARCH_AREA, SEABED_DEPTH))
                    .isEqualTo(Vector3D.ZERO);
        }

        @Test
        void nearXMaxWall_forcePushesNegativeX_andYZAreZero() {
            var position = new Vector3D(95, -50, 25);
            var force = rules.boundaryRepulsion(position, SEARCH_AREA, SEABED_DEPTH);
            assertThat(force.x() < 0).as("force should push away from x=width wall").isTrue();
            assertThat(force.y()).isCloseTo(0.0, within(DELTA));
            assertThat(force.z()).isCloseTo(0.0, within(DELTA));
        }

        // The Y axis goes from the seabed (negative) to 0 at the surface (ADR-0007).
        @Test
        void nearSurface_forcePushesDown() {
            var position = new Vector3D(50, -5, 25);
            var force = rules.boundaryRepulsion(position, SEARCH_AREA, SEABED_DEPTH);
            assertThat(force.y() < 0)
                    .as("force should push away from the surface (y = 0)")
                    .isTrue();
            assertThat(force.x()).isCloseTo(0.0, within(DELTA));
            assertThat(force.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void nearSeabed_forcePushesUp() {
            var position = new Vector3D(50, -95, 25);
            var force = rules.boundaryRepulsion(position, SEARCH_AREA, SEABED_DEPTH);
            assertThat(force.y() > 0)
                    .as("force should push away from the seabed (y = -height)")
                    .isTrue();
            assertThat(force.x()).isCloseTo(0.0, within(DELTA));
            assertThat(force.z()).isCloseTo(0.0, within(DELTA));
        }
    }

    @Nested
    class ObstacleAvoidance {

        @Test
        void emptyObstacles_returnsZero() {
            assertThat(rules.obstacleAvoidance(dronePosition, List.of())).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void agentBeyondAvoidanceRadius_returnsZero() {
            // avoidanceRadius=8, obstacle r=2 at (20,0,0), agent at (0,0,0) → gap=18 > 8 → no force
            var obstacle = new Obstacle(new Vector3D(20, 0, 0), 2.0);

            assertThat(rules.obstacleAvoidance(dronePosition, List.of(obstacle)))
                    .isEqualTo(Vector3D.ZERO);
        }

        @Test
        void agentInsideAvoidanceRadius_pushesAwayFromObstacleCenter() {
            // obstacle r=2 at (5,0,0), agent at (0,0,0): gap=3, force points in -x direction
            var obstacle = new Obstacle(new Vector3D(5, 0, 0), 2.0);

            var force = rules.obstacleAvoidance(dronePosition, List.of(obstacle));

            assertThat(force.x() < 0)
                    .as("force should push agent away from obstacle along -x")
                    .isTrue();
            assertThat(force.y()).isCloseTo(0.0, within(DELTA));
            assertThat(force.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void closerAgentReceivesStrongerForce() {
            // obstacle r=2 at x=10 → surface at x=8 (left side)
            // farPosition at x=4 → 4u from the surface; nearPosition at x=7 → 1u from the surface
            // "far"/"near" labels refer to distance from the OBSTACLE SURFACE, not from the origin
            var obstacle = new Obstacle(new Vector3D(10, 0, 0), 2.0);
            var farPosition = new Vector3D(4, 0, 0);
            var nearPosition = new Vector3D(7, 0, 0);

            double farMag  = rules.obstacleAvoidance(farPosition,  List.of(obstacle)).magnitude();
            double nearMag = rules.obstacleAvoidance(nearPosition, List.of(obstacle)).magnitude();

            assertThat(nearMag > farMag)
                    .as("agent closer to obstacle must receive stronger force (near="
                            + nearMag + " far=" + farMag + ")")
                    .isTrue();
        }

        @Test
        void atSurface_strengthIsOne() {
            // obstacle r=2 at (5,0,0), agent at (3,0,0) → distance=2, gap=0, t=0, exp(0)=1.0
            var obstacle = new Obstacle(new Vector3D(5, 0, 0), 2.0);
            var surfacePosition = new Vector3D(3, 0, 0);

            var force = rules.obstacleAvoidance(surfacePosition, List.of(obstacle));

            assertThat(force.magnitude()).isCloseTo(1.0, within(DELTA));
            assertThat(force.x()).isCloseTo(-1.0, within(DELTA));
        }

        @Test
        void agentInsideObstacle_strengthSaturatesToOne() {
            // obstacle r=5 at (10,0,0), agent at (12,0,0) → distance=2, gap=-3 → t=max(-3,0)/8=0, strength=1
            var obstacle = new Obstacle(new Vector3D(10, 0, 0), 5.0);
            var insidePosition = new Vector3D(12, 0, 0);

            var force = rules.obstacleAvoidance(insidePosition, List.of(obstacle));

            assertThat(force.magnitude()).isCloseTo(1.0, within(DELTA));
            assertThat(force.x() > 0)
                    .as("agent inside obstacle should be pushed outward along +x")
                    .isTrue();
        }

        @Test
        void agentAtObstacleCenter_returnsZero() {
            // degenerate: no defined direction, skip rather than NaN
            var obstacle = new Obstacle(new Vector3D(0, 0, 0), 2.0);

            assertThat(rules.obstacleAvoidance(dronePosition, List.of(obstacle)))
                    .isEqualTo(Vector3D.ZERO);
        }

        @Test
        void twoSymmetricObstacles_forcesCancel() {
            var left  = new Obstacle(new Vector3D(-5, 0, 0), 1.0);
            var right = new Obstacle(new Vector3D( 5, 0, 0), 1.0);

            var force = rules.obstacleAvoidance(dronePosition, List.of(left, right));

            assertThat(force.x()).isCloseTo(0.0, within(DELTA));
            assertThat(force.y()).isCloseTo(0.0, within(DELTA));
            assertThat(force.z()).isCloseTo(0.0, within(DELTA));
        }
    }

    @Nested
    class ThreatFlee {

        @Test
        void whenAgentInRange_returnsRepulsionVector() {
            var position = new Vector3D(5, 0, 0);
            var threat = Vector3D.ZERO;

            var result = rules.threatFlee(position, threat);

            assertThat(result.x() > 0)
                    .as("repulsion should point away from the threat (x+)")
                    .isTrue();
            assertThat(result.y()).isCloseTo(0.0, within(DELTA));
            assertThat(result.z()).isCloseTo(0.0, within(DELTA));
        }

        @Test
        void whenAgentOutsideFleeRadius_returnsZero() {
            var config = BoidsConfig.builder().threatFleeRadius(15.0).build();
            var localRules = new BoidsRules(config, new PerDroneRandom(0L));
            var position = new Vector3D(20, 0, 0);
            var threat = Vector3D.ZERO;

            var result = localRules.threatFlee(position, threat);

            assertThat(result).isEqualTo(Vector3D.ZERO);
        }

        @Test
        void coLocatedWithThreat_returnsZero() {
            var position = Vector3D.ZERO;
            var threat = Vector3D.ZERO;

            var result = rules.threatFlee(position, threat);

            assertThat(result).isEqualTo(Vector3D.ZERO);
        }
    }
}
