package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;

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
    private static final Duration HALF_LIFE = Duration.ofHours(6);
    private static final Duration MESSAGE_INTERVAL = Duration.ofMinutes(2);
    private static final DroneIdentity FIRST_OF_TWO = new DroneIdentity(0, 2, MOVEMENT);
    private static final Vector3D NORTH = new Vector3D(0, 0, 1.5);

    private static AntColonySearchPattern pattern(long seed) {
        return new AntColonySearchPattern(CELL_METERS, BAND, MINIMUM_LEG_METERS, HALF_LIFE,
                MESSAGE_INTERVAL, new Random(seed));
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

    /**
     * What the second drone tells when it has searched the east half: back and forth along
     * lines 40 m apart, from 520 to 1000 m from the west side.
     */
    private static List<DroneMessage> eastHalfSearchedBySecondDrone() {
        List<DroneMessage> messages = new ArrayList<>();
        boolean goingNorth = true;
        for (double east = 520; east <= 1000; east += 40) {
            messages.add(new DroneMessage.Position(1, east, goingNorth ? 0 : 1000));
            messages.add(new DroneMessage.Position(1, east, goingNorth ? 1000 : 0));
            goingNorth = !goingNorth;
        }
        return messages;
    }

    @Test
    void messageOf_beforeTheFirstSteer_isEmpty() {
        assertThat(pattern(1).messageOf(FIRST_OF_TWO)).isEmpty();
    }

    @Test
    void messageOf_afterTheFirstSteer_tellsThePositionOfTheDrone() {
        AntColonySearchPattern antColony = pattern(1);

        antColony.steer(knowledge(at(300, 400), 0, List.of()));

        assertThat(antColony.messageOf(FIRST_OF_TWO))
                .contains(new DroneMessage.Position(0, 300, 400));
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
    void messageOf_beforeTheInterval_isEmptyThenTellsAgain() {
        AntColonySearchPattern antColony = pattern(1);
        antColony.steer(knowledge(at(300, 400), 0, List.of()));
        antColony.messageOf(FIRST_OF_TWO);

        antColony.steer(knowledge(at(300, 490), 60, List.of()));
        Optional<DroneMessage> tooEarly = antColony.messageOf(FIRST_OF_TWO);
        antColony.steer(knowledge(at(300, 580), 120, List.of()));
        Optional<DroneMessage> onTime = antColony.messageOf(FIRST_OF_TWO);

        assertThat(tooEarly).isEmpty();
        assertThat(onTime).contains(new DroneMessage.Position(0, 300, 580));
    }

    @Test
    void steer_eastHalfSearchedByAnotherDrone_mostlyHeadsWest() {
        int headingWest = 0;
        for (long seed : fiftySeeds()) {
            Vector3D steer = pattern(seed).steer(
                    knowledge(at(500, 500), 0, eastHalfSearchedBySecondDrone()));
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
        List<DroneMessage> searched = new ArrayList<>();
        boolean goingNorth = true;
        for (double east = 300; east <= 1000; east += 40) {
            searched.add(new DroneMessage.Position(1, east, goingNorth ? 0 : 1000));
            searched.add(new DroneMessage.Position(1, east, goingNorth ? 1000 : 0));
            goingNorth = !goingNorth;
        }
        int headingWest = 0;
        for (long seed : fiftySeeds()) {
            if (pattern(seed).steer(knowledge(at(500, 500), 0, searched)).x() < 0) {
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
                HALF_LIFE, MESSAGE_INTERVAL, new Random(1));
        SearchArea small = new SearchArea(250, 250);
        Vector3D middle = at(125, 125);
        DroneKnowledge atTheMiddle = new DroneKnowledge(FIRST_OF_TWO, new Motion(middle, NORTH),
                List.of(), small, 100, List.of(), Optional.empty(), 0, List.of());

        Vector3D wish = antColony.steer(atTheMiddle).add(NORTH);

        assertThat(wish.magnitude()).isGreaterThan(1);
    }

    @Test
    void steer_sameSeedAndSameKnowledge_givesTheSameForces() {
        AntColonySearchPattern first = pattern(7);
        AntColonySearchPattern second = pattern(7);
        List<Vector3D> firstForces = new ArrayList<>();
        List<Vector3D> secondForces = new ArrayList<>();

        for (int minute = 0; minute < 30; minute++) {
            DroneKnowledge now = knowledge(at(100 + 20 * minute, 500), 60 * minute,
                    minute == 0 ? eastHalfSearchedBySecondDrone() : List.of());
            firstForces.add(first.steer(now));
            secondForces.add(second.steer(now));
        }

        assertThat(firstForces).isEqualTo(secondForces);
    }
}
