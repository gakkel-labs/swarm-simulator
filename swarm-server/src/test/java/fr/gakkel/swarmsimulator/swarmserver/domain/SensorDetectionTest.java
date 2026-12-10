package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The chance that a search sensor sees the wreck at the end of one step. Axes (ADR-0007):
 * x = East, z = North, y = up; a heading of 0 points East.
 */
class SensorDetectionTest {

    private static final double EAST = 0.0;
    private static final double NORTH = Math.PI / 2;
    private static final double WEST = Math.PI;
    private static final double DRONE_DEPTH = -35.0;
    private static final double SEABED = -50.0;

    private static Vector3D at(double east, double north) {
        return new Vector3D(east, DRONE_DEPTH, north);
    }

    private static DronePose poseAt(double east, double north, double heading) {
        return new DronePose(at(east, north), heading);
    }

    private static Vector3D wreckAt(double east, double north) {
        return new Vector3D(east, SEABED, north);
    }

    @Nested
    class SideScanSonar {

        // ADR-0011: 50 m per side, nadir 15 m, 0.9 from 15 to 35 m, then down to 0 at 50 m.
        private final SearchSensor sonar =
                new SearchSensor.SideScanSonar(50.0, 15.0, new DetectionCurve(0.9, 35.0), 0.5);

        /** A drone that goes East from x = 0 to x = 2 and the wreck at x = 1, to its side. */
        private double chanceWhenPassingWithWreckAtSide(double sideOffsetMeters) {
            return SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(2.0, 0.0, EAST), wreckAt(1.0, sideOffsetMeters));
        }

        @Test
        void chance_wreckInTheFlatPartOfTheBand_isTheFullProbability() {
            assertThat(chanceWhenPassingWithWreckAtSide(25.0)).isEqualTo(0.9);
        }

        @Test
        void chance_wreckOnTheOtherSide_isTheSame() {
            assertThat(chanceWhenPassingWithWreckAtSide(-25.0)).isEqualTo(0.9);
        }

        @Test
        void chance_wreckInTheNadirGap_isZero() {
            assertThat(chanceWhenPassingWithWreckAtSide(5.0)).isZero();
        }

        @Test
        void chance_wreckRightUnderTheDrone_isZero() {
            assertThat(chanceWhenPassingWithWreckAtSide(0.0)).isZero();
        }

        @Test
        void chance_wreckAtTheNadirEdge_isTheFullProbability() {
            assertThat(chanceWhenPassingWithWreckAtSide(15.0)).isEqualTo(0.9);
        }

        @Test
        void chance_wreckInTheSlope_fallsWithTheDistance() {
            assertThat(chanceWhenPassingWithWreckAtSide(42.5)).isCloseTo(0.45, within(1e-12));
        }

        @Test
        void chance_wreckBeyondTheRange_isZero() {
            assertThat(chanceWhenPassingWithWreckAtSide(60.0)).isZero();
        }

        @Test
        void chance_wreckStillAhead_isZero() {
            // The beam has not reached the wreck yet: it will cross it in a later step.
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(2.0, 0.0, EAST), wreckAt(10.0, 25.0));

