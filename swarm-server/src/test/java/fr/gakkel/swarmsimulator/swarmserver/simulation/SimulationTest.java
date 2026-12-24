package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DronePose;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.PredatorConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SensorDetection;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Target;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.BoidsSearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PerDroneRandom;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SearchPattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class SimulationTest {

    private static final BoidsConfig CONFIG = BoidsConfig.builder().build();
    private static final int STEPS_PER_SECOND = 30;
    private static final double STEP_SECONDS = 1.0 / STEPS_PER_SECOND;
    private static final int TEN_SECONDS_OF_STEPS = 10 * STEPS_PER_SECOND;
    private static final int ONE_MINUTE_OF_STEPS = 60 * STEPS_PER_SECOND;
    private static final DroneSpecification DEMO_DRONE = TestDrones.DEMO_DETECTION_DRONE;
    private static final double SENSOR_RANGE_METERS =
            DEMO_DRONE.searchSensor().maxRangeMeters();
    private static final DemoOptions DEMO_WITH_PREDATOR =
            DemoOptions.withPredator(PredatorConfig.defaults());

    /** The mission of the live demo: 100 m East, 50 m North, seabed at 100 m. */
    private static Mission demoMission(LossRiskLevel lossRisk) {
        return new Mission(new SearchArea(100, 50), 100, lossRisk);
    }

    private static Simulation createSimulation(World world) {
        return new Simulation(world, new BoidsSearchPattern(CONFIG, new PerDroneRandom(2L)),
                new Random(1L));
    }


    /** How far to the side of a passing drone the wreck lies: inside the 10 m demo band. */
    private static final double SIDE_OFFSET_METERS = 5.0;

    /** A demo drone going East at its cruise speed: with no steering, it keeps going East. */
    private static Agent createDroneGoingEast(Vector3D position) {
        Vector3D eastAtCruiseSpeed = new Vector3D(DEMO_DRONE.cruiseSpeedMetersPerSecond(), 0, 0);
        return new Agent(UUID.randomUUID(), DEMO_DRONE, position, eastAtCruiseSpeed);
    }

    /**
     * A drone going East whose side-scan beam crosses {@code wreckPosition} in the next step:
     * just before it, {@link #SIDE_OFFSET_METERS} to its side (#179).
     */
    private static Agent createDroneAboutToPass(Vector3D wreckPosition) {
        return createDroneGoingEast(wreckPosition.add(new Vector3D(-0.01, 0, SIDE_OFFSET_METERS)));
    }

    /** A wreck that the beam of {@code drone}, going East, crosses in the next step. */
    private static Vector3D besideTheNextMoveOf(Agent drone) {
        return drone.position().add(new Vector3D(0.01, 0, -SIDE_OFFSET_METERS));
    }

    private static void runSteps(Simulation simulation, int stepCount) {
        for (int step = 0; step < stepCount; step++) simulation.step(STEP_SECONDS);
    }

    @Nested
    class Clock {

        @Test
        void newSimulation_startsAtZeroSeconds() {
            Simulation simulation = createSimulation(new World(100, 100, 50));

            assertEquals(0.0, simulation.clock().elapsedSeconds());
        }

        @Test
        void step_advancesTheSimulationClockByTheStepDuration() {
            Simulation simulation = createSimulation(WorldFactory.createWorld(TestDrones.demoDrones(10), new Random(0L)));

            simulation.step(0.1);
            simulation.step(0.2);

            assertEquals(0.3, simulation.clock().elapsedSeconds(), 1e-12);
        }

        @Test
        void step_zeroDuration_throwsIllegalArgumentException() {
            Simulation simulation = createSimulation(new World(100, 100, 50));

            assertThrows(IllegalArgumentException.class, () -> simulation.step(0.0));
        }

        @Test
        void oneMinuteOfSimulation_runsFasterThanRealTime() {
            Simulation simulation = createSimulation(WorldFactory.createWorld(TestDrones.demoDrones(20), new Random(0L)));
            long startNanos = System.nanoTime();

            runSteps(simulation, 60 * 30);

            double realSeconds = (System.nanoTime() - startNanos) / 1e9;
            assertEquals(60.0, simulation.clock().elapsedSeconds(), 1e-9);
            assertTrue(realSeconds < 10.0, "60 s of simulation took " + realSeconds + " s");
        }
    }

    @Nested
    class Reproducibility {

        private static final int THIRTY_SECONDS_OF_STEPS = 30 * 30;

        /**
         * Golden master: each drone (id, position, velocity) after 30 s with seed 42, recorded
         * before the search pattern interface (#81). If a line changes, Boids no longer moves the
         * drones exactly as before: find why before updating the file. Checked on Windows and on
         * the CI (Linux), both with JDK 21. Updated in #206: the engine moved from
         * {@code Math} to {@code StrictMath}, which changed only the last digits. Updated in
         * #245: Boids hears the drones up to the modem range of their model (1 km) instead of
         * 25 m, and keeps them apart by their swath (20 m for the demo drone). Updated in #246:
         * the separation grows as the neighbour gets closer, and the weights are separation 3,
         * alignment 1.5, cohesion 1.5.
         */
        private static final String SEED_42_GOLDEN_MASTER =
                "/golden-master/seed-42-drones-after-30-s.txt";

        private static Simulation createSeededSimulation(long seed) {
            FleetConfiguration fleet = FleetConfiguration.ofOneModel(DEMO_DRONE, 20,
                    new SearchPatternSettings.Boids(CONFIG));
            return Simulation.create(fleet, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(seed), EndConditions.never(), DEMO_WITH_PREDATOR);
        }

        /** What a run leaves: each drone id with its position, in id order. */
        private static List<String> finalDrones(Simulation simulation) {
            return simulation.world().agents().stream()
                    .sorted((first, second) -> first.id().compareTo(second.id()))
                    .map(agent -> agent.id() + " " + agent.position() + " " + agent.velocity())
                    .toList();
        }

        @Test
        void sameSeedTwice_givesStrictlyEqualDronesAfterThirtySeconds() {
            Simulation firstRun = createSeededSimulation(42L);
            Simulation secondRun = createSeededSimulation(42L);

            runSteps(firstRun, THIRTY_SECONDS_OF_STEPS);
            runSteps(secondRun, THIRTY_SECONDS_OF_STEPS);

            // No tolerance: the same seed must give the very same numbers, bit for bit.
            assertEquals(finalDrones(firstRun), finalDrones(secondRun));
        }

        @Test
        void create_mixedFleetSameSeedTwice_givesStrictlyEqualDronesAfterThirtySeconds() {
            // A swarm of two models (#176): still the same numbers for the same seed.
            FleetConfiguration mixedFleet = new FleetConfiguration(List.of(
                    new DroneGroup(TestDrones.detectionDrone("side-scan-a", 1.5, 50.0), 6),
                    new DroneGroup(TestDrones.detectionDrone("fast-b", 2.5, 30.0), 4)),
                    new SearchPatternSettings.Boids(CONFIG));
            Simulation firstRun =
                    Simulation.create(mixedFleet, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(42L), EndConditions.never(), DEMO_WITH_PREDATOR);
            Simulation secondRun =
                    Simulation.create(mixedFleet, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(42L), EndConditions.never(), DEMO_WITH_PREDATOR);

            runSteps(firstRun, THIRTY_SECONDS_OF_STEPS);
            runSteps(secondRun, THIRTY_SECONDS_OF_STEPS);

            assertEquals(finalDrones(firstRun), finalDrones(secondRun));
        }

        @Test
        void create_seed42_givesTheRecordedDrones() {
            Simulation simulation = createSeededSimulation(42L);

            runSteps(simulation, THIRTY_SECONDS_OF_STEPS);

            // A list, not a hash: a failure shows which drone moved differently.
            assertEquals(readLines(SEED_42_GOLDEN_MASTER), finalDrones(simulation));
        }

        private static List<String> readLines(String resource) {
            try (InputStream input = SimulationTest.class.getResourceAsStream(resource)) {
                if (input == null) throw new IllegalStateException("missing resource " + resource);
                return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }

        @Test
        void differentSeeds_giveDifferentDrones() {
            Simulation firstRun = createSeededSimulation(42L);
            Simulation secondRun = createSeededSimulation(43L);

            runSteps(firstRun, THIRTY_SECONDS_OF_STEPS);
            runSteps(secondRun, THIRTY_SECONDS_OF_STEPS);

            assertNotEquals(finalDrones(firstRun), finalDrones(secondRun));
        }

        @Test
        void orderInWhichDronesWereAdded_doesNotChangeTheResult() {
            List<Agent> drones =
                    WorldFactory.createWorld(TestDrones.demoDrones(20), new Random(7L)).agents();
            World worldInOrder = new World(100, 100, 50);
            World worldReversed = new World(100, 100, 50);
            for (Agent drone : drones) worldInOrder.addAgent(copyOf(drone));
            for (Agent drone : drones.reversed()) worldReversed.addAgent(copyOf(drone));
            Simulation inOrder = createSimulation(worldInOrder);
            Simulation reversed = createSimulation(worldReversed);

            runSteps(inOrder, 300);
            runSteps(reversed, 300);

            assertEquals(finalDrones(inOrder), finalDrones(reversed));
        }

        private static Agent copyOf(Agent drone) {
            return new Agent(drone.id(), drone.specification(), drone.position(), drone.velocity());
        }
    }

    @Nested
    class Movement {

        @Test
        void step_searchPatternPushesEast_droneMovesEast() {
            World world = new World(100, 100, 50);
            Agent drone = TestDrones.droneAt(new Vector3D(50, -50, 25));
            world.addAgent(drone);
            SearchPattern alwaysEast = anyKnowledge -> new Vector3D(1, 0, 0);
            Simulation simulation = new Simulation(world, alwaysEast, new Random(1L));

            simulation.step(1.0);

            assertEquals(new Vector3D(51, -50, 25), drone.position());
        }

        @Test
        void step_searchPatternForceAboveCruiseSpeed_speedIsLimitedToTheDroneCruiseSpeed() {
            World world = new World(100, 100, 50);
            Agent drone = TestDrones.droneAt(TestDrones.detectionDrone("slow-drone", 2.0, 10.0),
                    new Vector3D(50, -50, 25));
            world.addAgent(drone);
            SearchPattern strongEast = anyKnowledge -> new Vector3D(100, 0, 0);
            Simulation simulation = new Simulation(world, strongEast, new Random(1L));

            simulation.step(1.0);

            assertEquals(2.0, drone.velocity().magnitude(), 1e-9);
        }

        @Test
        void step_searchPatternReturnsNaN_throwsAndMovesNoDrone() {
            World world = new World(100, 100, 50);
            Agent drone = TestDrones.droneAt(new Vector3D(50, -50, 25));
            world.addAgent(drone);
            SearchPattern broken = anyKnowledge -> new Vector3D(Double.NaN, 0, 0);
            Simulation simulation = new Simulation(world, broken, new Random(1L));

            assertThrows(IllegalStateException.class, () -> simulation.step(1.0));
            assertEquals(new Vector3D(50, -50, 25), drone.position());
        }

        @Test
        void step_twoModels_eachDroneKeepsItsOwnCruiseSpeed() {
            // A mixed swarm (#176): the speed limit comes from each drone's specification.
            World world = new World(100, 100, 50);
            Agent slowDrone = TestDrones.droneAt(TestDrones.detectionDrone("slow-drone", 1.5, 10.0),
                    new Vector3D(30, -50, 25));
            Agent fastDrone = TestDrones.droneAt(TestDrones.detectionDrone("fast-drone", 2.5, 10.0),
                    new Vector3D(30, -20, 25));
            world.addAgent(slowDrone);
            world.addAgent(fastDrone);
            SearchPattern strongEast = anyKnowledge -> new Vector3D(100, 0, 0);
            Simulation simulation = new Simulation(world, strongEast, new Random(1L));

            simulation.step(1.0);

            assertEquals(1.5, slowDrone.velocity().magnitude(), 1e-9);
            assertEquals(2.5, fastDrone.velocity().magnitude(), 1e-9);
        }

        @Test
        void drones_stayInTheSearchAreaAfterManySteps() {
            World world = WorldFactory.createWorld(TestDrones.demoDrones(10), new Random(0L));
            Simulation simulation = createSimulation(world);

            runSteps(simulation, 300);

            for (Agent agent : world.agents()) {
                assertTrue(world.isInBounds(agent.position()), "drone out of bounds: " + agent.position());
            }
        }

        @Test
        void drones_neverExceedMaxSpeed() {
            World world = WorldFactory.createWorld(TestDrones.demoDrones(10), new Random(0L));
            Simulation simulation = createSimulation(world);

            runSteps(simulation, 300);

            for (Agent agent : world.agents()) {
                assertTrue(agent.velocity().magnitude()
                                <= DEMO_DRONE.cruiseSpeedMetersPerSecond() + 1e-9,
                        "speed exceeds the cruise speed: " + agent.velocity().magnitude());
            }
        }

        @Test
        void drones_neverInsideObstaclesAfterManySteps() {
            World world = WorldFactory.createWorld(TestDrones.demoDrones(20), new Random(42L));
            Simulation simulation = createSimulation(world);

            runSteps(simulation, 600);

            assertEquals(0, SimulationLoop.countAgentsInsideObstacles(world.agents(), world.obstacles()));
        }
    }

    @Nested
    class Respawn {

        private World world;
        private Simulation simulation;

        @BeforeEach
        void setUp() {
            world = new World(100, 100, 50);
            world.setPredator(TestDrones.predatorAt(new Vector3D(10, -50, 25)));
            world.addAgent(TestDrones.droneAt(new Vector3D(10.5, -50, 25))); // in eat radius
            simulation = createSimulation(world);
        }

        @Test
        void eatenDrone_isStillAbsentJustBeforeTheDelay() {
            simulation.step(STEP_SECONDS);
            assertEquals(0, world.agentCount(), "the drone is eaten in the first step");

            runSteps(simulation, 148); // 149 steps in all: just under 5 s after the meal

            assertEquals(0, world.agentCount());
        }

        @Test
        void eatenDrone_comesBackAfterFiveSecondsOfSimulation() {
            simulation.step(STEP_SECONDS);

            runSteps(simulation, 155); // a few steps past the 5 s delay

            assertEquals(1, world.agentCount());
        }
    }

    @Nested
    class LossRisk {

        private static final double ONE_HOUR_SECONDS = 3600;
        private static final int TEN_DAYS_OF_HOURS = 240;
        // So long that every drone is lost at EXTREME: e^(-rate x 1e9 s) is exactly 0 as a double.
        private static final double FOREVER_SECONDS = 1e9;

        private static Simulation createWithLossRisk(LossRiskLevel level, int droneCount,
                                                     long seed) {
            FleetConfiguration fleet = FleetConfiguration.ofOneModel(DEMO_DRONE, droneCount,
                    new SearchPatternSettings.Boids(CONFIG));
            return Simulation.create(fleet, demoMission(level), Scenario.withoutWreck(seed),
                    EndConditions.never(), DemoOptions.none());
        }

        private static void runHours(Simulation simulation, int hourCount) {
            for (int hour = 0; hour < hourCount; hour++) {
                simulation.step(ONE_HOUR_SECONDS);
            }
        }

        @Test
        void none_losesNoDroneEvenAfterTenDays() {
            Simulation simulation = createWithLossRisk(LossRiskLevel.NONE, 20, 42L);

            runHours(simulation, TEN_DAYS_OF_HOURS);

            assertEquals(20, simulation.world().agentCount());
            assertTrue(simulation.lostDroneIds().isEmpty());
        }

        @Test
        void extreme_losesSomeDronesInTenDaysAndListsThem() {
            Simulation simulation = createWithLossRisk(LossRiskLevel.EXTREME, 100, 42L);

            runHours(simulation, TEN_DAYS_OF_HOURS);

            int lostCount = simulation.lostDroneIds().size();
            // About 80 expected (survival 0.85^10 = 0.2); the seed makes it exact, not the range.
            assertTrue(lostCount > 50 && lostCount < 100, "lost " + lostCount);
            assertEquals(100 - lostCount, simulation.world().agentCount());
        }

        @Test
        void higherLevel_losesMoreDronesWithTheSameSeed() {
            Simulation lowRisk = createWithLossRisk(LossRiskLevel.LOW, 100, 42L);
            Simulation extremeRisk = createWithLossRisk(LossRiskLevel.EXTREME, 100, 42L);

            runHours(lowRisk, TEN_DAYS_OF_HOURS);
            runHours(extremeRisk, TEN_DAYS_OF_HOURS);

            assertTrue(extremeRisk.lostDroneIds().size() > lowRisk.lostDroneIds().size());
        }

        @Test
        void sameSeedTwice_losesTheSameDronesAtTheSameTime() {
            Simulation firstRun = createWithLossRisk(LossRiskLevel.HIGH, 50, 7L);
            Simulation secondRun = createWithLossRisk(LossRiskLevel.HIGH, 50, 7L);

            runHours(firstRun, TEN_DAYS_OF_HOURS);
            runHours(secondRun, TEN_DAYS_OF_HOURS);

            assertFalse(firstRun.lostDroneIds().isEmpty());
            assertEquals(firstRun.lostDroneIds(), secondRun.lostDroneIds());
        }

        @Test
        void oneDroneLess_losesTheOthersAtTheSameTime() {
            Simulation whole = createWithLossRisk(LossRiskLevel.HIGH, 50, 7L);
            Simulation oneLess = createWithLossRisk(LossRiskLevel.HIGH, 50, 7L);
            Agent missing = oneLess.world().agents().iterator().next();
            oneLess.world().removeAgent(missing);

            runHours(whole, TEN_DAYS_OF_HOURS);
            runHours(oneLess, TEN_DAYS_OF_HOURS);

            List<UUID> othersLost = whole.lostDroneIds().stream()
                    .filter(droneId -> !droneId.equals(missing.id()))
                    .toList();
            assertFalse(othersLost.isEmpty());
            assertEquals(othersLost, oneLess.lostDroneIds());
        }

        @Test
        void lostDrone_neverComesBackEvenWithTheDemoPredator() {
            FleetConfiguration fleet = FleetConfiguration.ofOneModel(DEMO_DRONE, 10,
                    new SearchPatternSettings.Boids(CONFIG));
            Simulation simulation = Simulation.create(fleet, demoMission(LossRiskLevel.EXTREME), Scenario.withoutWreck(42L), EndConditions.never(),
                    DEMO_WITH_PREDATOR);
            simulation.step(FOREVER_SECONDS);
            assertEquals(0, simulation.world().agentCount(), "every drone is lost");

            runSteps(simulation, TEN_SECONDS_OF_STEPS); // longer than the predator respawn delay

            assertEquals(0, simulation.world().agentCount());
            assertEquals(10, simulation.lostDroneIds().size());
        }

        @Test
        void droneLostInTheSameStep_doesNotFindTheTarget() {
            World world = new World(100, 100, 50);
            SearchPattern standStill = anyKnowledge -> Vector3D.ZERO;
            Simulation simulation = new Simulation(world, standStill, new Random(1L),
                    LossRiskLevel.EXTREME, new PerDroneRandom(3L)::of, true, EndConditions.never());
            Vector3D targetPosition = new Vector3D(50, -50, 25);
            Target target = new Target(targetPosition, simulation.clock());
            world.setTarget(target);
            world.addAgent(createDroneAboutToPass(targetPosition));

            simulation.step(FOREVER_SECONDS);

            assertEquals(0, world.agentCount(), "the drone is lost in this step");
            assertFalse(target.isFound(), "a lost drone cannot report the target");
        }
    }

    @Nested
    class DemoPredator {

        private static final FleetConfiguration FLEET = FleetConfiguration.ofOneModel(DEMO_DRONE,
                10, new SearchPatternSettings.Boids(CONFIG));

        @Test
        void createWithoutPredator_hasNoPredator() {
            Simulation simulation = Simulation.create(FLEET, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(42L), EndConditions.never(), DemoOptions.none());

            assertNull(simulation.world().predator());
        }

        @Test
        void createWithPredator_hasThePredatorWithItsSettings() {
            Simulation simulation = Simulation.create(FLEET, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(42L), EndConditions.never(), DEMO_WITH_PREDATOR);

            assertNotNull(simulation.world().predator());
        }

        @Test
        void withoutPredator_noDroneIsEatenInOneMinute() {
            Simulation simulation = Simulation.create(FLEET, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(42L), EndConditions.never(), DemoOptions.none());

            runSteps(simulation, ONE_MINUTE_OF_STEPS);

            assertEquals(10, simulation.world().agentCount());
        }
    }

    @Nested
    class TargetDetection {

        private static final Vector3D TARGET_POSITION = new Vector3D(50, -50, 25);
        private static final SearchPattern STAND_STILL = anyKnowledge -> Vector3D.ZERO;

        private World world;
        private Simulation simulation;

        @BeforeEach
        void setUp() {
            world = new World(100, 100, 50);
            // No steering: each drone keeps its heading, so the test knows where its beam goes.
            simulation = new Simulation(world, STAND_STILL, new Random(1L));
        }

        private Target placeTarget() {
            Target target = new Target(TARGET_POSITION, simulation.clock());
            world.setTarget(target);
            return target;
        }

        /** A drone going East that passes the target at {@code sideMeters} to its side. */
        private Agent droneAboutToPassAt(double sideMeters) {
            return createDroneGoingEast(TARGET_POSITION.add(new Vector3D(-0.01, 0, sideMeters)));
        }

        @Test
        void beamCrossesTheTargetInsideTheBand_marksTargetFound() {
            Target target = placeTarget();
            Agent passingDrone = droneAboutToPassAt(SIDE_OFFSET_METERS);
            world.addAgent(passingDrone);

            simulation.step(STEP_SECONDS);

            assertTrue(target.isFound());
            assertEquals(passingDrone.id().toString(), target.foundByAgentId());
        }

        @Test
        void beamCrossesTheTargetBeyondTheBand_doesNotMarkFound() {
            Target target = placeTarget();
            world.addAgent(droneAboutToPassAt(SENSOR_RANGE_METERS + 1));

            simulation.step(STEP_SECONDS);

            assertFalse(target.isFound());
        }

        @Test
        void beamCrossesTheTargetAtTheEdgeOfTheBand_marksTargetFound() {
            Target target = placeTarget();
            world.addAgent(droneAboutToPassAt(SENSOR_RANGE_METERS));

            simulation.step(STEP_SECONDS);

            assertTrue(target.isFound());
        }

        @Test
        void targetStillAheadOfTheBeam_isNotFoundYet() {
            Target target = placeTarget();
            world.addAgent(createDroneGoingEast(TARGET_POSITION.add(new Vector3D(-3, 0, 5))));

            simulation.step(STEP_SECONDS);

            assertFalse(target.isFound(), "the beam has not reached it");
        }

        @Test
        void droneStoppedNextToTheTarget_doesNotFindIt() {
            // Before #179 a sphere found it: a side-scan sonar only sees what its beam sweeps.
            Target target = placeTarget();
            world.addAgent(TestDrones.droneAt(TARGET_POSITION.add(new Vector3D(0, 0, 5))));

            simulation.step(STEP_SECONDS);

            assertFalse(target.isFound());
        }

        @Test
        void alreadyFoundTarget_notDetectedAgain() {
            Target target = placeTarget();
            target.markFound("first-drone");
            world.addAgent(droneAboutToPassAt(SIDE_OFFSET_METERS));

            simulation.step(STEP_SECONDS);

            assertEquals("first-drone", target.foundByAgentId());
        }

        @Test
        void discoveryTime_isTheSimulationTimeSinceTheTargetWasPlaced() {
            simulation.step(0.5);
            Target target = placeTarget();
            world.addAgent(droneAboutToPassAt(SIDE_OFFSET_METERS));

            simulation.step(0.25);

            assertEquals(0.25, target.foundAtElapsedS(), 1e-12);
        }

        @Test
        void droneEatenInTheSameStep_doesNotFindTheTarget() {
            Target target = placeTarget();
            Agent passingDrone = droneAboutToPassAt(SIDE_OFFSET_METERS);
            world.setPredator(TestDrones.predatorAt(passingDrone.position()));
            world.addAgent(passingDrone); // in the eat radius

            simulation.step(STEP_SECONDS);

            assertEquals(0, world.agentCount(), "the drone is eaten in this step");
            assertFalse(target.isFound(), "a lost drone cannot report the target");
        }

        @Test
        void noTarget_stepRunsWithoutError() {
            world.addAgent(droneAboutToPassAt(SIDE_OFFSET_METERS));

            assertDoesNotThrow(() -> simulation.step(STEP_SECONDS));
        }

        @Nested
        class DetectionChance {

            // The scoring side-scan drone: 0.9 from 15 to 35 m to its side (ADR-0011).
            private static final DroneSpecification SCORING_DRONE =
                    TestDrones.scoringDetectionDrone();

            /** For any drone, a detection generator that always draws {@code value}. */
            private static Function<UUID, Random> drawingAlways(double value) {
                Random random = new Random() {
                    @Override
                    public double nextDouble() {
                        return value;
                    }
                };
                return anyDroneId -> random;
            }

            private Target runOnePassWithDraw(double drawnValue) {
                Simulation withDraw = new Simulation(world, STAND_STILL, new Random(1L),
                        LossRiskLevel.NONE, new PerDroneRandom(0L)::of,
                        drawingAlways(drawnValue), true, EndConditions.never(),
                        new FreeFlightOperations(), EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
                Target target = new Target(TARGET_POSITION, withDraw.clock());
                world.setTarget(target);
                Vector3D east = new Vector3D(SCORING_DRONE.cruiseSpeedMetersPerSecond(), 0, 0);
                world.addAgent(new Agent(UUID.randomUUID(), SCORING_DRONE,
                        TARGET_POSITION.add(new Vector3D(-0.01, 0, 25)), east));

                withDraw.step(1.0);
                return target;
            }

            @Test
            void drawUnderTheChance_findsTheTarget() {
                assertTrue(runOnePassWithDraw(0.89).isFound());
            }

            @Test
            void drawOverTheChance_missesTheTarget() {
                assertFalse(runOnePassWithDraw(0.91).isFound(), "a missed wreck, as at sea");
            }

            @Test
            void sideScanPassingBackOverTheWreck_drawsAgain() {
                // Each pass of the beam is a look of its own: a drone that turns back right
                // after a missed pass gets a new chance on the way back.
                int[] drawCount = {0};
                Random countingMisses = new Random() {
                    @Override
                    public double nextDouble() {
                        drawCount[0]++;
                        return 0.95;
                    }
                };
                Simulation withCount = new Simulation(world, STAND_STILL, new Random(1L),
                        LossRiskLevel.NONE, new PerDroneRandom(0L)::of,
                        anyDroneId -> countingMisses, true, EndConditions.never(),
                        new FreeFlightOperations(), EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
                world.setTarget(new Target(TARGET_POSITION, withCount.clock()));
                double speed = SCORING_DRONE.cruiseSpeedMetersPerSecond();
                Agent drone = new Agent(UUID.randomUUID(), SCORING_DRONE,
                        TARGET_POSITION.add(new Vector3D(-0.01, 0, 25)),
                        new Vector3D(speed, 0, 0));
                world.addAgent(drone);
                withCount.step(1.0);
                drone.update(drone.position(), new Vector3D(-speed, 0, 0));

                withCount.step(1.0);

                assertEquals(2, drawCount[0]);
            }

            @Test
            void wreckStayingInTheFan_isDrawnOnceForTheWholeLook() {
                // A small 4-thruster drone creeping toward a wreck 30 m ahead: the wreck stays in
                // the flat part of its fan for 10 steps, which make one look and one draw.
                int[] drawCount = {0};
                Random countingMisses = new Random() {
                    @Override
                    public double nextDouble() {
                        drawCount[0]++;
                        return 0.95;
                    }
                };
                Simulation withCount = new Simulation(world, STAND_STILL, new Random(1L),
                        LossRiskLevel.NONE, new PerDroneRandom(0L)::of,
                        anyDroneId -> countingMisses, true, EndConditions.never(),
                        new FreeFlightOperations(), EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
                Target target = new Target(TARGET_POSITION, withCount.clock());
                world.setTarget(target);
                DroneSpecification hoveringDrone = TestDrones.scoringHoveringDrone();
                world.addAgent(new Agent(UUID.randomUUID(), hoveringDrone,
                        TARGET_POSITION.add(new Vector3D(-30, 0, 0)), new Vector3D(0.5, 0, 0)));

                for (int step = 0; step < 10; step++) {
                    withCount.step(1.0);
                }

                assertFalse(target.isFound());
                assertEquals(1, drawCount[0]);
            }

            @Test
            void step_stoppedHoveringDrone_detectsTheWreckAhead() {
                // A drone always points somewhere: a 4-thruster drone that stands still, facing
                // East, sees the wreck 30 m ahead in its fan.
                Simulation withHit = new Simulation(world, STAND_STILL, new Random(1L),
                        LossRiskLevel.NONE, new PerDroneRandom(0L)::of,
                        drawingAlways(0.0), true, EndConditions.never(),
                        new FreeFlightOperations(), EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
                Target target = new Target(TARGET_POSITION, withHit.clock());
                world.setTarget(target);
                world.addAgent(new Agent(UUID.randomUUID(), TestDrones.scoringHoveringDrone(),
                        TARGET_POSITION.add(new Vector3D(-30, 0, 0)), Vector3D.ZERO));

                withHit.step(1.0);

                assertTrue(target.isFound());
            }

            @Test
            void newTarget_startsNewLooks() {
                // Live demo: the operator places a new wreck where a drone already looks.
                int[] drawCount = {0};
                Random countingMisses = new Random() {
                    @Override
                    public double nextDouble() {
                        drawCount[0]++;
                        return 0.95;
                    }
                };
                Simulation withCount = new Simulation(world, STAND_STILL, new Random(1L),
                        LossRiskLevel.NONE, new PerDroneRandom(0L)::of,
                        anyDroneId -> countingMisses, true, EndConditions.never(),
                        new FreeFlightOperations(), EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
                world.setTarget(new Target(TARGET_POSITION, withCount.clock()));
                world.addAgent(new Agent(UUID.randomUUID(), TestDrones.scoringHoveringDrone(),
                        TARGET_POSITION.add(new Vector3D(-30, 0, 0)), new Vector3D(0.5, 0, 0)));
                withCount.step(1.0);

                world.setTarget(new Target(TARGET_POSITION.add(new Vector3D(1, 0, 0)),
                        withCount.clock()));
                withCount.step(1.0);

                assertEquals(2, drawCount[0]);
            }
        }
    }

    @Nested
    class Events {

        private static final Vector3D TARGET_POSITION = new Vector3D(50, -50, 25);
        private static final SearchPattern STAND_STILL = anyKnowledge -> Vector3D.ZERO;

        @Test
        void step_nothingHappens_returnsNoEvent() {
            World world = new World(100, 100, 50);
            world.addAgent(TestDrones.droneAt(new Vector3D(10, -10, 10)));
            Simulation simulation = new Simulation(world, STAND_STILL, new Random(1L));

            List<SimulationEvent> events = simulation.step(STEP_SECONDS);

            assertEquals(List.of(), events);
        }

        @Test
        void step_droneDetectsTheTarget_returnsTargetDetectedWithTheDroneAndTheTime() {
            World world = new World(100, 100, 50);
            Simulation simulation = new Simulation(world, STAND_STILL, new Random(1L));
            world.setTarget(new Target(TARGET_POSITION, simulation.clock()));
            Agent drone = createDroneAboutToPass(TARGET_POSITION);
            world.addAgent(drone);

            List<SimulationEvent> events = simulation.step(0.5);

            assertEquals(List.of(new SimulationEvent.TargetDetected(drone.id(), 0.5)), events);
        }

        @Test
        void step_predatorEatsADrone_returnsDroneLostThenDroneRespawnedAfterTheDelay() {
            World world = new World(100, 100, 50);
            world.setPredator(TestDrones.predatorAt(new Vector3D(10, -50, 25)));
            Agent drone = TestDrones.droneAt(new Vector3D(10.5, -50, 25)); // in the eat radius
            world.addAgent(drone);
            Simulation simulation = new Simulation(world, STAND_STILL, new Random(1L));

            // A short step: in a long one the predator would swim past the drone.
            List<SimulationEvent> mealEvents = simulation.step(STEP_SECONDS);
            List<SimulationEvent> respawnEvents = simulation.step(Simulation.RESPAWN_DELAY_SECONDS);

            assertEquals(List.of(new SimulationEvent.DroneLost(drone.id(),
                    SimulationEvent.LossCause.DEMO_PREDATOR, STEP_SECONDS)), mealEvents);
            assertEquals(List.of(new SimulationEvent.DroneRespawned(drone.id(),
                    STEP_SECONDS + Simulation.RESPAWN_DELAY_SECONDS)), respawnEvents);
        }

        @Test
        void step_lossRisk_returnsOneDroneLostEventPerLostDroneInTheListOrder() {
            FleetConfiguration fleet = FleetConfiguration.ofOneModel(DEMO_DRONE, 5,
                    new SearchPatternSettings.Boids(CONFIG));
            Simulation simulation = Simulation.create(fleet, demoMission(LossRiskLevel.EXTREME),
                    Scenario.withoutWreck(42L), EndConditions.never(), DemoOptions.none());

            List<SimulationEvent> events = simulation.step(1e9); // every drone is lost

            List<SimulationEvent> expected = simulation.lostDroneIds().stream()
                    .map(droneId -> (SimulationEvent) new SimulationEvent.DroneLost(droneId,
                            SimulationEvent.LossCause.LOSS_RISK, 1e9))
                    .toList();
            assertEquals(5, expected.size());
            assertEquals(expected, events);
        }
    }

    @Nested
    class EndOfRun {

        private static final Vector3D TARGET_POSITION = new Vector3D(50, -50, 25);
        private static final SearchPattern STAND_STILL = anyKnowledge -> Vector3D.ZERO;

        private World world;

        @BeforeEach
        void setUp() {
            world = new World(100, 100, 50);
        }

        private Simulation createSimulation(EndConditions endConditions, LossRiskLevel lossRisk) {
            return new Simulation(world, STAND_STILL, new Random(1L), lossRisk,
                    new PerDroneRandom(3L)::of, true, endConditions);
        }

        private void placeTargetBesideTheNextMoveOf(Simulation simulation, Agent drone) {
            world.setTarget(new Target(besideTheNextMoveOf(drone), simulation.clock()));
        }

        private static void runSteps(Simulation simulation, int stepCount, double stepSeconds) {
            for (int step = 0; step < stepCount; step++) simulation.step(stepSeconds);
        }

        @Test
        void never_targetDetected_runGoesOn() {
            Simulation simulation = createSimulation(EndConditions.never(), LossRiskLevel.NONE);
            Agent drone = createDroneGoingEast(TARGET_POSITION);
            world.addAgent(drone);
            placeTargetBesideTheNextMoveOf(simulation, drone);

            simulation.step(1.0);

            assertFalse(simulation.isOver());
            assertDoesNotThrow(() -> simulation.step(1.0));
        }

        @Test
        void missionEnd_targetDetected_endsTheRunInTheSameStep() {
            Simulation simulation = createSimulation(EndConditions.missionEnd(3600),
                    LossRiskLevel.NONE);
            Agent drone = createDroneGoingEast(TARGET_POSITION);
            world.addAgent(drone);
            placeTargetBesideTheNextMoveOf(simulation, drone);

            List<SimulationEvent> events = simulation.step(1.0);

            SimulationEvent.RunEnded runEnded = new SimulationEvent.RunEnded(
                    SimulationEvent.EndReason.TARGET_DETECTED, 1.0);
            assertEquals(List.of(new SimulationEvent.TargetDetected(drone.id(), 1.0), runEnded),
                    events);
            assertTrue(simulation.isOver());
            assertEquals(Optional.of(runEnded), simulation.runEnd());
        }

        @Test
        void missionEnd_limitTimeReached_endsTheRunAtTheLimitNotBefore() {
            Simulation simulation = createSimulation(EndConditions.missionEnd(10),
                    LossRiskLevel.NONE);
            world.addAgent(TestDrones.droneAt(TARGET_POSITION)); // no wreck in this scenario

            runSteps(simulation, 9, 1.0);
            assertFalse(simulation.isOver(), "9 s is still under the limit time");
            List<SimulationEvent> events = simulation.step(1.0);

            assertEquals(List.of(new SimulationEvent.RunEnded(
                    SimulationEvent.EndReason.LIMIT_TIME_REACHED, 10.0)), events);
        }

        @Test
        void missionEnd_smallSteps_endsOnTheStepThatReachesTheLimitTime() {
            // 30 steps of 1/30 s do not add up to exactly 1 s as doubles.
            Simulation simulation = createSimulation(EndConditions.missionEnd(1.0),
                    LossRiskLevel.NONE);
            world.addAgent(TestDrones.droneAt(TARGET_POSITION));

            runSteps(simulation, STEPS_PER_SECOND - 1, STEP_SECONDS);
            assertFalse(simulation.isOver());
            simulation.step(STEP_SECONDS);

            assertTrue(simulation.isOver());
        }

        @Test
        void missionEnd_noDroneLeft_endsTheRun() {
            Simulation simulation = createSimulation(EndConditions.missionEnd(1e12),
                    LossRiskLevel.EXTREME);
            world.addAgent(TestDrones.droneAt(TARGET_POSITION));

            simulation.step(1e9); // every drone is lost

            assertEquals(Optional.of(new SimulationEvent.RunEnded(
                    SimulationEvent.EndReason.NO_DRONE_LEFT, 1e9)), simulation.runEnd());
        }

        @Test
        void missionEnd_targetDetectedAtTheLimitTime_endsAsDetected() {
            // The same step reaches both: finding the wreck wins.
            Simulation simulation = createSimulation(EndConditions.missionEnd(1.0),
                    LossRiskLevel.NONE);
            Agent drone = createDroneGoingEast(TARGET_POSITION);
            world.addAgent(drone);
            placeTargetBesideTheNextMoveOf(simulation, drone);

            simulation.step(1.0);

            assertEquals(SimulationEvent.EndReason.TARGET_DETECTED,
                    simulation.runEnd().orElseThrow().reason());
        }

        @Test
        void missionEnd_targetDetectedInAStepThatGoesPastTheLimitTime_endsAsLimitTimeReached() {
            // Going over the limit time is a failure, even if the wreck is seen in that step.
            Simulation simulation = createSimulation(EndConditions.missionEnd(10),
                    LossRiskLevel.NONE);
            Agent drone = createDroneGoingEast(new Vector3D(20, -50, 25));
            world.addAgent(drone);
            runSteps(simulation, 3, 3.0); // 9 s, under the limit time
            placeTargetBesideTheNextMoveOf(simulation, drone);

            simulation.step(3.0); // 12 s

            assertEquals(Optional.of(new SimulationEvent.RunEnded(
                    SimulationEvent.EndReason.LIMIT_TIME_REACHED, 12.0)), simulation.runEnd());
        }

        @Test
        void missionEnd_fourHoursOfSmallSteps_endsOnTheExactStep() {
            // 432,000 additions of 1/30 s: the rounding error grows far above 1e-9 s.
            double fourHoursSeconds = 4 * 3600;
            int fourHoursOfSteps = 4 * 3600 * STEPS_PER_SECOND;
            Simulation simulation = createSimulation(EndConditions.missionEnd(fourHoursSeconds),
                    LossRiskLevel.NONE);
            world.addAgent(TestDrones.droneAt(TARGET_POSITION));

            runSteps(simulation, fourHoursOfSteps - 1, STEP_SECONDS);
            assertFalse(simulation.isOver(), "one step is still missing");
            simulation.step(STEP_SECONDS);

            assertTrue(simulation.isOver());
        }

        @Test
        void step_afterTheEnd_throwsIllegalStateExceptionAndChangesNothing() {
            Simulation simulation = createSimulation(EndConditions.missionEnd(1.0),
                    LossRiskLevel.NONE);
            world.addAgent(TestDrones.droneAt(TARGET_POSITION));
            simulation.step(1.0);

            assertThrows(IllegalStateException.class, () -> simulation.step(1.0));
            assertEquals(1.0, simulation.clock().elapsedSeconds());
        }
    }

    @Nested
    class WreckOfTheScenario {

        private static final FleetConfiguration FLEET = FleetConfiguration.ofOneModel(DEMO_DRONE,
                10, new SearchPatternSettings.Boids(CONFIG));

        private static Simulation create(Scenario scenario) {
            return Simulation.create(FLEET, demoMission(LossRiskLevel.NONE), scenario,
                    EndConditions.never(), DemoOptions.none());
        }

        @Test
        void withWreck_theTargetIsInTheWorldFromTheStart() {
            Vector3D wreckPosition = new Vector3D(30, -40, 10);

            Simulation simulation = create(Scenario.withWreckAt(wreckPosition, 42L));

            assertNotNull(simulation.world().target());
            assertEquals(wreckPosition, simulation.world().target().position());
            assertFalse(simulation.world().target().isFound());
        }

        @Test
        void withoutWreck_thereIsNoTarget() {
            Simulation simulation = create(Scenario.withoutWreck(42L));

            assertNull(simulation.world().target());
        }

        @Test
        void missionEndWithDemoOptions_throwsIllegalArgumentException() {
            // A mission run has no demo side effect: no predator, no respawn (ADR-0012).
            DemoOptions demo = DemoOptions.withPredator(PredatorConfig.defaults());

            assertThrows(IllegalArgumentException.class, () -> Simulation.create(FLEET, demoMission(LossRiskLevel.NONE), Scenario.withoutWreck(42L),
                    EndConditions.missionEnd(3600), demo));
        }

        @Test
        void wreckOutsideTheSearchArea_throwsIllegalArgumentException() {
            Scenario scenario = Scenario.withWreckAt(new Vector3D(150, -40, 10), 42L);

            assertThrows(IllegalArgumentException.class, () -> create(scenario));
        }

        @Test
        void sameSeedWithOrWithoutWreck_givesTheSameDrones() {
            // Placing the wreck draws no random number, so the swarm is the same.
            Simulation withWreck = create(Scenario.withWreckAt(new Vector3D(30, -40, 10), 42L));
            Simulation withoutWreck = create(Scenario.withoutWreck(42L));

            assertEquals(withoutWreck.world().agents().stream().map(Agent::position).toList(),
                    withWreck.world().agents().stream().map(Agent::position).toList());
        }
    }

    @Nested
    class DemoRespawn {

        @Test
        void respawnOff_eatenDroneNeverComesBackAndIsListedAsLost() {
            World world = new World(100, 100, 50);
            world.setPredator(TestDrones.predatorAt(new Vector3D(10, -50, 25)));
            Agent drone = TestDrones.droneAt(new Vector3D(10.5, -50, 25)); // in the eat radius
            world.addAgent(drone);
            Simulation simulation = new Simulation(world, anyKnowledge -> Vector3D.ZERO,
                    new Random(1L), LossRiskLevel.NONE, new PerDroneRandom(3L)::of, false,
                    EndConditions.never());

            simulation.step(STEP_SECONDS);
            simulation.step(10 * Simulation.RESPAWN_DELAY_SECONDS);

            assertEquals(0, world.agentCount());
            assertEquals(List.of(drone.id()), simulation.lostDroneIds());
        }

        @Test
        void none_hasNoPredatorAndNoRespawn() {
            assertTrue(DemoOptions.none().predator().isEmpty());
            assertFalse(DemoOptions.none().respawnEatenDrones());
        }

        @Test
        void withPredator_hasThePredatorAndRespawn() {
            DemoOptions demo = DemoOptions.withPredator(PredatorConfig.defaults());

            assertEquals(Optional.of(PredatorConfig.defaults()), demo.predator());
            assertTrue(demo.respawnEatenDrones());
        }
    }

    @Test
    void clampSpeed_noChangeWhenBelowMax() {
        Vector3D velocity = new Vector3D(1, 0, 0);
        assertEquals(velocity, Simulation.clampSpeed(velocity, 5.0));
    }

    @Test
    void clampSpeed_scalesDownWhenAboveMax() {
        Vector3D clamped = Simulation.clampSpeed(new Vector3D(10, 0, 0), 5.0);
        assertEquals(5.0, clamped.magnitude(), 1e-9);
    }

    @Nested
    class ResolveObstacleCollision {

        @Test
        void outsideObstacle_nothingChanges() {
            var position = new Vector3D(20, 0, 0);
            var velocity = new Vector3D(-5, 0, 0);
            var obstacle = new Obstacle(new Vector3D(0, 0, 0), 5.0);

            var result = Simulation.resolveObstacleCollision(position, velocity, obstacle);

            assertEquals(position, result.position());
            assertEquals(velocity, result.velocity());
        }

        @Test
        void droneInsideObstacle_ejectedToSurface() {
            var position = new Vector3D(2, 0, 0);
            var obstacle = new Obstacle(new Vector3D(0, 0, 0), 5.0);

            var result = Simulation.resolveObstacleCollision(position, Vector3D.ZERO, obstacle);

            assertEquals(5.0, result.position().distanceTo(obstacle.position()), 1e-9);
        }

        @Test
        void droneMovingInward_inwardComponentZeroed() {
            var position = new Vector3D(2, 0, 0);
            var velocity = new Vector3D(-3, 2, 0);
            var obstacle = new Obstacle(new Vector3D(0, 0, 0), 5.0);

            var result = Simulation.resolveObstacleCollision(position, velocity, obstacle);

            // outward direction is +X; tangential (+Y) must be preserved, inward (-X) zeroed
            assertEquals(0.0, result.velocity().x(), 1e-9);
            assertEquals(2.0, result.velocity().y(), 1e-9);
        }

        @Test
        void droneMovingOutward_velocityPreserved() {
            var position = new Vector3D(2, 0, 0);
            var velocity = new Vector3D(3, 0, 0);
            var obstacle = new Obstacle(new Vector3D(0, 0, 0), 5.0);

            var result = Simulation.resolveObstacleCollision(position, velocity, obstacle);

            assertEquals(velocity, result.velocity());
        }

        @Test
        void droneAtObstacleCenter_fallbackEjectionUpward() {
            var position = new Vector3D(0, 0, 0);
            var obstacle = new Obstacle(new Vector3D(0, 0, 0), 5.0);

            var result = Simulation.resolveObstacleCollision(position, Vector3D.ZERO, obstacle);

            assertEquals(5.0, result.position().distanceTo(obstacle.position()), 1e-9);
        }
    }

    @Nested
    class ConstrainVelocityToWalls {

        private static final World SEARCH_AREA = new World(100, 100, 50);

        @Test
        void insideBounds_velocityUnchanged() {
            // Y=-50: valid underwater position (surface=0, floor=-100)
            var velocity = new Vector3D(1, -1, 1);
            assertEquals(velocity,
                    Simulation.constrainVelocityToWalls(new Vector3D(50, -50, 25), velocity, SEARCH_AREA));
        }

        @Test
        void belowFloor_downwardVelocityZeroed() {
            // Y=-101: 1m below sea floor (floor at -100)
            var result = Simulation.constrainVelocityToWalls(
                    new Vector3D(50, -101, 25), new Vector3D(2, -3, 1), SEARCH_AREA);
            assertEquals(0.0, result.y(), 1e-9);
            assertEquals(2.0, result.x(), 1e-9);
            assertEquals(1.0, result.z(), 1e-9);
        }

        @Test
        void belowFloor_upwardVelocityPreserved() {
            // Y=-101: below floor but moving up → allowed
            var velocity = new Vector3D(0, 3, 0);
            assertEquals(velocity,
                    Simulation.constrainVelocityToWalls(new Vector3D(50, -101, 25), velocity, SEARCH_AREA));
        }

        @Test
        void aboveSurface_upwardVelocityZeroed() {
            // Y=1: 1m above water surface (surface at Y=0)
            var result = Simulation.constrainVelocityToWalls(
                    new Vector3D(50, 1, 25), new Vector3D(1, 5, 0), SEARCH_AREA);
            assertEquals(0.0, result.y(), 1e-9);
        }

        @Test
        void beyondXWall_outwardVelocityZeroed() {
            var result = Simulation.constrainVelocityToWalls(
                    new Vector3D(101, 50, 25), new Vector3D(4, 1, 0), SEARCH_AREA);
            assertEquals(0.0, result.x(), 1e-9);
        }
    }

    @Nested
    class RunToEnd {

        private static final FleetConfiguration FLEET = FleetConfiguration.ofOneModel(DEMO_DRONE,
                10, new SearchPatternSettings.Boids(CONFIG));

        private static Simulation createMissionRun(Scenario scenario, double limitTimeSeconds) {
            return Simulation.create(FLEET, demoMission(LossRiskLevel.NONE), scenario,
                    EndConditions.missionEnd(limitTimeSeconds), DemoOptions.none());
        }

        @Test
        void noWreck_endsAtTheLimitTimeWithEveryEventOfTheRun() {
            Simulation simulation = createMissionRun(Scenario.withoutWreck(42L), 60);

            SimulationResult result = simulation.runToEnd(1.0);

            assertEquals(SimulationEvent.EndReason.LIMIT_TIME_REACHED, result.end().reason());
            assertEquals(60.0, result.end().atSeconds(), 1e-9);
            assertEquals(result.end(), result.events().getLast());
            assertTrue(result.wreckDetectedAtSeconds().isEmpty());
            assertTrue(simulation.isOver());
        }

        /**
         * A wreck that the beam of a drone crosses in the first step of 1 s: just behind where
         * the drone ends this step. The same seed gives the same moves with or without a wreck.
         */
        private static Vector3D onTheFirstMoveOfADrone() {
            Simulation withoutWreck = createMissionRun(Scenario.withoutWreck(42L), 60);
            List<Agent> drones = withoutWreck.world().agents();
            List<Vector3D> starts = drones.stream().map(Agent::position).toList();
            withoutWreck.step(1.0);
            for (int index = 0; index < drones.size(); index++) {
                Agent drone = drones.get(index);
                DronePose end = poseFlyingAlong(drone);
                Vector3D justBehind = drone.position()
                        .subtract(end.headingDirection().scale(0.001));
                double chance = SensorDetection.chance(
                        DEMO_DRONE.searchSensor(), starts.get(index), end, justBehind);
                if (chance == 1.0) {
                    return justBehind;
                }
            }
            throw new AssertionError("no drone of the seed 42 crosses a wreck in its first step");
        }

        @Test
        void wreckOnTheTrackOfADrone_endsWhenTheWreckIsDetected() {
            Vector3D onTheTrack = onTheFirstMoveOfADrone();
            Simulation withWreck = createMissionRun(Scenario.withWreckAt(onTheTrack, 42L), 60);

            SimulationResult result = withWreck.runToEnd(1.0);

            assertEquals(SimulationEvent.EndReason.TARGET_DETECTED, result.end().reason());
            assertEquals(1.0, result.wreckDetectedAtSeconds().orElseThrow(), 1e-9);
        }

        @Test
        void wreckSeenInTheStepThatPassesTheLimitTime_isNotADetection() {
            // ADR-0013: going over the limit time is a failure, even if the wreck is seen in
            // that step. The result must not give a detection time for a failed run.
            Vector3D onTheTrack = onTheFirstMoveOfADrone();
            Simulation withWreck = createMissionRun(Scenario.withWreckAt(onTheTrack, 42L), 0.5);

            SimulationResult result = withWreck.runToEnd(1.0);

            assertEquals(SimulationEvent.EndReason.LIMIT_TIME_REACHED, result.end().reason());
            assertTrue(result.wreckDetectedAtSeconds().isEmpty());
        }

        @Test
        void sameSeedTwice_givesTheSameResult() {
            SimulationResult first = createMissionRun(Scenario.withoutWreck(7L), 30).runToEnd(1.0);
            SimulationResult second = createMissionRun(Scenario.withoutWreck(7L), 30).runToEnd(1.0);

            assertEquals(first, second);
        }

        @Test
        void liveDemoRun_throwsIllegalStateExceptionInsteadOfRunningForEver() {
            Simulation liveDemo = Simulation.create(FLEET, demoMission(LossRiskLevel.NONE),
                    Scenario.withoutWreck(42L), EndConditions.never(), DemoOptions.none());

            assertThrows(IllegalStateException.class, () -> liveDemo.runToEnd(1.0));
        }

        @Test
        void runAlreadyOver_throwsIllegalStateException() {
            Simulation simulation = createMissionRun(Scenario.withoutWreck(42L), 5);
            simulation.runToEnd(1.0);

            assertThrows(IllegalStateException.class, () -> simulation.runToEnd(1.0));
        }

        @Test
        void bigSearchArea_dronesStayInside() {
            // Nothing in the engine assumes the size of the demo: 3 km East, 5 km North.
            Mission mission = new Mission(new SearchArea(3000, 5000), 1000, LossRiskLevel.NONE);
            Simulation simulation = Simulation.create(FLEET, mission, Scenario.withoutWreck(3L),
                    EndConditions.missionEnd(600), DemoOptions.none());

            simulation.runToEnd(SimulationProfile.SCORING.stepSeconds());

            assertEquals(new SearchArea(3000, 5000), simulation.world().searchArea());
            assertTrue(simulation.world().agents().stream()
                    .allMatch(agent -> simulation.world().isInBounds(agent.position())));
        }
    }

    // A searching drone flies along its heading: its velocity gives it.
    private static DronePose poseFlyingAlong(Agent drone) {
        Vector3D velocity = drone.velocity();
        return new DronePose(drone.position(), Math.atan2(velocity.z(), velocity.x()));
    }
}
