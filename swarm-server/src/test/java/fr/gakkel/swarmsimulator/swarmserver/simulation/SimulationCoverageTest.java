package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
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
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PerDroneRandom;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The coverage of a mission run (#133), and the search that goes on after its threshold (#217). */
class SimulationCoverageTest {

    private static final double STEP = 1.0;
    private static final double LIMIT_TIME_SECONDS = 2 * 3600.0;

    /** 2 x 2 km, 100 m of working depth for the torpedo, 2 hours. */
    private static Mission missionWithThreshold(double coverageThresholdPercent) {
        return new Mission(new SearchArea(2000, 2000), 115, LossRiskLevel.NONE,
                Optional.of(new DropPoint(1000, 1000)), Optional.of(Duration.ofHours(2)),
                new CoverageGoals(coverageThresholdPercent, 99));
    }

    private static Simulation create(DroneSpecification drone, Mission mission,
                                     Scenario scenario) {
        FleetConfiguration fleet = FleetConfiguration.ofOneModel(drone, 3,
                        new SearchPatternSettings.Boids(BoidsConfig.builder().build()))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return Simulation.create(fleet, mission, scenario, EndConditions.missionEnd(
                LIMIT_TIME_SECONDS, mission.coverageGoals()), DemoOptions.none());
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
                    anyKnowledge -> Vector3D.ZERO, new Random(1L));

            liveDemo.step(STEP);

            assertThat(liveDemo.coveragePercent()).isEmpty();
        }
    }

    @Nested
    class SearchAfterTheThreshold {

        private static final double LOW_THRESHOLD_PERCENT = 2.0;

        @Test
        void runToEnd_noWreckAndThresholdReached_goesOnUntilTheDronesComeBack() {
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(LOW_THRESHOLD_PERCENT), Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.ALL_DRONES_BACK);
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.coveragePercent()).isGreaterThan(2 * LOW_THRESHOLD_PERCENT)
                    .isEqualTo(simulation.coveragePercent().orElseThrow());
        }

        @Test
        void runToEnd_thresholdReached_saysWhenTheMissionCouldHaveEnded() {
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(LOW_THRESHOLD_PERCENT), Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            ThresholdReached reached = result.thresholdReached().orElseThrow();
            assertThat(reached.atSeconds()).isPositive().isLessThan(result.end().atSeconds());
            // The drones still in the water had to come back up and be recovered.
            assertThat(reached.estimatedMissionEndSeconds().orElseThrow())
                    .isGreaterThan(reached.atSeconds())
                    .isLessThan(result.estimatedMissionEndSeconds().orElseThrow());
        }

        @Test
        void runToEnd_stopCoverageReached_bringsTheDronesBackAtOnce() {
            // 40 x 40 m: a few passes of 3 drones cover 99 % long before the 2 hours.
            Mission smallMission = new Mission(new SearchArea(40, 40), 115, LossRiskLevel.NONE,
                    Optional.of(new DropPoint(20, 20)), Optional.of(Duration.ofHours(2)));
            Simulation simulation = create(TestDrones.scoringHoveringDrone(), smallMission,
                    Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.coveragePercent()).isGreaterThanOrEqualTo(99.0);
            // The drones in the water still have to come back up and be recovered.
            assertThat(result.estimatedMissionEndSeconds().orElseThrow())
                    .isGreaterThan(result.end().atSeconds());
            assertThat(result.resourcesUsed()).isPresent();
        }

        @Test
        void runToEnd_wreckMissed_isAFailureEvenWithTheThresholdReached() {
            // In a corner, far from the drop point: the drones never see it.
            Scenario missedWreck = Scenario.withWreckAt(new Vector3D(5, -115, 5), 42L);
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(LOW_THRESHOLD_PERCENT), missedWreck);

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.wreckDetectedAtSeconds()).isEmpty();
            assertThat(result.thresholdReached()).isPresent();
            assertThat(result.isSuccess()).isFalse();
        }

        @Test
        void runToEnd_thresholdOutOfReach_isAFailure() {
            Simulation simulation = create(TestDrones.scoringDetectionDrone(),
                    missionWithThreshold(95), Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.ALL_DRONES_BACK);
            assertThat(result.thresholdReached()).isEmpty();
            assertThat(result.isSuccess()).isFalse();
        }

        @Test
        void create_coverageGoalsOtherThanTheOnesOfTheMission_throwsIllegalArgumentException() {
            FleetConfiguration fleet = FleetConfiguration.ofOneModel(
                    TestDrones.scoringDetectionDrone(), 3,
                    new SearchPatternSettings.Boids(BoidsConfig.builder().build()));

            assertThatThrownBy(() -> Simulation.create(fleet, missionWithThreshold(80),
                    Scenario.withoutWreck(42L),
                    EndConditions.missionEnd(LIMIT_TIME_SECONDS), DemoOptions.none()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("coverage goals");
        }
    }

    /**
     * One step of 1 s of one drone that goes East, 5 m above the seabed. In a search area of
     * 100 x 50 m its beam covers 3 cells out of 50, so 6 %. In one of 10 x 10 m it covers the
     * only cell, so 100 %.
     */
    @Nested
    class OneStep {

        private static final CoverageGoals SUCCESS_AT_FIVE_PERCENT = new CoverageGoals(5, 99);

        private static Simulation afterOneStep(World world, Vector3D dronePosition,
                                               double limitTimeSeconds, CoverageGoals goals,
                                               Optional<Vector3D> wreck) {
            Simulation simulation = new Simulation(world, anyKnowledge -> Vector3D.ZERO,
                    new Random(1L), LossRiskLevel.NONE, new PerDroneRandom(3L)::of, false,
                    EndConditions.missionEnd(limitTimeSeconds, goals));
            world.addAgent(new Agent(UUID.randomUUID(), TestDrones.DEMO_DETECTION_DRONE,
                    dronePosition, new Vector3D(5, 0, 0)));
            wreck.ifPresent(position ->
                    world.setTarget(new Target(position, simulation.clock())));
            simulation.step(STEP);
            return simulation;
        }

        private static Simulation withSixPercentCovered(double limitTimeSeconds) {
            return afterOneStep(new World(100, 100, 50), new Vector3D(20, -95, 25),
                    limitTimeSeconds, SUCCESS_AT_FIVE_PERCENT, Optional.empty());
        }

        private static Simulation withEverythingCovered(double limitTimeSeconds,
                                                        Optional<Vector3D> wreck) {
            return afterOneStep(new World(10, 100, 10), new Vector3D(3, -95, 5),
                    limitTimeSeconds, SUCCESS_AT_FIVE_PERCENT, wreck);
        }

        private static EndReason reasonOf(Simulation simulation) {
            return simulation.runEnd().orElseThrow().reason();
        }

        @Test
        void step_thresholdReached_goesOnAndKeepsTheTime() {
            Simulation simulation = withSixPercentCovered(3600);

            assertThat(simulation.isOver()).isFalse();
            assertThat(simulation.thresholdReached().orElseThrow().atSeconds()).isEqualTo(STEP);
        }

        @Test
        void step_thresholdReachedEarlier_keepsTheFirstTime() {
            Simulation simulation = withSixPercentCovered(3600);

            simulation.step(STEP);

            assertThat(simulation.thresholdReached().orElseThrow().atSeconds()).isEqualTo(STEP);
        }

        @Test
        void step_thresholdReachedAtTheLimitTime_counts() {
            Simulation simulation = withSixPercentCovered(STEP);

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.LIMIT_TIME_REACHED);
            assertThat(simulation.thresholdReached()).isPresent();
        }

        @Test
        void step_thresholdReachedInAStepThatGoesPastTheLimitTime_doesNotCount() {
            Simulation simulation = withSixPercentCovered(STEP / 2);

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.LIMIT_TIME_REACHED);
            assertThat(simulation.thresholdReached()).isEmpty();
        }

        @Test
        void step_stopCoverageOfTheOperatorReached_endsTheRun() {
            Simulation simulation = afterOneStep(new World(100, 100, 50),
                    new Vector3D(20, -95, 25), 3600, new CoverageGoals(5, 6), Optional.empty());

            assertThat(simulation.coveragePercent().orElseThrow()).isEqualTo(6.0);
            assertThat(reasonOf(simulation)).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
        }

        @Test
        void step_everythingCovered_endsTheRun() {
            Simulation simulation = withEverythingCovered(3600, Optional.empty());

            assertThat(simulation.coveragePercent()).hasValue(100.0);
            assertThat(reasonOf(simulation)).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
        }

        @Test
        void step_everythingCoveredAndWreckDetected_endsAsDetected() {
            Simulation simulation =
                    withEverythingCovered(3600, Optional.of(new Vector3D(6, -100, 8)));

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.TARGET_DETECTED);
        }

        @Test
        void step_everythingCoveredInAStepThatGoesPastTheLimitTime_endsAsLimitTimeReached() {
            Simulation simulation = withEverythingCovered(STEP / 2, Optional.empty());

            assertThat(reasonOf(simulation)).isEqualTo(EndReason.LIMIT_TIME_REACHED);
        }
    }
}
