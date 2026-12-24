package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PerDroneRandom;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** The swarm behaviour measured during a mission run (#195). */
class SimulationSwarmBehaviourTest {

    private static final double STEP = 1.0;
    private static final double LIMIT_TIME_SECONDS = 2 * 3600.0;

    /** 2 x 2 km, 100 m of working depth for the torpedo, 2 hours. */
    private static final Mission MISSION = new Mission(new SearchArea(2000, 2000), 115,
            LossRiskLevel.NONE, Optional.of(new DropPoint(1000, 1000)),
            Optional.of(Duration.ofHours(2)));

    private static Simulation withDroneCarrier(int droneCount) {
        FleetConfiguration fleet = FleetConfiguration.ofOneModel(
                        TestDrones.scoringHoveringDrone(), droneCount,
                        new SearchPatternSettings.Boids(BoidsConfig.builder().build()))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return Simulation.create(fleet, MISSION, Scenario.withoutWreck(42L),
                EndConditions.missionEnd(LIMIT_TIME_SECONDS, MISSION.coverageGoals()),
                DemoOptions.none());
    }

    // Two drones 5 m apart that never move, in a run that ends: a near-collision at once.
    private static Simulation twoStillDronesClose(LossRiskLevel lossRisk,
                                                  Function<UUID, Random> lossRandom) {
        World world = new World(new SearchArea(200, 200), 100);
        world.addAgent(new Agent(new UUID(0, 1), TestDrones.DEMO_DETECTION_DRONE,
                new Vector3D(100, -50, 100), Vector3D.ZERO));
        world.addAgent(new Agent(new UUID(0, 2), TestDrones.DEMO_DETECTION_DRONE,
                new Vector3D(105, -50, 100), Vector3D.ZERO));
        return new Simulation(world, anyKnowledge -> Vector3D.ZERO, new Random(1L), lossRisk,
                lossRandom, false, EndConditions.missionEnd(LIMIT_TIME_SECONDS));
    }

    private static void runFor(Simulation simulation, double seconds) {
        // A run with no drone left ends at once: no step after it.
        while (!simulation.isOver() && simulation.clock().elapsedSeconds() < seconds) {
            simulation.step(STEP);
        }
    }

    @Test
    void swarmBehaviour_twoDronesClose_countsANearCollision() {
        // Arrange
        Simulation simulation = twoStillDronesClose(LossRiskLevel.NONE,
                new PerDroneRandom(1L)::of);

        // Act
        runFor(simulation, 10);

        // Assert
        assertThat(simulation.swarmBehaviour().orElseThrow().nearCollisions()).isEqualTo(1);
    }

    @Test
    void swarmBehaviour_lostDrones_areNotCounted() {
        // Arrange: a draw of 0 loses every drone in the water at the first step.
        Random alwaysLost = new Random() {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        };
        Simulation simulation = twoStillDronesClose(LossRiskLevel.EXTREME,
                anyDroneId -> alwaysLost);

        // Act
        runFor(simulation, 10);

        // Assert
        SwarmBehaviour behaviour = simulation.swarmBehaviour().orElseThrow();
        assertThat(behaviour.nearCollisions()).isZero();
        assertThat(behaviour.droneHours()).isZero();
    }

    @Test
    void swarmBehaviour_dronesStillDiving_areNotCounted() {
        // Arrange: the small 4-thruster drone is in the water at 60 s and dives for 210 s.
        Simulation simulation = withDroneCarrier(3);

        // Act
        runFor(simulation, 250);

        // Assert
        assertThat(simulation.swarmBehaviour().orElseThrow().droneHours()).isZero();
    }

    @Test
    void runToEnd_givesTheSwarmBehaviourOfTheDronesThatSearched() {
        // Arrange
        Simulation simulation = withDroneCarrier(3);

        // Act
        SimulationResult result = simulation.runToEnd(STEP);

        // Assert: the drones searched, but not during the dive, the ascent and at the surface.
        SwarmBehaviour behaviour = result.swarmBehaviour().orElseThrow();
        assertThat(behaviour.droneHours()).isPositive()
                .isLessThan(result.resourcesUsed().orElseThrow().hoursInWater());
        assertThat(behaviour.meanNeighbourDistanceMeters()).isPresent();
    }

    @Test
    void runToEnd_dronesFlyingTogether_searchTheSameSeabedTwice() {
        // Arrange: Boids keeps the three drones close, so their sonars look at the same seabed.
        Simulation simulation = withDroneCarrier(3);

        // Act
        SimulationResult result = simulation.runToEnd(STEP);

        // Assert
        assertThat(result.swarmBehaviour().orElseThrow().overlapPercent())
                .isPositive().isLessThanOrEqualTo(100);
    }

    @Test
    void swarmBehaviour_liveDemo_isEmpty() {
        // The live demo never ends: it does not pay for values nobody reads.
        Simulation liveDemo = new Simulation(new World(100, 100, 50),
                anyKnowledge -> Vector3D.ZERO, new Random(1L));

        liveDemo.step(STEP);

        assertThat(liveDemo.swarmBehaviour()).isEmpty();
    }

    @Test
    void configurationNotPossible_hasNoSwarmBehaviour() {
        assertThat(SimulationResult.configurationNotPossible(true).swarmBehaviour()).isEmpty();
    }
}
