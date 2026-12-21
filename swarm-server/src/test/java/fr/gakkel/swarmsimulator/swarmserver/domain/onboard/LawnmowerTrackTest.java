package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.List;
import org.junit.jupiter.api.Test;

class LawnmowerTrackTest {

    private static final double DEPTH_Y = -50;
    /** Long from west to east: the west-east lines are 400 m long. */
    private static final SearchArea SEARCH_AREA = new SearchArea(400, 240);
    private static final List<Double> LINES = List.of(42.5, 77.5);

    private static Vector3D at(double east, double north) {
        return new Vector3D(east, DEPTH_Y, north);
    }

    @Test
    void directionFrom_westEastLinesAtTheirWestEnd_goesEastAlongTheFirstLine() {
        LawnmowerTrack track = LawnmowerTrack.from(at(0, 42.5), LINES, SEARCH_AREA,
                LineDirection.WEST_EAST);

        Vector3D direction = track.directionFrom(at(0, 42.5), 10);

        assertThat(direction.x()).isCloseTo(1, within(1e-9));
        assertThat(direction.z()).isCloseTo(0, within(1e-9));
        assertThat(track.isSweepingALine()).isTrue();
        assertThat(track.lineSweptMeters()).isEqualTo(42.5);
    }

    @Test
    void directionFrom_westEastLinesFromTheEastSide_goesToTheEastEndOfTheNearestLine() {
        LawnmowerTrack track = LawnmowerTrack.from(at(400, 100), LINES, SEARCH_AREA,
                LineDirection.WEST_EAST);

        Vector3D direction = track.directionFrom(at(400, 100), 1000);

        assertThat(direction.x()).isCloseTo(0, within(1e-9));
        assertThat(direction.z()).isCloseTo(-1, within(1e-9));
    }

    @Test
    void directionFrom_southNorthLinesAtTheirSouthEnd_goesNorth() {
        LawnmowerTrack track = LawnmowerTrack.from(at(42.5, 0), LINES, SEARCH_AREA,
                LineDirection.SOUTH_NORTH);

        Vector3D direction = track.directionFrom(at(42.5, 0), 10);

        assertThat(direction.x()).isCloseTo(0, within(1e-9));
        assertThat(direction.z()).isCloseTo(1, within(1e-9));
    }
}
