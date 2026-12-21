package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;

class SpreadLawnmowerSearchPatternTest {

    private static final double CRUISE_SPEED = 1.5;
    private static final double MAX_TURN_PER_SECOND = Math.toRadians(10);
    private static final MovementLimits MOVEMENT =
            new MovementLimits(CRUISE_SPEED, 10, 1, 1.5, 15, 6000);
    private static final double DEPTH_Y = -50;
    /** The lines are at 42.5, 77.5, 162.5 and 197.5 m from the west side. */
    private static final SearchArea SEARCH_AREA = new SearchArea(240, 400);
    private static final LineSpacing PAIRS = new LineSpacing(35, 85);
    private static final Duration SILENCE = Duration.ofMinutes(5);
    private static final DroneIdentity WEST_OF_TWO = TestIdentities.of(0, 2, MOVEMENT);
    private static final DroneMessage EAST_DRONE_IN_PLACE = new DroneMessage.StripCenter(1, 180);
    /**
     * The same search area turned a quarter: for west-east lines, the lines are at 42.5, 77.5,
     * 162.5 and 197.5 m from the south side.
     */
    private static final SearchArea WIDE_AREA = new SearchArea(400, 240);
    private static final DroneMessage NORTH_DRONE_IN_PLACE = EAST_DRONE_IN_PLACE;

    private final SpreadLawnmowerSearchPattern pattern =
            new SpreadLawnmowerSearchPattern(PAIRS, SILENCE);

    private static Vector3D at(double east, double north) {
        return new Vector3D(east, DEPTH_Y, north);
    }

    private static DroneKnowledge knowledge(DroneIdentity identity, Vector3D position,
                                            Vector3D velocity, double clockSeconds,
                                            List<DroneMessage> heard) {
        return knowledge(identity, SEARCH_AREA, position, velocity, clockSeconds, heard);
    }

    private static DroneKnowledge knowledge(DroneIdentity identity, SearchArea searchArea,
                                            Vector3D position, Vector3D velocity,
                                            double clockSeconds, List<DroneMessage> heard) {
        return new DroneKnowledge(identity, new Motion(position, velocity), List.of(),
                searchArea, 100, List.of(), Optional.empty(), clockSeconds, heard);
    }

    /**
     * Moves a drone like the engine does in steps of 1 s, and gives it at each second the
     * messages {@code heardAt} returns.
     */
    private static List<Vector3D> swim(SearchPattern searchPattern, DroneIdentity identity,
                                       Vector3D start, int seconds,
                                       IntFunction<List<DroneMessage>> heardAt) {
        return swim(searchPattern, identity, SEARCH_AREA, start, seconds, heardAt);
    }

    private static List<Vector3D> swim(SearchPattern searchPattern, DroneIdentity identity,
                                       SearchArea searchArea, Vector3D start, int seconds,
                                       IntFunction<List<DroneMessage>> heardAt) {
        List<Vector3D> positions = new ArrayList<>(List.of(start));
        Vector3D position = start;
        double heading = Math.PI / 2;
        for (int second = 0; second < seconds; second++) {
            Vector3D velocity = new Vector3D(Math.cos(heading), 0, Math.sin(heading))
                    .scale(CRUISE_SPEED);
            Vector3D wish = velocity.add(searchPattern.steer(knowledge(identity, searchArea,
                    position, velocity, second, heardAt.apply(second))));
            double turn = Math.IEEEremainder(
                    Math.atan2(wish.z(), wish.x()) - heading, 2 * Math.PI);
            heading += Math.clamp(turn, -MAX_TURN_PER_SECOND, MAX_TURN_PER_SECOND);
            position = at(
                    Math.clamp(position.x() + Math.cos(heading) * CRUISE_SPEED, 0,
                            searchArea.widthEastMeters()),
                    Math.clamp(position.z() + Math.sin(heading) * CRUISE_SPEED, 0,
                            searchArea.lengthNorthMeters()));
            positions.add(position);
        }
        return positions;
    }

    /** The lines crossed at mid-length, in order: where the drone is when it passes 200 m. */
    private static List<Long> linesSwum(List<Vector3D> positions) {
        List<Long> lines = new ArrayList<>();
        for (int index = 1; index < positions.size(); index++) {
            boolean southBefore = positions.get(index - 1).z() < 200;
            boolean southNow = positions.get(index).z() < 200;
            if (southBefore != southNow) {
                lines.add(Math.round(positions.get(index).x() * 10));
            }
        }
        return lines;
    }

    /** The west-east lines crossed at mid-length, in order: where the drone passes 200 m east. */
    private static List<Long> westEastLinesSwum(List<Vector3D> positions) {
        return linesSwum(positions.stream()
                .map(position -> LineDirection.WEST_EAST.swapIfWestEast(position))
                .toList());
    }

    @Test
    void swim_aloneInTheFleet_followsTheSameLinesAsTheLawnmower() {
        DroneIdentity alone = TestIdentities.of(0, 1, MOVEMENT);

        List<Vector3D> spread = swim(pattern, alone, at(42.5, 0), 2500, second -> List.of());
        List<Vector3D> lawnmower = swim(new LawnmowerSearchPattern(PAIRS, Optional.empty()),
                alone, at(42.5, 0), 2500, second -> List.of());

        assertThat(spread).isEqualTo(lawnmower);
    }

