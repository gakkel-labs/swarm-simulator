package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.Target;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The coverage of a mission run, and the run that ends on its coverage threshold (#133). */
class SimulationCoverageTest {

    private static final double STEP = 1.0;
    private static final double LIMIT_TIME_SECONDS = 2 * 3600.0;

    /** 2 x 2 km, 100 m of working depth for the torpedo, 2 hours. */
    private static Mission missionWithThreshold(double coverageThresholdPercent) {
        return new Mission(new SearchArea(2000, 2000), 115, LossRiskLevel.NONE,
                Optional.of(new DropPoint(1000, 1000)), Optional.of(Duration.ofHours(2)),
                coverageThresholdPercent);
    }

    private static Simulation create(DroneSpecification drone, Mission mission,
                                     Scenario scenario) {
        FleetConfiguration fleet = FleetConfiguration.ofOneModel(drone, 3,
                        new SearchPatternSettings.Boids(BoidsConfig.builder().build()))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return Simulation.create(fleet, mission, scenario, EndConditions.missionEnd(
                LIMIT_TIME_SECONDS, mission.coverageThresholdPercent()), DemoOptions.none());
    }

    @Nested
    class CoverageDuringTheRun {

        @Test
        void coveragePercent_droneStillDiving_isZero() {
            // The small 4-thruster drone is in the water at 60 s and dives for 210 s. At 250 s
            // the seabed is within the range of its sonar, but the sonar is still off.
            Simulation simulation = create(TestDrones.scoringHoveringDrone(),
                    missionWithThreshold(95), Scenario.withoutWreck(42L));

            while (simulation.clock().elapsedSeconds() < 250) {
                simulation.step(STEP);
            }

            assertThat(simulation.coveragePercent()).hasValue(0.0);
        }

        @Test
        void coveragePercent_droneSearching_grows() {
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(95), Scenario.withoutWreck(42L));

            while (simulation.clock().elapsedSeconds() < 400) {
                simulation.step(STEP);
            }

            assertThat(simulation.coveragePercent().orElseThrow()).isPositive();
        }

        @Test
        void coveragePercent_liveDemo_isEmpty() {
            // The live demo never ends: it does not pay for a coverage nobody reads.
            Simulation liveDemo = new Simulation(new World(100, 100, 50),
                    (anyDrone, anyWorld) -> Vector3D.ZERO, new Random(1L));

            liveDemo.step(STEP);

            assertThat(liveDemo.coveragePercent()).isEmpty();
        }
    }

    @Nested
    class EndOnTheThreshold {

        private static final double LOW_THRESHOLD_PERCENT = 2.0;

        @Test
        void runToEnd_noWreckAndThresholdReached_endsOnTheCoverage() {
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(LOW_THRESHOLD_PERCENT), Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.COVERAGE_REACHED);
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.coveragePercent()).isGreaterThanOrEqualTo(LOW_THRESHOLD_PERCENT)
                    .isEqualTo(simulation.coveragePercent().orElseThrow());
            // The drones in the water still have to come back up and be recovered.
            assertThat(result.estimatedMissionEndSeconds().orElseThrow())
                    .isGreaterThan(result.end().atSeconds());
        }

        @Test
        void runToEnd_wreckMissed_endsOnTheCoverageToo() {
            // Right under the drop point: the drones never see it. The operator does not know
            // it was missed, so the mission stops as if there were no wreck.
            Scenario missedWreck = Scenario.withWreckAt(new Vector3D(1000, -115, 1000), 42L);
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(LOW_THRESHOLD_PERCENT), missedWreck);

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.COVERAGE_REACHED);
            assertThat(result.wreckDetectedAtSeconds()).isEmpty();
            assertThat(result.isSuccess()).isFalse();
        }

        @Test
        void runToEnd_thresholdOutOfReach_endsAsBefore() {
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(95), Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.ALL_DRONES_BACK);
        }

        @Test
        void create_thresholdOtherThanTheOneOfTheMission_throwsIllegalArgumentException() {
            FleetConfiguration fleet = FleetConfiguration.ofOneModel(
                    TestDrones.scoringDetectionDrone(), 3,
                    new SearchPatternSettings.Boids(BoidsConfig.builder().build()));

            assertThatThrownBy(() -> Simulation.create(fleet, missionWithThreshold(80),
                    Scenario.withoutWreck(42L),
                    EndConditions.missionEnd(LIMIT_TIME_SECONDS, 95), DemoOptions.none()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("coverage threshold");
        }
    }

    /**
     * One step of 1 s of one drone that goes East, 5 m above the seabed of a 100 x 50 m search
     * area: its beam covers 3 cells out of 50, so 6 %.
     */
    @Nested
    class SeveralReasonsInTheSameStep {

        private static final double THRESHOLD_PERCENT = 5.0;

        private final World world = new World(100, 100, 50);

        private Simulation afterOneStep(double limitTimeSeconds, Optional<Vector3D> wreck) {
            Simulation simulation = new Simulation(world, (anyDrone, anyWorld) -> Vector3D.ZERO,
                    new Random(1L), LossRiskLevel.NONE, new Random(3L), false,
                    EndConditions.missionEnd(limitTimeSeconds, THRESHOLD_PERCENT));
            world.addAgent(new Agent(UUID.randomUUID(), TestDrones.DEMO_DETECTION_DRONE,
                    new Vector3D(20, -95, 25), new Vector3D(5, 0, 0)));
            wreck.ifPresent(position ->
                    world.setTarget(new Target(position, simulation.clock())));
            simulation.step(STEP);
            return simulation;
        }

        private static EndReason reasonOf(Simulation simulation) {
            return simulation.runEnd().orElseThrow().reason();
        }

        @Test
        void step_wreckDetectedAndThresholdReached_endsAsDetected() {
            Simulation simulation = afterOneStep(3600, Optional.of(new Vector3D(23, -100, 30)));

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.TARGET_DETECTED);
        }

        @Test
        void step_thresholdReachedAtTheLimitTime_endsOnTheCoverage() {
            Simulation simulation = afterOneStep(STEP, Optional.empty());

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.COVERAGE_REACHED);
        }

        @Test
        void step_thresholdReachedInAStepThatGoesPastTheLimitTime_endsAsLimitTimeReached() {
            Simulation simulation = afterOneStep(STEP / 2, Optional.empty());

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.LIMIT_TIME_REACHED);
        }
    }
}
