package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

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
import org.junit.jupiter.api.Test;

class AntColonySearchPatternTest {

    private static final MovementLimits MOVEMENT = new MovementLimits(1.5, 10, 1, 1.5, 15, 6000);
    private static final double DEPTH_Y = -50;
    private static final SearchArea SEARCH_AREA = new SearchArea(1000, 1000);
    /** A band with no gap, 25 m on each side: lines 40 m apart see everything. */
    private static final SeenBand BAND = new SeenBand(0, 25);
    private static final double CELL_METERS = 10;
    private static final double MINIMUM_LEG_METERS = 200;
    private static final DroneIdentity FIRST_OF_TWO = TestIdentities.of(0, 2, MOVEMENT);
    private static final Vector3D NORTH = new Vector3D(0, 0, 1.5);

    private static AntColonySearchPattern pattern(long seed) {
        return new AntColonySearchPattern(CELL_METERS, BAND, MINIMUM_LEG_METERS,
                Optional.empty(), new PerDroneRandom(seed));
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
                                            List<DroneMessage> heard) {
        return new DroneKnowledge(FIRST_OF_TWO, new Motion(position, NORTH), List.of(),
                SEARCH_AREA, 100, List.of(), Optional.empty(), clockSeconds, heard);
    }

    private static DroneMessage.Leg leg(int sequence, double fromEast, double fromNorth,
                                        double toEast, double toNorth) {
        return new DroneMessage.Leg(1, sequence, fromEast, fromNorth, toEast, toNorth);
    }

    /**
     * What the second drone announces when it searches from {@code westEast} to
     * {@code eastEast} m from the west side: back and forth along lines 40 m apart, one leg per
     * line and one per step to the next line. A last leg confirms the last line.
     */
    private static List<DroneMessage> searchedBySecondDrone(double westEast, double eastEast) {
        List<Vector3D> corners = new ArrayList<>();
        boolean goingNorth = true;
        for (double east = westEast; east <= eastEast; east += 40) {
            corners.add(at(east, goingNorth ? 0 : 1000));
            corners.add(at(east, goingNorth ? 1000 : 0));
            goingNorth = !goingNorth;
        }
        Vector3D last = corners.getLast();
        corners.add(at(last.x(), last.z() == 0 ? 100 : 900));
        List<DroneMessage> legs = new ArrayList<>();
        for (int sequence = 0; sequence + 1 < corners.size(); sequence++) {
            Vector3D from = corners.get(sequence);
            Vector3D to = corners.get(sequence + 1);
            legs.add(leg(sequence, from.x(), from.z(), to.x(), to.z()));
        }
        return legs;
    }

    @Test
    void messageOf_beforeTheFirstSteer_isEmpty() {
        assertThat(pattern(1).messageOf(FIRST_OF_TWO)).isEmpty();
    }

    @Test
    void messageOf_afterTheFirstSteer_announcesTheFirstLegFromTheDrone() {
        AntColonySearchPattern antColony = pattern(1);

        antColony.steer(knowledge(at(300, 400), 0, List.of()));
        Optional<DroneMessage> message = antColony.messageOf(FIRST_OF_TWO);

        assertThat(message).containsInstanceOf(DroneMessage.Leg.class);
        DroneMessage.Leg first = (DroneMessage.Leg) message.orElseThrow();
        assertThat(first.senderLaunchIndex()).isZero();
        assertThat(first.sequence()).isZero();
        assertThat(first.fromEastMeters()).isEqualTo(300);
        assertThat(first.fromNorthMeters()).isEqualTo(400);
        assertThat(Math.hypot(first.toEastMeters() - 300, first.toNorthMeters() - 400))
                .isCloseTo(MINIMUM_LEG_METERS, within(1e-6));
    }

    @Test
    void messageOf_askedTwice_sendsTheMessageOnce() {
        AntColonySearchPattern antColony = pattern(1);
        antColony.steer(knowledge(at(300, 400), 0, List.of()));
        antColony.messageOf(FIRST_OF_TWO);

        Optional<DroneMessage> second = antColony.messageOf(FIRST_OF_TWO);

        assertThat(second).isEmpty();
    }