            assertThat(chance).isZero();
        }

        @Test
        void chance_wreckAlreadyBehind_isZero() {
            // The beam crossed it in an earlier step: one pass gives one chance only.
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(2.0, 0.0, EAST), wreckAt(-5.0, 25.0));

            assertThat(chance).isZero();
        }

        @Test
        void chance_wreckExactlyOnTheBeamAtTheEndOfTheStep_isCounted() {
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(2.0, 0.0, EAST), wreckAt(2.0, 25.0));

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void chance_droneThatDoesNotMove_isZero() {
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(0.0, 0.0, EAST), wreckAt(0.0, 25.0));

            assertThat(chance).isZero();
        }

        @Test
        void chance_droneThatMovesBackwards_stillCrossesTheWreck() {
            // Pushed back by a wall, the drone goes East while it points West: its beam still
            // went over the wreck.
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(2.0, 0.0, WEST), wreckAt(1.0, 25.0));

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void chance_droneThatOnlyTurns_isZero() {
            // A turn on the spot sweeps the beam over the wreck, but no strip of seabed went
            // under the drone: the beam must cross the wreck by a move of the drone.
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(0.0, 0.0, NORTH), wreckAt(0.5, -25.0));

            assertThat(chance).isZero();
        }

        @Test
        void chance_droneGoingNorth_usesTheEastOffsetAsTheSide() {
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(0.0, 2.0, NORTH), wreckAt(25.0, 1.0));

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void keepsLooking_afterAPass_isFalse() {
            // Each pass of the beam over the wreck is a look of its own.
            DronePose end = poseAt(2.0, 0.0, EAST);

            assertThat(SensorDetection.keepsLooking(sonar, end, wreckAt(1.0, 25.0))).isFalse();
        }

        @Test
        void chance_wreckFarBelowTheDrone_isZero() {
            // A drone high in the water column (free flight in the demo) is too far from the
            // seabed for its sonar.
            Vector3D deepWreck = new Vector3D(1.0, DRONE_DEPTH - 60.0, 25.0);

            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(2.0, 0.0, EAST), deepWreck);

            assertThat(chance).isZero();
        }
    }

    @Nested
    class ForwardImagingSonar {

        // Oculus M750d (#196): 130 degrees wide, 120 m, 0.9 up to 60 m, then down to 0.
        private final SearchSensor sonar = new SearchSensor.ForwardImagingSonar(
                120.0, 130.0, new DetectionCurve(0.9, 60.0), 0.5);

        /** A drone hovering at the origin, heading East, that looks at {@code wreck}. */
        private double chanceLookingEastAt(Vector3D wreck) {
            return SensorDetection.chance(sonar, at(0.0, 0.0), poseAt(0.0, 0.0, EAST), wreck);
        }

        @Test
        void chance_wreckInTheFanNearby_isTheFullProbability() {
            assertThat(chanceLookingEastAt(wreckAt(30.0, 0.0))).isEqualTo(0.9);
        }

        @Test
        void chance_wreckInTheSlope_fallsWithTheDistance() {
            double chance = chanceLookingEastAt(wreckAt(90.0, 0.0));

            assertThat(chance).isCloseTo(0.45, within(1e-12));
        }

        @Test
        void chance_wreckBeyondTheRange_isZero() {
            assertThat(chanceLookingEastAt(wreckAt(130.0, 0.0))).isZero();
        }

        @Test
        void chance_wreckRightUnderTheDrone_isTheFullProbability() {
            // No gap under a forward imaging sonar: the fan starts at the drone.
            assertThat(chanceLookingEastAt(wreckAt(0.0, 0.0))).isEqualTo(0.9);
        }

        @Test
        void chance_wreckOnTheEdgeOfTheFan_isCounted() {
            double halfFan = Math.toRadians(65.0);
            Vector3D onTheEdge = wreckAt(30.0 * Math.cos(halfFan), 30.0 * Math.sin(halfFan));

            assertThat(chanceLookingEastAt(onTheEdge)).isEqualTo(0.9);
        }

        @Test
        void chance_wreckJustOutsideTheFan_isZero() {
            double outside = Math.toRadians(66.0);
            Vector3D outsideTheFan = wreckAt(30.0 * Math.cos(outside), 30.0 * Math.sin(outside));

            assertThat(chanceLookingEastAt(outsideTheFan)).isZero();
        }

        @Test
        void chance_wreckBehindTheDrone_isZero() {
            assertThat(chanceLookingEastAt(wreckAt(-30.0, 0.0))).isZero();
        }

        @Test
        void chance_droneThatTurnsAway_isZero() {
            double chance = SensorDetection.chance(
                    sonar, at(0.0, 0.0), poseAt(0.0, 0.0, WEST), wreckAt(30.0, 0.0));

            assertThat(chance).isZero();
        }

        @Test
        void chance_wreckFarBelowTheDrone_isZero() {
            Vector3D deepWreck = new Vector3D(30.0, DRONE_DEPTH - 130.0, 0.0);

            assertThat(chanceLookingEastAt(deepWreck)).isZero();
        }

        @Test
        void keepsLooking_wreckOutOfTheFanButInRange_isTrue() {
            // The fan swings off the wreck for a moment: the same look goes on.
            DronePose lookingWest = poseAt(0.0, 0.0, WEST);

            assertThat(SensorDetection.keepsLooking(sonar, lookingWest, wreckAt(30.0, 0.0)))
                    .isTrue();
        }

        @Test
        void keepsLooking_wreckBeyondTheRange_isFalse() {
            DronePose lookingEast = poseAt(0.0, 0.0, EAST);

            assertThat(SensorDetection.keepsLooking(sonar, lookingEast, wreckAt(130.0, 0.0)))
                    .isFalse();
        }
    }
}
