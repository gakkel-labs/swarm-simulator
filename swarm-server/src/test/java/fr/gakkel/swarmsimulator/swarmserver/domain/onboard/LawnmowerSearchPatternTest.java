package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LawnmowerSearchPatternTest {

    private static final double CRUISE_SPEED = 1.5;
    private static final double MAX_TURN_PER_SECOND = Math.toRadians(10);
    private static final MovementLimits MOVEMENT =
            new MovementLimits(CRUISE_SPEED, 10, 1, 1.5, 15, 6000);
    private static final double DEPTH_Y = -50;
    /** The lines are at 42.5, 77.5, 162.5 and 197.5 m from the west side. */
    private static final SearchArea SEARCH_AREA = new SearchArea(240, 400);
    private static final DroneIdentity ALONE = TestIdentities.of(0, 1, MOVEMENT);

    private final LawnmowerSearchPattern pattern =
            new LawnmowerSearchPattern(new LineSpacing(35, 85), Optional.empty());

    private static Vector3D at(double east, double north) {
        return new Vector3D(east, DEPTH_Y, north);
    }

    private Vector3D steer(DroneIdentity identity, Vector3D position, Vector3D velocity) {
        return pattern.steer(new DroneKnowledge(identity, new Motion(position, velocity),
                List.of(), SEARCH_AREA, 100, List.of(), Optional.empty(), 0, List.of()));
    }

    /**
     * Moves a drone like the engine does in steps of 1 s: cruise speed, limited turn rate, and
     * never out of the search area.
     */
    private List<Vector3D> swim(DroneIdentity identity, Vector3D start, double startHeading,
                                int seconds) {
        List<Vector3D> positions = new ArrayList<>(List.of(start));
        Vector3D position = start;
        double heading = startHeading;
        for (int second = 0; second < seconds; second++) {
            Vector3D velocity = new Vector3D(Math.cos(heading), 0, Math.sin(heading))
                    .scale(CRUISE_SPEED);
            Vector3D wish = velocity.add(steer(identity, position, velocity));
            double turn = Math.IEEEremainder(
                    Math.atan2(wish.z(), wish.x()) - heading, 2 * Math.PI);
            heading += Math.clamp(turn, -MAX_TURN_PER_SECOND, MAX_TURN_PER_SECOND);
            position = at(
                    Math.clamp(position.x() + Math.cos(heading) * CRUISE_SPEED, 0, 240),
                    Math.clamp(position.z() + Math.sin(heading) * CRUISE_SPEED, 0, 400));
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

    @Test
    void steer_westEastLines_sweepsTheFirstLineTowardsTheEast() {
        // From the south side, the first pair of lines is at 32.5 and 67.5 m.
        LawnmowerSearchPattern westEast = new LawnmowerSearchPattern(new LineSpacing(35, 85),
                Optional.of(LineDirection.WEST_EAST));

        Vector3D steer = westEast.steer(new DroneKnowledge(ALONE,
                new Motion(at(0, 32.5), Vector3D.ZERO), List.of(), SEARCH_AREA, 100, List.of(),
                Optional.empty(), 0, List.of()));

        assertThat(steer.x()).isCloseTo(CRUISE_SPEED, within(1e-9));
        assertThat(steer.z()).isCloseTo(0, within(1e-9));
    }

    @Test
    void steer_noDirectionOnAnAreaLongFromWestToEast_choosesWestEastLines() {
        // West-east, the first line is at 42.5 m from the south side.
        Vector3D steer = pattern.steer(new DroneKnowledge(ALONE,
                new Motion(at(0, 42.5), Vector3D.ZERO), List.of(), new SearchArea(400, 240), 100,
                List.of(), Optional.empty(), 0, List.of()));

        assertThat(steer.x()).isCloseTo(CRUISE_SPEED, within(1e-9));
        assertThat(steer.z()).isCloseTo(0, within(1e-9));
    }

    @Test
    void steer_start_goesToTheNearestCornerOfItsBlock() {
        Vector3D steer = steer(ALONE, at(197.5, 100), Vector3D.ZERO);

        assertThat(steer.x()).isCloseTo(0, within(1e-9));
        assertThat(steer.z()).isCloseTo(-CRUISE_SPEED, within(1e-9));
    }

    @Test
    void swim_fromACorner_followsEveryLineOnceInOrder() {
        List<Vector3D> positions = swim(ALONE, at(42.5, 0), Math.PI / 2, 1200);

        assertThat(linesSwum(positions)).startsWith(425L, 775L, 1625L, 1975L);
    }

    @Test
    void swim_afterATurn_isBackOnItsLineInAShortDistance() {
        List<Vector3D> positions = swim(ALONE, at(42.5, 0), Math.PI / 2, 520);

        // The second line, from the north end: 50 m after the turn the drone is on it.
        assertThat(positions.subList(280, positions.size()))
                .filteredOn(position -> position.z() < 350 && position.z() > 5)
                .isNotEmpty()
                .allSatisfy(position -> assertThat(position.x()).isCloseTo(77.5, within(1.0)));
    }

    @Test
    void swim_alongALine_reachesBothSidesOfTheSearchArea() {
        List<Vector3D> positions = swim(ALONE, at(42.5, 0), Math.PI / 2, 600);

        assertThat(positions).anySatisfy(position -> assertThat(position.z()).isEqualTo(400));
        assertThat(positions.subList(300, 600))
                .anySatisfy(position -> assertThat(position.z()).isZero());
    }

    @Test
    void swim_blockDone_goesBackOverItsLinesTheOtherWay() {
        List<Vector3D> positions = swim(ALONE, at(42.5, 0), Math.PI / 2, 2500);

        assertThat(linesSwum(positions)).startsWith(425L, 775L, 1625L, 1975L, 1975L, 1625L);
    }

    @Test
    void steer_twoDronesOfTheFleet_eachFollowsItsOwnBlock() {
        DroneIdentity first = TestIdentities.of(0, 2, MOVEMENT);
        DroneIdentity second = TestIdentities.of(1, 2, MOVEMENT);

        List<Vector3D> west = swim(first, at(120, 0), 0, 1000);
        List<Vector3D> east = swim(second, at(120, 0), 0, 1000);

        assertThat(linesSwum(west)).startsWith(775L, 425L);
        assertThat(linesSwum(east)).startsWith(1625L, 1975L);
    }

    @Test
    void steer_lineBehindTheDrone_turnsInsteadOfBraking() {
        Vector3D awayFromTheCorner = new Vector3D(0, 0, CRUISE_SPEED);

        Vector3D steer = steer(ALONE, at(42.5, 100), awayFromTheCorner);

        // A drone cannot go backwards: whatever the step, its wish must not cancel its speed.
        Vector3D wish = awayFromTheCorner.add(steer);
        assertThat(wish.magnitude()).isCloseTo(CRUISE_SPEED, within(1e-9));
        assertThat(wish.dot(awayFromTheCorner)).isCloseTo(0, within(1e-9));
    }

    @Test
    void steer_droneGoingUpOrDown_bringsItBackToAFlatMove() {
        Vector3D steer = steer(ALONE, at(42.5, 100), new Vector3D(0, 0.5, 0));

        assertThat(steer.y()).isEqualTo(-0.5);
    }
}
