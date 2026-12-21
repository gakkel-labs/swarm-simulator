package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DronePose;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SensorDetection;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.AscentStarted;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLaunched;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneSurfaced;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.TargetDetected;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The life of the drones of a scoring (#178, ADR-0014): launched one by one from the drone
 * carrier, they dive straight down, search at their working depth with a limited turn rate, come
 * back up in time, and the drone carrier recovers them.
 *
 * <p>A shallow seabed keeps the runs short: 115 m, so a working depth of 100 m (15 m of working
 * altitude), 100 s of dive at 1.0 m/s and about 67 s of ascent at 1.5 m/s.
 */
class DropDiveAndAscentTest {

    private static final double STEP = 1.0;
    private static final double WORKING_DEPTH = 100.0;
    private static final double DIVE_SECONDS = 100.0;
    private static final double ASCENT_SECONDS = WORKING_DEPTH / 1.5;
    private static final double LAUNCH_SECONDS = 120.0;
    private static final double RECOVERY_SECONDS = 1200.0;
    private static final double LIMIT_TIME_SECONDS = 2 * 3600.0;
    private static final DropPoint DROP_POINT = new DropPoint(1000, 1000);
    private static final Mission MISSION = new Mission(new SearchArea(2000, 2000), 115,
            LossRiskLevel.NONE, Optional.of(DROP_POINT), Optional.of(Duration.ofHours(2)));
    private static final FleetConfiguration FLEET = FleetConfiguration.ofOneModel(
                    TestDrones.scoringDetectionDrone(), 3,
                    new SearchPatternSettings.Boids(
                            BoidsConfig.builder().cohesionWeight(1.5).build()))
            .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));

    private static Simulation create(Scenario scenario) {
        return Simulation.create(FLEET, MISSION, scenario,
                EndConditions.missionEnd(LIMIT_TIME_SECONDS), DemoOptions.none());
    }

    private static List<SimulationEvent> stepUntil(Simulation simulation, double seconds) {
        List<SimulationEvent> events = new ArrayList<>();
        while (simulation.clock().elapsedSeconds() < seconds - 1e-9 && !simulation.isOver()) {
            events.addAll(simulation.step(STEP));
        }
        return events;
    }

    /** When the first drone has searched for 10 s: the second one is still on board. */
    private static final double EARLY_SEARCH_SECONDS = LAUNCH_SECONDS + DIVE_SECONDS + 10.0;

    /**
     * A wreck on the seabed 25 m to the left of the first drone, in the flat part of its
     * side-scan band (#179), that its beam crosses in the step that ends at
     * {@link #EARLY_SEARCH_SECONDS} + 1 s. The same seed gives the same moves with or without a
     * wreck, and the seed 42 draws a detection there.
     */
    private static Vector3D besideTheFirstDroneEarlyInItsSearch() {
        Simulation withoutWreck = create(Scenario.withoutWreck(42L));
        stepUntil(withoutWreck, EARLY_SEARCH_SECONDS);
        Agent drone = withoutWreck.world().agents().getFirst();
        Vector3D start = drone.position();
        withoutWreck.step(STEP);
        DronePose end = poseFlyingAlong(drone);
        Vector3D toTheLeft = end.leftDirection().scale(25.0);
        Vector3D justBehind = end.headingDirection().scale(-0.001);
        Vector3D underTheDrone = new Vector3D(drone.position().x(), -115, drone.position().z());
        Vector3D wreck = underTheDrone.add(toTheLeft).add(justBehind);
        assertThat(SensorDetection.chance(drone.specification().searchSensor(), start, end, wreck))
                .as("the beam crosses the wreck in the flat part of the band")
                .isEqualTo(0.9);
        return wreck;
    }

    private static <T extends SimulationEvent> List<T> eventsOf(List<SimulationEvent> events,
                                                                Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Nested
    class Launch {

        @Test
        void atTheStart_everyDroneIsOnBoard() {
            Simulation simulation = create(Scenario.withoutWreck(42L));

            // On board, not in the water: no Boids neighbour, no loss risk, nothing on screen.
            assertThat(simulation.world().agentCount()).isZero();
        }

        @Test
        void oneLaunchStation_putsOneDroneInTheWaterEvery120Seconds() {
            Simulation simulation = create(Scenario.withoutWreck(42L));

            List<SimulationEvent> events = stepUntil(simulation, 400);

            assertThat(eventsOf(events, DroneLaunched.class))
                    .extracting(DroneLaunched::atSeconds)
                    .containsExactly(LAUNCH_SECONDS, 2 * LAUNCH_SECONDS, 3 * LAUNCH_SECONDS);
            assertThat(simulation.world().agentCount()).isEqualTo(3);
        }

        @Test
        void aLaunchedDrone_startsAtTheDropPointAtTheSurface() {
            Simulation simulation = create(Scenario.withoutWreck(42L));

            stepUntil(simulation, LAUNCH_SECONDS);

            // Backend frame (ADR-0007): X = East, Y = Up (surface at 0), Z = North.
            assertThat(simulation.world().agents()).singleElement()
                    .extracting(Agent::position)
                    .isEqualTo(new Vector3D(1000, 0, 1000));
        }
    }

    @Nested
    class Dive {

        @Test
        void aDrone_goesStraightDownToItsWorkingDepthInTheDiveTime() {
            Simulation simulation = create(Scenario.withoutWreck(42L));
            stepUntil(simulation, LAUNCH_SECONDS);
            Agent first = simulation.world().agents().getFirst();

            stepUntil(simulation, LAUNCH_SECONDS + DIVE_SECONDS / 2);
            Vector3D halfWay = first.position();
            stepUntil(simulation, LAUNCH_SECONDS + DIVE_SECONDS);

            assertThat(halfWay).isEqualTo(new Vector3D(1000, -WORKING_DEPTH / 2, 1000));
            assertThat(first.position().y()).isCloseTo(-WORKING_DEPTH, within(1e-9));
        }
    }

    @Nested
    class Search {

        @Test
        void aSearchingDrone_staysAtItsWorkingDepthAndMovesAtItsCruiseSpeed() {
            Simulation simulation = create(Scenario.withoutWreck(42L));
            stepUntil(simulation, LAUNCH_SECONDS + DIVE_SECONDS + 1);
            Agent first = simulation.world().agents().stream()
                    .filter(agent -> agent.position().y() < -WORKING_DEPTH + 1e-6)
                    .findFirst().orElseThrow();

            for (int step = 0; step < 300; step++) {
                simulation.step(STEP);
                assertThat(first.position().y()).isCloseTo(-WORKING_DEPTH, within(1e-9));
                assertThat(first.velocity().y()).isZero();
                assertThat(first.velocity().magnitude()).isCloseTo(1.5, within(1e-9));
            }
        }

        @Test
        void aSearchingDrone_neverTurnsFasterThanItsMaxTurnRate() {
            // 10 degrees per second for the torpedo of the scoring catalog: no sideways move.
            Simulation simulation = create(Scenario.withoutWreck(42L));
            stepUntil(simulation, LAUNCH_SECONDS + DIVE_SECONDS + 1);
            Agent first = simulation.world().agents().stream()
                    .filter(agent -> agent.position().y() < -WORKING_DEPTH + 1e-6)
                    .findFirst().orElseThrow();

            Vector3D before = first.velocity();
            for (int step = 0; step < 600; step++) {
                simulation.step(STEP);
                Vector3D after = first.velocity();
                double cosine = before.dot(after) / (before.magnitude() * after.magnitude());
                double turnDegrees = Math.toDegrees(Math.acos(Math.min(1.0, cosine)));
                assertThat(turnDegrees).isLessThanOrEqualTo(10.0 + 1e-6);
                before = after;
            }
        }

        @Test
        void wreckUnderTheDropPoint_isNeverSeen() {
            // Right under the drone on the way down, then in the nadir gap or behind the beam:
            // the sonar only works at the working depth, and it does not see under the drone.
            Scenario wreck = Scenario.withWreckAt(new Vector3D(1000, -115, 1000), 42L);

            SimulationResult result = create(wreck).runToEnd(STEP);

            assertThat(eventsOf(result.events(), TargetDetected.class)).isEmpty();
        }

        @Test
        void wreckBesideTheSearchTrack_isDetectedOnlyOnceADroneSearches() {
            Scenario wreck = Scenario.withWreckAt(besideTheFirstDroneEarlyInItsSearch(), 42L);
            Simulation simulation = create(wreck);

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.TARGET_DETECTED);
            List<TargetDetected> detections = eventsOf(result.events(), TargetDetected.class);
            assertThat(detections).hasSize(1);
            assertThat(detections.getFirst().atSeconds())
                    .isEqualTo(EARLY_SEARCH_SECONDS + STEP);
        }
    }

    @Nested
    class AscentAndRecovery {

        @Test
        void everyDrone_isBackAtTheSurfaceBeforeItsLatestTime() {
            SimulationResult result = create(Scenario.withoutWreck(42L)).runToEnd(STEP);

            // One recovery station, 20 min each, first launched first recovered: drone 1 must be
            // at the surface 60 min before the limit time, drone 2 40 min, drone 3 20 min.
            Map<UUID, Double> launchedAt = eventsOf(result.events(), DroneLaunched.class).stream()
                    .collect(Collectors.toMap(DroneLaunched::droneId, DroneLaunched::atSeconds));
            Map<UUID, DroneSurfaced> surfaced = eventsOf(result.events(), DroneSurfaced.class)
                    .stream().collect(Collectors.toMap(DroneSurfaced::droneId,
                            Function.identity()));
            assertThat(surfaced).hasSize(3);
            List<UUID> launchOrder = eventsOf(result.events(), DroneLaunched.class).stream()
                    .map(DroneLaunched::droneId).toList();
            for (int index = 0; index < 3; index++) {
                double latest = LIMIT_TIME_SECONDS - (3 - index) * RECOVERY_SECONDS;
                assertThat(surfaced.get(launchOrder.get(index)).atSeconds())
                        .isLessThanOrEqualTo(latest)
                        .isGreaterThan(latest - 2 * STEP - 1e-9);
            }
            assertThat(launchedAt).hasSize(3);
        }

        @Test
        void tinySearchWindow_theDroneComesUpDuringItsDiveAndIsNotLate() {
            // Drone 1 must be at the surface 0.1 s after the latest ascent from its working
            // depth: waiting until it reaches that depth would make it late by most of a step,
            // so it comes back up one step before, while it still dives.
            double latestAtSurface = LAUNCH_SECONDS + DIVE_SECONDS + ASCENT_SECONDS + 0.1;
            Duration limitTime = Duration.ofMillis(
                    Math.round((latestAtSurface + 3 * RECOVERY_SECONDS) * 1000));
            Mission tight = new Mission(MISSION.searchArea(), 115, LossRiskLevel.NONE,
                    MISSION.dropPoint(), Optional.of(limitTime));
            Simulation simulation = Simulation.create(FLEET, tight, Scenario.withoutWreck(42L),
                    EndConditions.missionEnd(limitTime.toMillis() / 1000.0), DemoOptions.none());

            SimulationResult result = simulation.runToEnd(STEP);

            DroneSurfaced first = eventsOf(result.events(), DroneSurfaced.class).getFirst();
            assertThat(first.atSeconds()).isLessThanOrEqualTo(latestAtSurface);
            assertThat(result.estimatedMissionEndSeconds().getAsDouble())
                    .isLessThanOrEqualTo(limitTime.toMillis() / 1000.0);
        }

        @Test
        void eachAscent_startsAboutTheAscentTimeBeforeTheDroneIsAtTheSurface() {
            SimulationResult result = create(Scenario.withoutWreck(42L)).runToEnd(STEP);

            Map<UUID, Double> ascentStart = eventsOf(result.events(), AscentStarted.class)
                    .stream().collect(Collectors.toMap(AscentStarted::droneId,
                            AscentStarted::atSeconds));
            for (DroneSurfaced surfaced : eventsOf(result.events(), DroneSurfaced.class)) {
                assertThat(surfaced.atSeconds() - ascentStart.get(surfaced.droneId()))
                        .isCloseTo(ASCENT_SECONDS, within(STEP));
            }
        }

        @Test
        void aDroneAtTheSurface_leavesTheWater() {
            Simulation simulation = create(Scenario.withoutWreck(42L));

            SimulationResult result = simulation.runToEnd(STEP);

            assertThat(result.end().reason()).isEqualTo(EndReason.ALL_DRONES_BACK);
            assertThat(simulation.world().agentCount()).isZero();
        }

        @Test
        void noWreck_theMissionEndsWithTheLastRecovery() {
            SimulationResult result = create(Scenario.withoutWreck(42L)).runToEnd(STEP);

            double lastSurfacing = eventsOf(result.events(), DroneSurfaced.class).getLast()
                    .atSeconds();
            assertThat(result.estimatedMissionEndSeconds()).hasValueCloseTo(
                    lastSurfacing + RECOVERY_SECONDS, within(1e-6));
            assertThat(result.estimatedMissionEndSeconds().getAsDouble())
                    .isLessThanOrEqualTo(LIMIT_TIME_SECONDS);
        }

        @Test
        void wreckDetected_theDronesInTheWaterComeUpAndTheOthersStayOnBoard() {
            // Detected by the first drone early in its search, at 231 s: the second drone is
            // still on board (in the water at 240 s), so only the first one comes up and is
            // recovered.
            Scenario wreck = Scenario.withWreckAt(besideTheFirstDroneEarlyInItsSearch(), 42L);

            SimulationResult result = create(wreck).runToEnd(STEP);

            double detectedAt = result.wreckDetectedAtSeconds().orElseThrow();
            assertThat(result.estimatedMissionEndSeconds()).hasValueCloseTo(
                    detectedAt + ASCENT_SECONDS + RECOVERY_SECONDS, within(1e-6));
        }
    }

    /** What the fleet used: the drones launched and their hours in the water (#133). */
    @Nested
    class Resources {

        private static final double SECONDS_PER_HOUR = 3600.0;

        @Test
        void everyDroneBack_countsEachOneFromItsLaunchToTheSurface() {
            SimulationResult result = create(Scenario.withoutWreck(42L)).runToEnd(STEP);

            double launchSeconds = eventsOf(result.events(), DroneLaunched.class).stream()
                    .mapToDouble(DroneLaunched::atSeconds).sum();
            double surfaceSeconds = eventsOf(result.events(), DroneSurfaced.class).stream()
                    .mapToDouble(DroneSurfaced::atSeconds).sum();
            ResourcesUsed resources = result.resourcesUsed().orElseThrow();
            assertThat(resources.dronesLaunched()).isEqualTo(3);
            assertThat(resources.hoursInWater()).isCloseTo(
                    (surfaceSeconds - launchSeconds) / SECONDS_PER_HOUR, within(1e-9));
        }

        @Test
        void wreckDetectedEarly_countsTheAscentButNotTheDronesStillOnBoard() {
            Scenario wreck = Scenario.withWreckAt(besideTheFirstDroneEarlyInItsSearch(), 42L);

            SimulationResult result = create(wreck).runToEnd(STEP);

            double detectedAt = result.wreckDetectedAtSeconds().orElseThrow();
            ResourcesUsed resources = result.resourcesUsed().orElseThrow();
            assertThat(resources.dronesLaunched()).isEqualTo(1);
            assertThat(resources.hoursInWater()).isCloseTo(
                    (detectedAt - LAUNCH_SECONDS + ASCENT_SECONDS) / SECONDS_PER_HOUR,
                    within(1e-9));
        }

        @Test
        void droneLost_countsUntilItsLoss() {
            Mission risky = new Mission(MISSION.searchArea(), 115, LossRiskLevel.EXTREME,
                    MISSION.dropPoint(), MISSION.limitTime());
            SimulationResult result = firstRunWithALoss(risky);

            double expectedSeconds = 0;
            for (SimulationEvent event : result.events()) {
                expectedSeconds += switch (event) {
                    case DroneLaunched launched -> -launched.atSeconds();
                    case DroneSurfaced surfaced -> surfaced.atSeconds();
                    case DroneLost lost -> lost.atSeconds();
                    default -> 0;
                };
            }
            assertThat(result.resourcesUsed().orElseThrow().hoursInWater())
                    .isCloseTo(expectedSeconds / SECONDS_PER_HOUR, within(1e-9));
        }

        // 15 % of risk per 24 h: a few seeds are enough to lose a drone in 2 hours.
        private static SimulationResult firstRunWithALoss(Mission risky) {
            for (long seed = 0; seed < 1000; seed++) {
                SimulationResult result = Simulation.create(FLEET, risky,
                        Scenario.withoutWreck(seed), EndConditions.missionEnd(LIMIT_TIME_SECONDS),
                        DemoOptions.none()).runToEnd(STEP);
                if (result.lostDroneCount() > 0) {
                    return result;
                }
            }
            throw new AssertionError("no drone lost in 1000 runs");
        }
    }

    @Test
    void sameSeed_givesTheSameRun() {
        SimulationResult first = create(Scenario.withoutWreck(7L)).runToEnd(STEP);
        SimulationResult second = create(Scenario.withoutWreck(7L)).runToEnd(STEP);

        assertThat(first).isEqualTo(second);
    }

    @Test
    void sameSeedWithAWreck_givesTheSameDetectionDraws() {
        // The detection chance is drawn from its own stream of the seed (#179).
        Scenario wreck = Scenario.withWreckAt(besideTheFirstDroneEarlyInItsSearch(), 42L);

        SimulationResult first = create(wreck).runToEnd(STEP);
        SimulationResult second = create(wreck).runToEnd(STEP);

        assertThat(first).isEqualTo(second);
    }

    @Nested
    class GoldenMaster {

        /**
         * Golden master of a scoring run with a wreck (#179): every event of the run with seed 42,
         * and every 10 s of simulated time the drones in the water (id, position, velocity), one
         * per line. The run lasts 503 s of simulated time. The first drone's beam passes over
         * this wreck at 260 s with a chance of about 0.51 and misses it; the third drone finds it
         * at 503 s. The file pins the moves, the shape of the sensor and the draws of the
         * detection stream. If a line changes, find why before updating the file. Updated in
         * #245: Boids hears the drones up to the modem range and keeps them apart by their swath,
         * so the drones move differently from 350 s, and the third drone finds the wreck 3 s
         * sooner. Updated in #246: the separation grows as the neighbour gets closer, and the
         * third drone finds the wreck at 503 s. The fleet keeps a cohesion of 1.5 (0 by default
         * since #246): without it the drones spread out and no drone finds this wreck.
         */
        private static final String SEED_42_SCORING_RUN =
                "/golden-master/seed-42-scoring-run-events.txt";
        private static final Vector3D MISSED_THEN_FOUND_WRECK = new Vector3D(940, -115, 1040);
        private static final long SNAPSHOT_EVERY_SECONDS = 10;

        /** The run step by step: its events, and the drones in the water every 10 s. */
        private static List<String> eventsAndDronesEveryMinute(Simulation simulation) {
            List<String> lines = new ArrayList<>();
            while (!simulation.isOver()) {
                simulation.step(STEP).forEach(event -> lines.add(event.toString()));
                long elapsedSeconds = Math.round(simulation.clock().elapsedSeconds());
                if (elapsedSeconds % SNAPSHOT_EVERY_SECONDS == 0) {
                    simulation.world().agents().stream()
                            .sorted((first, second) -> first.id().compareTo(second.id()))
                            .forEach(drone -> lines.add("at " + elapsedSeconds + " s: " + drone.id()
                                    + " " + drone.position() + " " + drone.velocity()));
                }
            }
            return lines;
        }

        @Test
        void create_seed42WithAWreck_givesTheRecordedEventsAndDrones() {
            Simulation simulation =
                    create(Scenario.withWreckAt(MISSED_THEN_FOUND_WRECK, 42L));

            List<String> lines = eventsAndDronesEveryMinute(simulation);

            // A list, not a hash: a failure shows which event or drone changed.
            assertThat(lines).containsExactlyElementsOf(readLines(SEED_42_SCORING_RUN));
        }

        private static List<String> readLines(String resource) {
            try (InputStream input = DropDiveAndAscentTest.class.getResourceAsStream(resource)) {
                if (input == null) {
                    throw new IllegalStateException("missing resource " + resource);
                }
                return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    @Nested
    class WhatTheRunNeeds {

        @Test
        void create_droneCarrierWithoutDropPoint_throwsIllegalArgumentException() {
            Mission noDropPoint = new Mission(MISSION.searchArea(), 115, LossRiskLevel.NONE,
                    Optional.empty(), MISSION.limitTime());

            assertThatThrownBy(() -> Simulation.create(FLEET, noDropPoint,
                    Scenario.withoutWreck(42L), EndConditions.missionEnd(LIMIT_TIME_SECONDS),
                    DemoOptions.none()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drop point");
        }

        @Test
        void create_droneCarrierInARunThatNeverEnds_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> Simulation.create(FLEET, MISSION,
                    Scenario.withoutWreck(42L), EndConditions.never(), DemoOptions.none()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drone carrier");
        }

        @Test
        void create_endOfRunOtherThanTheLimitTimeOfTheMission_throwsIllegalArgumentException() {
            // The plan keeps the drones searching until the limit time of the mission: a run
            // that stops at another time would cut the mission or never use its end.
            assertThatThrownBy(() -> Simulation.create(FLEET, MISSION,
                    Scenario.withoutWreck(42L), EndConditions.missionEnd(3600),
                    DemoOptions.none()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void create_planNotPossible_throwsWithTheReason() {
            Mission oneHour = new Mission(MISSION.searchArea(), 115, LossRiskLevel.NONE,
                    MISSION.dropPoint(), Optional.of(Duration.ofHours(1)));

            assertThatThrownBy(() -> Simulation.create(FLEET, oneHour,
                    Scenario.withoutWreck(42L), EndConditions.missionEnd(3600),
                    DemoOptions.none()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("has no time to search");
        }
    }

    // A searching drone flies along its heading: its velocity gives it.
    private static DronePose poseFlyingAlong(Agent drone) {
        Vector3D velocity = drone.velocity();
        return new DronePose(drone.position(), Math.atan2(velocity.z(), velocity.x()));
    }
}
