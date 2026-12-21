package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LawnmowerLinesTest {

    private static final LineSpacing PAIRS = new LineSpacing(35, 85);
    private static final double TURN_RADIUS_METERS = 20;

    private static LawnmowerLines lines(double widthEast, LineSpacing spacing, int droneCount) {
        return LawnmowerLines.over(new SearchArea(widthEast, 400), spacing, droneCount);
    }

    @Test
    void over_widthOfWholePairs_alternatesTheTwoSpacings() {
        assertThat(lines(240, PAIRS, 1).eastMeters()).containsExactly(42.5, 77.5, 162.5, 197.5);
    }

    @Test
    void over_anyWidth_bringsThePairsCloserButKeepsThePairs() {
        // 200 m is less than two pairs of 120 m: they take 100 m each.
        assertThat(lines(200, PAIRS, 1).eastMeters()).containsExactly(32.5, 67.5, 132.5, 167.5);
    }

    @Test
    void over_regularSpacing_givesLinesAtTheSameDistance() {
        assertThat(lines(200, LineSpacing.regular(50), 1).eastMeters())
                .containsExactly(25.0, 75.0, 125.0, 175.0);
    }

    @Test
    void over_areaNarrowerThanAPair_keepsTheLinesInside() {
        assertThat(lines(20, PAIRS, 1).eastMeters()).containsExactly(5.0, 15.0);
    }

    @Test
    void over_moreDronesThanLines_addsLinesSoEachDroneHasOne() {
        LawnmowerLines lines = lines(120, PAIRS, 5);

        assertThat(lines.eastMeters()).hasSize(6).isSorted();
        for (int launchIndex = 0; launchIndex < 5; launchIndex++) {
            assertThat(lines.blockOf(launchIndex)).isNotEmpty();
        }
    }

    @Test
    void blockOf_everyDrone_sharesAllTheLinesFromWestToEast() {
        LawnmowerLines lines = lines(600, PAIRS, 3);

        List<Double> everyBlock = new ArrayList<>();
        for (int launchIndex = 0; launchIndex < 3; launchIndex++) {
            assertThat(lines.blockOf(launchIndex)).hasSizeBetween(3, 4);
            everyBlock.addAll(lines.blockOf(launchIndex));
        }

        assertThat(everyBlock).isEqualTo(lines.eastMeters());
    }

    @Test
    void blockOf_droneNotInTheFleet_throwsIllegalArgumentException() {
        LawnmowerLines lines = lines(600, PAIRS, 3);

        assertThatThrownBy(() -> lines.blockOf(3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lines.blockOf(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void over_noDrone_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> lines(600, PAIRS, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fastestDirection_longAreaAndTenDrones_keepsSouthNorthBecause34LinesShareBadly() {
        // South-north: 118 lines of 2 km, 12 for the busiest drone, about 24.7 km.
        // West-east: 34 lines of 7 km, 4 for the busiest drone, about 28.2 km.
        LineDirection direction = LawnmowerLines.fastestDirection(new SearchArea(7000, 2000),
                PAIRS, 10, TURN_RADIUS_METERS);

        assertThat(direction).isEqualTo(LineDirection.SOUTH_NORTH);
    }

    @Test
    void fastestDirection_longAreaAndOneDrone_choosesWestEastForFewerTurns() {
        LineDirection direction = LawnmowerLines.fastestDirection(new SearchArea(7000, 2000),
                PAIRS, 1, TURN_RADIUS_METERS);

        assertThat(direction).isEqualTo(LineDirection.WEST_EAST);
    }

    @Test
    void fastestDirection_tallAreaAndOneDrone_choosesSouthNorth() {
        LineDirection direction = LawnmowerLines.fastestDirection(new SearchArea(2000, 7000),
                PAIRS, 1, TURN_RADIUS_METERS);

        assertThat(direction).isEqualTo(LineDirection.SOUTH_NORTH);
    }

    @Test
    void fastestDirection_squareArea_keepsSouthNorth() {
        LineDirection direction = LawnmowerLines.fastestDirection(new SearchArea(4000, 4000),
                PAIRS, 10, TURN_RADIUS_METERS);

        assertThat(direction).isEqualTo(LineDirection.SOUTH_NORTH);
    }
}