    @Test
    void messageOf_duringTheLeg_isEmpty() {
        AntColonySearchPattern antColony = pattern(1);
        antColony.steer(knowledge(at(300, 400), 0, List.of()));
        antColony.messageOf(FIRST_OF_TWO);

        antColony.steer(knowledge(at(300, 401), 1, List.of()));

        assertThat(antColony.messageOf(FIRST_OF_TWO)).isEmpty();
    }

    @Test
    void messageOf_atTheEndOfTheLeg_announcesTheNextLegFromWhereTheDroneIs() {
        AntColonySearchPattern antColony = pattern(1);
        antColony.steer(knowledge(at(300, 400), 0, List.of()));
        DroneMessage.Leg first = (DroneMessage.Leg) antColony.messageOf(FIRST_OF_TWO)
                .orElseThrow();
        Vector3D nearTheEnd = at(first.toEastMeters() + 1, first.toNorthMeters());

        antColony.steer(knowledge(nearTheEnd, 150, List.of()));
        DroneMessage.Leg second = (DroneMessage.Leg) antColony.messageOf(FIRST_OF_TWO)
                .orElseThrow();

        assertThat(second.sequence()).isEqualTo(1);
        assertThat(second.fromEastMeters()).isEqualTo(nearTheEnd.x());
        assertThat(second.fromNorthMeters()).isEqualTo(nearTheEnd.z());
    }

    @Test
    void hear_nextLegOfAnotherDrone_marksTheLegItFinished() {
        AntColonySearchPattern antColony = pattern(1);

        antColony.steer(knowledge(at(100, 100), 0, List.of(
                leg(0, 600, 0, 600, 1000), leg(1, 600, 1000, 640, 1000))));

        assertThat(antColony.markAt(FIRST_OF_TWO, at(610, 500), 0)).isCloseTo(1, within(1e-6));
    }

    @Test
    void hear_withoutHalfLife_markStaysAfterTwelveHours() {
        AntColonySearchPattern antColony = pattern(1);

        antColony.steer(knowledge(at(100, 100), 0, List.of(
                leg(0, 600, 0, 600, 1000), leg(1, 600, 1000, 640, 1000))));

        assertThat(antColony.markAt(FIRST_OF_TWO, at(610, 500), 12 * 3600))
                .isCloseTo(1, within(1e-6));
    }

    @Test
    void hear_withAHalfLife_markFadesByHalf() {
        AntColonySearchPattern antColony = new AntColonySearchPattern(CELL_METERS, BAND,
                MINIMUM_LEG_METERS, Optional.of(Duration.ofHours(6)),
                new PerDroneRandom(1));

        antColony.steer(knowledge(at(100, 100), 0, List.of(
                leg(0, 600, 0, 600, 1000), leg(1, 600, 1000, 640, 1000))));

        assertThat(antColony.markAt(FIRST_OF_TWO, at(610, 500), 6 * 3600))
                .isCloseTo(0.5, within(1e-6));
    }

    @Test
    void hear_legNotFinishedYet_isNotMarkedAsSearched() {
        AntColonySearchPattern antColony = pattern(1);

        antColony.steer(knowledge(at(100, 100), 0, List.of(leg(0, 600, 0, 600, 1000))));

        assertThat(antColony.markAt(FIRST_OF_TWO, at(610, 500), 0)).isZero();
    }

    @Test
    void hear_oneAnnouncementLost_marksNothingItCannotKnow() {
        AntColonySearchPattern antColony = pattern(1);

        // Announcement 1 is lost: leg 0 may have ended anywhere before 600,1000 (late, or two
        // turn radiuses away), so where it ended is not known.
        antColony.steer(knowledge(at(100, 100), 0, List.of(
                leg(0, 600, 0, 600, 1000), leg(2, 640, 1000, 640, 0))));

        assertThat(antColony.markAt(FIRST_OF_TWO, at(610, 500), 0)).isZero();
    }

