package fr.gakkel.swarmsimulator.swarmserver.simulation;


import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.BoidsSearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PerDroneRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Random;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.*;

class SimulationLoopTest {

    private static final BoidsConfig CONFIG = BoidsConfig.builder().build();
    private static final DiagnosticsConfig DIAGNOSTICS = DiagnosticsConfig.builder().build();
    private static final double REFERENCE_SPEED =
            TestDrones.DEMO_DETECTION_DRONE.cruiseSpeedMetersPerSecond();

    private World world;
    private SimulationLoop loop;

    private Simulation createSimulation() {
        return new Simulation(world, new BoidsSearchPattern(CONFIG, new PerDroneRandom(2L)),
                new Random(1L));
    }

    @BeforeEach
    void setUp() {
        world = WorldFactory.createWorld(TestDrones.demoDrones(10), new Random(0L));
        loop = new SimulationLoop(createSimulation(), REFERENCE_SPEED, DIAGNOSTICS,
                mock(ScheduledExecutorService.class), null);
    }

    @Test
    void tick_movesTheSimulationForwardByOneThirtiethOfASecond() {
        Simulation simulation = createSimulation();
        var liveLoop = new SimulationLoop(simulation, REFERENCE_SPEED, DIAGNOSTICS,
                mock(ScheduledExecutorService.class), null);

        for (int tick = 0; tick < SimulationLoop.TICK_RATE_HZ; tick++) liveLoop.tick();

        assertThat(simulation.clock().elapsedSeconds()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void tick_runAlreadyOver_doesNotStepAgainAndDoesNotThrow() {
        Simulation simulation = new Simulation(world, anyKnowledge -> Vector3D.ZERO,
                new Random(1L), LossRiskLevel.NONE, new PerDroneRandom(3L)::of, false,
                EndConditions.missionEnd(1.0));
        simulation.step(1.0);
        var liveLoop = new SimulationLoop(simulation, REFERENCE_SPEED, DIAGNOSTICS,
                mock(ScheduledExecutorService.class), null);

        assertThatCode(liveLoop::tick).doesNotThrowAnyException();
        assertThat(simulation.clock().elapsedSeconds()).isEqualTo(1.0);
    }

    @Nested
    class ComputeCentroid {

        @Test
        void singleAgent_centroidEqualsItsPosition() {
            var agent = TestDrones.droneAt(new Vector3D(10, 20, 30));
            assertThat(SimulationLoop.computeCentroid(List.of(agent)))
                    .isEqualTo(new Vector3D(10, 20, 30));
        }

        @Test
        void twoSymmetricAgents_centroidIsOrigin() {
            var leftAgent  = TestDrones.droneAt(new Vector3D(-5, 0, 0));
            var rightAgent = TestDrones.droneAt(new Vector3D( 5, 0, 0));
            assertThat(SimulationLoop.computeCentroid(List.of(leftAgent, rightAgent)))
                    .isEqualTo(new Vector3D(0, 0, 0));
        }
    }

    @Nested
    class ComputePositionStandardDeviation {

        @Test
        void allAgentsAtSamePosition_sigmaIsZero() {
            var firstAgent  = TestDrones.droneAt(new Vector3D(5, 5, 5));
            var secondAgent = TestDrones.droneAt(new Vector3D(5, 5, 5));
            Vector3D centroid = SimulationLoop.computeCentroid(List.of(firstAgent, secondAgent));
            assertThat(SimulationLoop.computePositionStandardDeviation(
                    List.of(firstAgent, secondAgent), centroid))
                    .isCloseTo(0.0, within(1e-9));
        }

        @Test
        void twoAgentsSymmetric_sigmaEqualsDistanceToCentroid() {
            // each agent is 5u from centroid → σ = sqrt((5² + 5²) / 2) = 5
            var firstAgent  = TestDrones.droneAt(new Vector3D(0, 0, 0));
            var secondAgent = TestDrones.droneAt(new Vector3D(10, 0, 0));
            Vector3D centroid = SimulationLoop.computeCentroid(List.of(firstAgent, secondAgent));
            assertThat(SimulationLoop.computePositionStandardDeviation(
                    List.of(firstAgent, secondAgent), centroid))
                    .isCloseTo(5.0, within(1e-9));
        }

        @Test
        void scatteredAgents_haveHigherSigmaThanConvergedAgents() {
            var converged = List.of(TestDrones.droneAt(new Vector3D(0, 0, 0)), TestDrones.droneAt(new Vector3D(1, 0, 0)), TestDrones.droneAt(new Vector3D(0, 1, 0)));
            var scattered = List.of(TestDrones.droneAt(new Vector3D(0, 0, 0)), TestDrones.droneAt(new Vector3D(50, 0, 0)), TestDrones.droneAt(new Vector3D(0, 50, 0)));

            double sigmaC = SimulationLoop.computePositionStandardDeviation(converged, SimulationLoop.computeCentroid(converged));
            double sigmaS = SimulationLoop.computePositionStandardDeviation(scattered, SimulationLoop.computeCentroid(scattered));

            assertThat(sigmaS > sigmaC)
                    .as("scattered σ=" + sigmaS + " should exceed converged σ=" + sigmaC)
                    .isTrue();
        }
    }

    @Nested
    class MinObstacleGap {

        @Test
        void noObstacles_returnsPositiveInfinity() {
            var agent = TestDrones.droneAt(new Vector3D(50, 50, 25));

            double gap = SimulationLoop.minObstacleGap(List.of(agent), List.of());

            assertThat(gap).isEqualTo(Double.POSITIVE_INFINITY);
        }

        @Test
        void oneAgentOneObstacle_returnsDistanceToSurface() {
            var agent = TestDrones.droneAt(new Vector3D(0, 0, 0));
            var obstacle = new Obstacle(new Vector3D(10, 0, 0), 3.0);

            double gap = SimulationLoop.minObstacleGap(List.of(agent), List.of(obstacle));

            assertThat(gap).isCloseTo(7.0, within(1e-9));  // 10 - 3 = 7
        }

        @Test
        void picksSmallestGapAcrossAllPairs() {
            var nearAgent = TestDrones.droneAt(new Vector3D(0, 0, 0));
            var farAgent  = TestDrones.droneAt(new Vector3D(100, 0, 0));
            var farObstacle  = new Obstacle(new Vector3D(50, 0, 0), 1.0);   // gap from nearAgent = 49
            var nearObstacle = new Obstacle(new Vector3D(5, 0, 0), 2.0);    // gap from nearAgent = 3 ← min

            double gap = SimulationLoop.minObstacleGap(List.of(nearAgent, farAgent), List.of(farObstacle, nearObstacle));

            assertThat(gap).isCloseTo(3.0, within(1e-9));
        }

        @Test
        void agentInsideObstacle_returnsNegativeGap() {
            var agent = TestDrones.droneAt(new Vector3D(10, 0, 0));
            var obstacle = new Obstacle(new Vector3D(10, 0, 0), 5.0);  // agent at center

            double gap = SimulationLoop.minObstacleGap(List.of(agent), List.of(obstacle));

            assertThat(gap).isCloseTo(-5.0, within(1e-9));
        }
    }

    @Nested
    class CountAgentsInsideObstacles {

        @Test
        void noPenetration_returnsZero() {
            var outside = TestDrones.droneAt(new Vector3D(0, 0, 0));
            var obstacle = new Obstacle(new Vector3D(50, 50, 25), 5.0);

            assertThat(SimulationLoop.countAgentsInsideObstacles(
                    List.of(outside), List.of(obstacle)))
                    .isEqualTo(0);
        }

        @Test
        void oneInside_returnsOne() {
            var inside  = TestDrones.droneAt(new Vector3D(11, 0, 0));  // 1u from center, radius 3 → inside
            var outside = TestDrones.droneAt(new Vector3D(50, 0, 0));
            var obstacle = new Obstacle(new Vector3D(10, 0, 0), 3.0);

            long count = SimulationLoop.countAgentsInsideObstacles(List.of(inside, outside), List.of(obstacle));

            assertThat(count).isEqualTo(1);
        }

        @Test
        void multipleObstacles_agentCountedOnceEvenIfInsideSeveral() {
            var agent = TestDrones.droneAt(new Vector3D(10, 0, 0));
            var firstObstacle  = new Obstacle(new Vector3D(10, 0, 0), 3.0);  // contains agent
            var secondObstacle = new Obstacle(new Vector3D(11, 0, 0), 3.0);  // also contains agent

            long count = SimulationLoop.countAgentsInsideObstacles(List.of(agent), List.of(firstObstacle, secondObstacle));

            assertThat(count).isEqualTo(1);
        }
    }


    @Nested
    class Robustness {

        @Test
        void tick_withEmptySwarm_keepsTheLastSpreadInsteadOfNaN() {
            // All drones can be eaten by the predator: the swarm is empty until they respawn.
            // Design choice: an empty swarm has no spread to measure, so the last value is kept.
            loop.tick();
            double spreadWithDrones = loop.cohesionSpreadM();
            for (Agent agent : List.copyOf(world.agents())) world.removeAgent(agent);

            loop.tick();

            assertThat(spreadWithDrones > 0).as("the swarm of 10 drones has a spread").isTrue();
            assertThat(loop.cohesionSpreadM()).isCloseTo(spreadWithDrones, within(1e-12));
        }

        @Test
        void scheduledTick_whenTickThrows_doesNotPropagateTheException() {
            // scheduleAtFixedRate stops a task for good, with no log, if it throws once.
            CohesionCsvExporter failingExporter = mock(CohesionCsvExporter.class);
            doThrow(new IllegalStateException("disk full")).when(failingExporter)
                    .record(anyDouble(), anyDouble());
            ScheduledExecutorService mockExecutor = mock(ScheduledExecutorService.class);
            var testLoop = new SimulationLoop(createSimulation(),
                    REFERENCE_SPEED, DIAGNOSTICS, mockExecutor, failingExporter);
            ArgumentCaptor<Runnable> tickCaptor = ArgumentCaptor.forClass(Runnable.class);
            testLoop.start();
            verify(mockExecutor).scheduleAtFixedRate(tickCaptor.capture(), anyLong(), anyLong(), any());
            Runnable scheduledTick = tickCaptor.getValue();

            assertThatCode(() -> {
                for (int tick = 0; tick < SimulationLoop.TICK_RATE_HZ; tick++) scheduledTick.run();
            }).doesNotThrowAnyException();
        }
    }
}