    @Test
    void swim_neighborStillTalking_keepsToItsHalf() {
        List<Vector3D> positions = swim(pattern, WEST_OF_TWO, at(42.5, 0), 2500,
                second -> List.of(EAST_DRONE_IN_PLACE));

        assertThat(linesSwum(positions)).containsOnly(425L, 775L);
    }

    @Test
    void swim_neighborSilentLongerThanTheWait_sweepsItsLinesToo() {
        // The east drone talks for one minute, then nothing: it is lost.
        List<Vector3D> positions = swim(pattern, WEST_OF_TWO, at(42.5, 0), 2500,
                second -> second < 60 ? List.of(EAST_DRONE_IN_PLACE) : List.of());

        assertThat(linesSwum(positions)).contains(1625L, 1975L);
    }

    @Test
    void swim_neighborForgottenAfterSomeLines_goesToItsLinesBeforeSeeingItsOwnAgain() {
        List<Vector3D> positions = swim(pattern, WEST_OF_TWO, at(42.5, 0), 2500,
                second -> second < 60 ? List.of(EAST_DRONE_IN_PLACE) : List.of());

        // Its two lines first, then the two lines of the lost drone, then a new pass over all.
        assertThat(linesSwum(positions)).startsWith(425L, 775L, 1625L, 1975L, 1975L, 1625L);
    }

    @Test
    void swim_noDirectionInAWideArea_choosesTheSameWestEastLinesAsTheLawnmower() {
        DroneIdentity alone = TestIdentities.of(0, 1, MOVEMENT);

        List<Vector3D> spread = swim(pattern, alone, WIDE_AREA, at(0, 42.5), 2500,
                second -> List.of());
        List<Vector3D> lawnmower = swim(new LawnmowerSearchPattern(PAIRS, Optional.empty()),
                alone, WIDE_AREA, at(0, 42.5), 2500, second -> List.of());

        assertThat(spread).isEqualTo(lawnmower);
        assertThat(westEastLinesSwum(spread)).containsOnly(425L, 775L, 1625L, 1975L);
    }

    @Test
    void swim_westEastNeighborStillTalking_keepsToItsHalf() {
        SpreadLawnmowerSearchPattern westEast = new SpreadLawnmowerSearchPattern(PAIRS, SILENCE,
                Optional.of(LineDirection.WEST_EAST));

        List<Vector3D> positions = swim(westEast, WEST_OF_TWO, WIDE_AREA, at(0, 42.5), 2500,
                second -> List.of(NORTH_DRONE_IN_PLACE));

        assertThat(westEastLinesSwum(positions)).containsOnly(425L, 775L);
    }

    @Test
    void swim_westEastNeighborSilentLongerThanTheWait_sweepsItsLinesToo() {
        SpreadLawnmowerSearchPattern westEast = new SpreadLawnmowerSearchPattern(PAIRS, SILENCE,
                Optional.of(LineDirection.WEST_EAST));

        List<Vector3D> positions = swim(westEast, WEST_OF_TWO, WIDE_AREA, at(0, 42.5), 2500,
                second -> second < 60 ? List.of(NORTH_DRONE_IN_PLACE) : List.of());

        assertThat(westEastLinesSwum(positions)).contains(1625L, 1975L);
    }

    @Test
    void swim_southNorthAskedInAWideArea_keepsSouthNorthLines() {
        SpreadLawnmowerSearchPattern southNorth = new SpreadLawnmowerSearchPattern(PAIRS,
                SILENCE, Optional.of(LineDirection.SOUTH_NORTH));
        DroneIdentity alone = TestIdentities.of(0, 1, MOVEMENT);

        List<Vector3D> positions = swim(southNorth, alone, WIDE_AREA, at(0, 0), 3000,
                second -> List.of());

        // Four pairs 100 m wide over the 400 m from west to east: the first line of each pair.
        assertThat(linesSwum(positions)).startsWith(325L).contains(1325L, 2325L, 3325L);
    }

    @Test
    void steer_stripWidensInTheMiddleOfALine_staysOnItsLine() {
        // Halfway up its first line, going north.
        Vector3D onTheLine = at(42.5, 200);
        Vector3D north = new Vector3D(0, 0, CRUISE_SPEED);
        pattern.steer(knowledge(WEST_OF_TWO, at(42.5, 0), north, 0,
                List.of(EAST_DRONE_IN_PLACE)));
        Vector3D before = pattern.steer(knowledge(WEST_OF_TWO, onTheLine, north, 100,
                List.of(EAST_DRONE_IN_PLACE)));

        Vector3D after = pattern.steer(knowledge(WEST_OF_TWO, onTheLine, north, 500, List.of()));

        assertThat(after).isEqualTo(before);
    }

    @Test
    void messageOf_beforeTheFirstStep_isEmpty() {
        assertThat(pattern.messageOf(WEST_OF_TWO)).isEmpty();
    }

    @Test
    void messageOf_afterAStep_tellsTheMiddleOfItsStrip() {
        pattern.steer(knowledge(WEST_OF_TWO, at(42.5, 0), Vector3D.ZERO, 0,
                List.of(EAST_DRONE_IN_PLACE)));

        assertThat(pattern.messageOf(WEST_OF_TWO)).contains(new DroneMessage.StripCenter(0, 60));
    }
}