    @Test
    void hear_olderAnnouncementAgain_isIgnored() {
        AntColonySearchPattern antColony = pattern(1);

        // Leg 0 heard again after leg 1, then leg 2: legs 0 and 1 are marked once each.
        antColony.steer(knowledge(at(100, 100), 0, List.of(
                leg(0, 600, 0, 600, 1000), leg(1, 600, 1000, 640, 1000),
                leg(0, 600, 0, 600, 1000), leg(2, 640, 1000, 640, 0))));

        assertThat(antColony.markAt(FIRST_OF_TWO, at(610, 500), 0)).isCloseTo(1, within(1e-6));
        assertThat(antColony.markAt(FIRST_OF_TWO, at(635, 995), 0)).isCloseTo(1, within(1e-6));
    }

    @Test
    void steer_eastHalfSearchedByAnotherDrone_mostlyHeadsWest() {
        int headingWest = 0;
        for (long seed : fiftySeeds()) {
            Vector3D steer = pattern(seed).steer(
                    knowledge(at(500, 500), 0, searchedBySecondDrone(520, 1000)));
            if (steer.x() < 0) {
                headingWest++;
            }
        }

        assertThat(headingWest).isGreaterThanOrEqualTo(40);
    }

    @Test
    void steer_eastHalfAboutToBeSearchedByOthers_mostlyHeadsWest() {
        // Twelve drones each announce one line of the east half: nothing is searched yet, but
        // the first drone keeps away from where they are going.
        List<DroneMessage> intentions = new ArrayList<>();
        int sender = 1;
        for (double east = 540; east <= 980; east += 40) {
            intentions.add(new DroneMessage.Leg(sender++, 0, east, 0, east, 1000));
        }
        DroneIdentity firstOfThirteen = TestIdentities.of(0, 13, MOVEMENT);
        int headingWest = 0;
        for (long seed : fiftySeeds()) {
            Vector3D steer = pattern(seed).steer(new DroneKnowledge(firstOfThirteen,
                    new Motion(at(500, 500), NORTH), List.of(), SEARCH_AREA, 100, List.of(),
                    Optional.empty(), 0, intentions));
            if (steer.x() < 0) {
                headingWest++;
            }
        }

        assertThat(headingWest).isGreaterThanOrEqualTo(40);
    }

    @Test
    void steer_searchedAroundAndFreeFarToTheWest_mostlyHeadsWest() {
        // Searched from 300 to 1000 m from the west side: every leg of 200 m from the drone
        // sees only marks, but looking farther, the west side is free.
        int headingWest = 0;
        for (long seed : fiftySeeds()) {
            if (pattern(seed).steer(knowledge(at(500, 500), 0, searchedBySecondDrone(300, 1000)))
                    .x() < 0) {
                headingWest++;
            }
        }

        assertThat(headingWest).isGreaterThanOrEqualTo(38);
    }

    @Test
    void steer_nothingSearchedYet_headsBothWays() {
        int headingWest = 0;
        for (long seed : fiftySeeds()) {
            if (pattern(seed).steer(knowledge(at(500, 500), 0, List.of())).x() < 0) {
                headingWest++;
            }
        }

        assertThat(headingWest).isBetween(10, 40);
    }

    @Test
    void steer_searchAreaShorterThanALeg_stillGoesSomewhere() {
        AntColonySearchPattern antColony = new AntColonySearchPattern(CELL_METERS, BAND, 300,
                Optional.empty(), new PerDroneRandom(1));
        SearchArea small = new SearchArea(250, 250);
        Vector3D middle = at(125, 125);
        DroneKnowledge atTheMiddle = new DroneKnowledge(FIRST_OF_TWO, new Motion(middle, NORTH),
                List.of(), small, 100, List.of(), Optional.empty(), 0, List.of());

        Vector3D wish = antColony.steer(atTheMiddle).add(NORTH);

        assertThat(wish.magnitude()).isGreaterThan(1);
    }

    @Test
    void steer_anotherDroneSteeredBefore_givesTheSameForces() {
        AntColonySearchPattern alone = pattern(7);
        AntColonySearchPattern withTheOther = pattern(7);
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
    void steer_sameSeedAndSameKnowledge_givesTheSameForces() {
        AntColonySearchPattern first = pattern(7);
        AntColonySearchPattern second = pattern(7);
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
