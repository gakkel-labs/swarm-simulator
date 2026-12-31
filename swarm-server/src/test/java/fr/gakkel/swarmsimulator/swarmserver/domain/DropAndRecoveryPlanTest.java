package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class DropAndRecoveryPlanTest {

    private static final double HOUR = 3600.0;
    private static final DroneSpecification DRONE = TestDrones.scoringDetectionDrone();
    private static final DroneCarrierSpecification ONE_STATION_EACH =
            new DroneCarrierSpecification("swarm-carrier", 30, 1, 1);
    private static final SearchArea SEARCH_AREA = new SearchArea(7000, 7000);

    private static Mission mission(double seabedDepthMeters, Duration limitTime) {
        return new Mission(SEARCH_AREA, seabedDepthMeters, LossRiskLevel.NONE,
                Optional.of(new DropPoint(3500, 3500)), Optional.of(limitTime));
    }

    private static List<DroneSpecification> drones(int count) {
        return Collections.nCopies(count, DRONE);
    }

    @Nested
    class Launches {

        @Test
        void oneLaunchStation_launchesTheDronesOneAfterTheOther() {
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(3), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(12)));

            // 120 s to launch each drone (ADR-0014).
            assertThat(plan.drones()).extracting(PlannedDrone::launchStartSeconds)
                    .containsExactly(0.0, 120.0, 240.0);
            assertThat(plan.drones()).extracting(PlannedDrone::inWaterAtSeconds)
                    .containsExactly(120.0, 240.0, 360.0);
        }

        @Test
        void twoLaunchStations_launchTwoDronesAtTheSameTime() {
            DroneCarrierSpecification twoTubes = new DroneCarrierSpecification("tubes", 30, 2, 1);

            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(3), twoTubes,
                    mission(1000, Duration.ofHours(12)));

            assertThat(plan.drones()).extracting(PlannedDrone::inWaterAtSeconds)
                    .containsExactly(120.0, 120.0, 240.0);
        }

        @Test
        void eachDrone_keepsItsLaunchIndexAndItsSpecification() {
            DroneSpecification other = TestDrones.detectionDrone("other", 2.0, 30.0);

            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(List.of(DRONE, other),
                    ONE_STATION_EACH, mission(1000, Duration.ofHours(12)));

            assertThat(plan.drones()).extracting(PlannedDrone::launchIndex)
                    .containsExactly(0, 1);
            assertThat(plan.drones().get(1).specification()).isEqualTo(other);
        }
    }

    @Nested
    class LatestTimeAtTheSurface {

        @Test
        void oneRecoveryStation_leavesTimeToRecoverEveryDroneAfterIt() {
            // 20 min to recover each drone, first launched is first recovered: drone 0 must be
            // at the surface 60 min before the limit time, drone 2 only 20 min before.
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(3), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(12)));

            assertThat(plan.drones()).extracting(PlannedDrone::mustBeAtSurfaceBySeconds)
                    .containsExactly(11 * HOUR, 11 * HOUR + 1200, 11 * HOUR + 2400);
        }

        @Test
        void twoRecoveryStations_recoverTwoDronesAtTheSameTime() {
            DroneCarrierSpecification twoRamps = new DroneCarrierSpecification("ramps", 30, 1, 2);

            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(3), twoRamps,
                    mission(1000, Duration.ofHours(12)));

            assertThat(plan.drones()).extracting(PlannedDrone::mustBeAtSurfaceBySeconds)
                    .containsExactly(12 * HOUR - 2400, 12 * HOUR - 1200, 12 * HOUR - 1200);
        }

        @Test
        void twoRecoveryStations_eachDroneKnowsItsStation() {
            // Going back from the limit time: drone 2 takes station 0, drone 1 the other one,
            // and drone 0 is recovered on station 0, before drone 2.
            DroneCarrierSpecification twoRamps = new DroneCarrierSpecification("ramps", 30, 1, 2);

            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(3), twoRamps,
                    mission(1000, Duration.ofHours(12)));

            assertThat(plan.drones()).extracting(drone -> drone.recoverySlot().station())
                    .containsExactly(0, 1, 0);
        }

        @Test
        void longLimitTime_theEnergyReserveDecides() {
            // 16 h of endurance less 15 % of reserve: back at the surface 13.6 h after the drone
            // is in the water, long before the 24 h of the mission.
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(24)));

            assertThat(plan.drones().get(0).mustBeAtSurfaceBySeconds())
                    .isCloseTo(120 + 13.6 * HOUR, within(1e-6));
        }
    }

    @Nested
    class DiveAndAscent {

        @Test
        void workingDepth_isTheSeabedLessTheWorkingAltitude() {
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(12)));

            assertThat(plan.drones().get(0).workingDepthMeters()).isEqualTo(985.0);
        }

        @Test
        void diveAndAscent_takeTheWorkingDepthAtTheSpeedsOfTheDrone() {
            // 985 m at 1.0 m/s down and 1.5 m/s up (Autosub6000).
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(12)));

            PlannedDrone drone = plan.drones().get(0);
            assertThat(drone.diveSeconds()).isCloseTo(985.0, within(1e-9));
            assertThat(drone.ascentSeconds()).isCloseTo(985.0 / 1.5, within(1e-9));
        }

        @Test
        void searchWindow_isWhatIsLeftBetweenTheDiveAndTheLastAscent() {
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(12)));

            // In the water at 120 s, at the working depth 985 s later; must be at the surface at
            // 12 h - 20 min, so it starts its ascent 985 / 1.5 s earlier.
            PlannedDrone drone = plan.drones().get(0);
            assertThat(drone.searchStartSeconds()).isCloseTo(1105.0, within(1e-9));
            assertThat(drone.latestAscentStartSeconds())
                    .isCloseTo(12 * HOUR - 1200 - 985.0 / 1.5, within(1e-9));
        }
    }

    @Nested
    class Possible {

        @Test
        void tenDronesInTwelveHours_isPossible() {
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(10), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(12)));

            assertThat(plan.isPossible()).isTrue();
            assertThat(plan.whyNotPossible()).isEmpty();
        }

        @Test
        void thirtyDronesInEightHours_isNotPossibleAndSaysWhichDroneCannotSearch() {
            // 30 recoveries of 20 min take 10 h: the first drone would have to be back at the
            // surface before it is even in the water.
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(30), ONE_STATION_EACH,
                    mission(1000, Duration.ofHours(8)));

            assertThat(plan.isPossible()).isFalse();
            assertThat(plan.whyNotPossible()).hasValueSatisfying(reason -> assertThat(reason)
                    .contains("drone 1 of 30 ('side-scan-drone')")
                    .contains("has no time to search"));
        }

        @Test
        void seabedNotDeeperThanTheWorkingAltitude_isNotPossible() {
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH,
                    mission(10, Duration.ofHours(12)));

            assertThat(plan.whyNotPossible()).hasValueSatisfying(reason -> assertThat(reason)
                    .contains("seabed of 10 m")
                    .contains("working altitude of 15 m"));
        }

        @Test
        void workingDepthDeeperThanTheDroneCanGo_isNotPossible() {
            DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH,
                    mission(7000, Duration.ofHours(24)));

            assertThat(plan.whyNotPossible()).hasValueSatisfying(reason -> assertThat(reason)
                    .contains("6985 m")
                    .contains("max depth of 6000 m"));
        }
    }

    @Test
    void of_missionWithoutLimitTime_throwsIllegalArgumentException() {
        Mission demo = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE);

        assertThatThrownBy(() -> DropAndRecoveryPlan.of(drones(1), ONE_STATION_EACH, demo))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limit time");
    }

    @Test
    void of_moreDronesThanTheCarrierHolds_throwsIllegalArgumentException() {
        DroneCarrierSpecification small = new DroneCarrierSpecification("small", 2, 1, 1);

        assertThatThrownBy(() -> DropAndRecoveryPlan.of(drones(3), small,
                mission(1000, Duration.ofHours(12))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'small' carries 2 drones");
    }
}
