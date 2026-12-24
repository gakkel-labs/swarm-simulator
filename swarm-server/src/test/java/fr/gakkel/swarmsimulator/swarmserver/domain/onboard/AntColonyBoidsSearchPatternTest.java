package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AntColonyBoidsSearchPatternTest {

    private static final MovementLimits MOVEMENT = new MovementLimits(1.5, 10, 1, 1.5, 15, 6000);
    private static final double DEPTH_Y = -50;
    private static final SearchArea SEARCH_AREA = new SearchArea(1000, 1000);
    /** A band with no gap, 25 m on each side: lines 40 m apart see everything. */
    private static final SeenBand BAND = new SeenBand(0, 25);
    private static final double CELL_METERS = 10;
    private static final BoidsConfig BOIDS = BoidsConfig.builder().build();
    private static final double MARK_WEIGHT = 2;
    private static final DroneIdentity FIRST_OF_TWO = TestIdentities.of(0, 2, MOVEMENT);
    private static final Vector3D NORTH = new Vector3D(0, 0, 1.5);

    private static AntColonyBoidsSearchPattern pattern(double markWeight, long seed) {
        return new AntColonyBoidsSearchPattern(BOIDS, markWeight, CELL_METERS, BAND, 0,
                Optional.empty(), new PerDroneRandom(seed),
                new PerDroneRandom(~seed));
    }

    private static AntColonyBoidsSearchPattern pattern(long seed) {
        return pattern(MARK_WEIGHT, seed);
    }

    /**
     * 50 seeds far apart: java.util.Random gives almost the same first number for seeds that
     * follow each other (0, 1, 2...).
     */
    private static long[] fiftySeeds() {
        return new Random(42).longs(50).toArray();
    }

    private static Vector3D at(double east, double north) {
        return new Vector3D(east, DEPTH_Y, north);
    }

    private static DroneKnowledge knowledge(Vector3D position, double clockSeconds,
                                            List<KnownDrone> others, List<DroneMessage> heard) {
        return new DroneKnowledge(FIRST_OF_TWO, new Motion(position, NORTH), others,
                SEARCH_AREA, 100, List.of(), Optional.empty(), clockSeconds, heard);
    }

    private static DroneKnowledge knowledge(Vector3D position, double clockSeconds,
                                            List<DroneMessage> heard) {
        return knowledge(position, clockSeconds, List.of(), heard);
    }

    private static DroneMessage.Position positionOfSecond(int sequence, double east,
                                                          double north) {
        return new DroneMessage.Position(1, sequence, east, north, 0, 1.5);
    }

    /**
     * What the second drone tells when it searches from {@code westEast} to {@code eastEast} m
     * from the west side: back and forth along lines 40 m apart, one position at each corner.
     */
    private static List<DroneMessage> searchedBySecondDrone(double westEast, double eastEast) {
        List<DroneMessage> positions = new ArrayList<>();
        boolean goingNorth = true;
        int sequence = 0;
        for (double east = westEast; east <= eastEast; east += 40) {
            positions.add(positionOfSecond(sequence++, east, goingNorth ? 0 : 1000));
            positions.add(positionOfSecond(sequence++, east, goingNorth ? 1000 : 0));
            goingNorth = !goingNorth;
        }
        return positions;
    }

    @Nested
    class Steer {

        @Test
        void markWeightZero_steersLikeBoidsAlone() {
            KnownDrone neighbor =
                    new KnownDrone(1, new Motion(at(510, 505), new Vector3D(1, 0, 0)));
            DroneKnowledge withANeighbor = knowledge(at(500, 500), 0, List.of(neighbor),
                    searchedBySecondDrone(520, 1000));

            Vector3D steer = pattern(0, 3).steer(withANeighbor);

            assertThat(steer).isEqualTo(
                    new BoidsRules(BOIDS, new PerDroneRandom(3)).steer(withANeighbor));
        }

        @Test
        void eastHalfSearchedByAnotherDrone_mostlyPushesWest() {
            int pushedWest = 0;
            for (long seed : fiftySeeds()) {
                Vector3D steer = pattern(seed).steer(
                        knowledge(at(500, 500), 0, searchedBySecondDrone(520, 1000)));
                if (steer.x() < 0) {
                    pushedWest++;
                }
            }

            assertThat(pushedWest).isGreaterThanOrEqualTo(40);
        }

        @Test
        void eastHalfAboutToBeSearchedByOthers_mostlyPushesWest() {
            // Twelve drones each tell they go north along one line of the east half: nothing is
            // searched yet, but the first drone keeps away from where they are going.
            List<DroneMessage> intentions = new ArrayList<>();
            int sender = 1;
            for (double east = 540; east <= 980; east += 40) {
                intentions.add(new DroneMessage.Position(sender++, 0, east, 0, 0, 10));
            }
            DroneIdentity firstOfThirteen = TestIdentities.of(0, 13, MOVEMENT);
            int pushedWest = 0;
            for (long seed : fiftySeeds()) {
                Vector3D steer = pattern(seed).steer(new DroneKnowledge(firstOfThirteen,
                        new Motion(at(500, 500), NORTH), List.of(), SEARCH_AREA, 100, List.of(),
                        Optional.empty(), 0, intentions));
                if (steer.x() < 0) {
                    pushedWest++;
                }
            }

            assertThat(pushedWest).isGreaterThanOrEqualTo(40);
        }

        @Test
        void nothingSearchedYet_pushesBothWays() {
            int pushedWest = 0;
            for (long seed : fiftySeeds()) {
                if (pattern(seed).steer(knowledge(at(500, 500), 0, List.of())).x() < 0) {
                    pushedWest++;
                }
            }

            assertThat(pushedWest).isBetween(10, 40);
        }

        @Test
        void betweenTwoHeadingDraws_keepsTheSameMarkForce() {
            AntColonyBoidsSearchPattern pattern = pattern(5);
            Vector3D first = pattern.steer(knowledge(at(500, 500), 0, List.of()));

            Vector3D later = pattern.steer(knowledge(at(500, 530), 20, List.of()));

            assertThat(later).isEqualTo(first);
        }

        @Test
        void headingThatLeavesTheSearchArea_isDrawnAgainAtTheSide() {
            // The heading drawn in the middle may point east; at 5 m from the east side, a heavy
            // mark force must not press the drone against it until the end of the leg.
            for (long seed : fiftySeeds()) {
                AntColonyBoidsSearchPattern pattern = pattern(5, seed);
                pattern.steer(knowledge(at(500, 500), 0, List.of()));

                Vector3D atTheSide = pattern.steer(knowledge(at(995, 500), 10, List.of()));

                assertThat(atTheSide.x()).as("seed %d", seed).isLessThanOrEqualTo(0);
            }
        }

        @Test
        void sensorThatNeedsLongStraightLegs_keepsItsHeadingLonger() {
            // A leg of 300 m at 1.5 m/s: 200 s on the same heading, not 60 s.
            AntColonyBoidsSearchPattern pattern = new AntColonyBoidsSearchPattern(BOIDS,
                    MARK_WEIGHT, CELL_METERS, BAND, 300, Optional.empty(),
                    new PerDroneRandom(5), new PerDroneRandom(6));
            Vector3D first = pattern.steer(knowledge(at(500, 500), 0, List.of()));

            Vector3D later = pattern.steer(knowledge(at(500, 650), 100, List.of()));

            assertThat(later).isEqualTo(first);
        }

        @Test
        void anotherDroneSteeredBefore_givesTheSameForces() {
            AntColonyBoidsSearchPattern alone = pattern(7);
            AntColonyBoidsSearchPattern withTheOther = pattern(7);
            List<Vector3D> forcesAlone = new ArrayList<>();
            List<Vector3D> forcesWithTheOther = new ArrayList<>();

            for (int minute = 0; minute < 30; minute++) {
                DroneKnowledge own = knowledge(at(100 + 20 * minute, 500), 60 * minute, List.of());
                withTheOther.steer(new DroneKnowledge(TestIdentities.of(1, 2, MOVEMENT),
                        own.estimatedMotion(), List.of(), SEARCH_AREA, 100, List.of(),
                        Optional.empty(), own.clockSeconds(), List.of()));
                forcesAlone.add(alone.steer(own));
                forcesWithTheOther.add(withTheOther.steer(own));
            }

            // The other drone may be lost or not: this one draws the same numbers (#223).
            assertThat(forcesWithTheOther).isEqualTo(forcesAlone);
        }

        @Test
        void sameSeedAndSameKnowledge_givesTheSameForces() {
            AntColonyBoidsSearchPattern first = pattern(7);
            AntColonyBoidsSearchPattern second = pattern(7);
            List<Vector3D> firstForces = new ArrayList<>();
            List<Vector3D> secondForces = new ArrayList<>();

            for (int minute = 0; minute < 30; minute++) {
                DroneKnowledge now = knowledge(at(100 + 20 * minute, 500), 60 * minute,
                        minute == 0 ? searchedBySecondDrone(520, 1000) : List.of());
                firstForces.add(first.steer(now));
                secondForces.add(second.steer(now));
            }

            assertThat(firstForces).isEqualTo(secondForces);
        }
    }

    @Nested
    class Messages {

        @Test
        void beforeTheFirstSteer_isEmpty() {
            assertThat(pattern(1).messageOf(FIRST_OF_TWO)).isEmpty();
        }

        @Test
        void afterTheFirstSteer_tellsWhereTheDroneIsAndItsVelocity() {
            AntColonyBoidsSearchPattern pattern = pattern(1);

            pattern.steer(knowledge(at(300, 400), 0, List.of()));

            assertThat(pattern.messageOf(FIRST_OF_TWO))
                    .contains(new DroneMessage.Position(0, 0, 300, 400, 0, 1.5));
        }

        @Test
        void askedTwice_sendsTheMessageOnce() {
            AntColonyBoidsSearchPattern pattern = pattern(1);
            pattern.steer(knowledge(at(300, 400), 0, List.of()));
            pattern.messageOf(FIRST_OF_TWO);

            assertThat(pattern.messageOf(FIRST_OF_TWO)).isEmpty();
        }

        @Test
        void beforeTheInterval_sendsNothingNew() {
            AntColonyBoidsSearchPattern pattern = pattern(1);
            pattern.steer(knowledge(at(300, 400), 0, List.of()));
            pattern.messageOf(FIRST_OF_TWO);

            pattern.steer(knowledge(at(300, 490), 60, List.of()));

            assertThat(pattern.messageOf(FIRST_OF_TWO)).isEmpty();
        }

        @Test
        void afterTheInterval_sendsTheNextPosition() {
            AntColonyBoidsSearchPattern pattern = pattern(1);
            pattern.steer(knowledge(at(300, 400), 0, List.of()));
            pattern.messageOf(FIRST_OF_TWO);

            pattern.steer(knowledge(at(300, 580),
                    AntColonyBoidsSearchPattern.MESSAGE_INTERVAL_SECONDS, List.of()));

            assertThat(pattern.messageOf(FIRST_OF_TWO))
                    .contains(new DroneMessage.Position(0, 1, 300, 580, 0, 1.5));
        }
    }

    @Nested
    class Marks {

        @Test
        void ownTrack_isMarkedAtTheNextHeadingDraw() {
            AntColonyBoidsSearchPattern pattern = pattern(1);
            pattern.steer(knowledge(at(300, 400), 0, List.of()));

            pattern.steer(knowledge(at(300, 490),
                    AntColonyBoidsSearchPattern.HEADING_INTERVAL_SECONDS, List.of()));

            assertThat(pattern.markAt(FIRST_OF_TWO, at(305, 450), 60))
                    .isCloseTo(1, within(1e-6));
        }

        @Test
        void twoPositionsThatFollowEachOther_markTheTrackBetween() {
            AntColonyBoidsSearchPattern pattern = pattern(1);

            pattern.steer(knowledge(at(100, 100), 0, List.of(
                    positionOfSecond(0, 600, 0), positionOfSecond(1, 600, 1000))));

            assertThat(pattern.markAt(FIRST_OF_TWO, at(610, 500), 0)).isCloseTo(1, within(1e-6));
        }

        @Test
        void withAHalfLife_markFadesByHalf() {
            AntColonyBoidsSearchPattern pattern = new AntColonyBoidsSearchPattern(BOIDS,
                    MARK_WEIGHT, CELL_METERS, BAND, 0, Optional.of(Duration.ofHours(6)),
                    new PerDroneRandom(1), new PerDroneRandom(2));

            pattern.steer(knowledge(at(100, 100), 0, List.of(
                    positionOfSecond(0, 600, 0), positionOfSecond(1, 600, 1000))));

            assertThat(pattern.markAt(FIRST_OF_TWO, at(610, 500), 6 * 3600))
                    .isCloseTo(0.5, within(1e-6));
        }

        @Test
        void onePositionLost_marksNothingItCannotKnow() {
            AntColonyBoidsSearchPattern pattern = pattern(1);

            // Position 1 is lost: the second drone may have gone anywhere in between.
            pattern.steer(knowledge(at(100, 100), 0, List.of(
                    positionOfSecond(0, 600, 0), positionOfSecond(2, 600, 1000))));

            assertThat(pattern.markAt(FIRST_OF_TWO, at(610, 500), 0)).isZero();
        }

        @Test
        void olderPositionAgain_isIgnored() {
            AntColonyBoidsSearchPattern pattern = pattern(1);

            pattern.steer(knowledge(at(100, 100), 0, List.of(
                    positionOfSecond(0, 600, 0), positionOfSecond(1, 600, 1000),
                    positionOfSecond(0, 600, 0), positionOfSecond(2, 640, 1000))));

            assertThat(pattern.markAt(FIRST_OF_TWO, at(610, 500), 0)).isCloseTo(1, within(1e-6));
        }
    }
}
