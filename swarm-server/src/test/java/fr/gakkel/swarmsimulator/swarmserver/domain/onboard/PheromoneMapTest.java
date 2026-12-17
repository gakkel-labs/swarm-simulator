package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.Test;

class PheromoneMapTest {

    private static final SearchArea SEARCH_AREA = new SearchArea(400, 400);
    private static final double CELL_METERS = 10;
    private static final double HALF_LIFE_SECONDS = 3600;
    /** A side-scan sonar: nothing seen right under the drone. */
    private static final SeenBand SIDE_SCAN = new SeenBand(15, 35);

    private final PheromoneMap map = new PheromoneMap(SEARCH_AREA, CELL_METERS, HALF_LIFE_SECONDS);

    // A leg towards the North, 100 m from the west side.
    private void markLegNorth(double nowSeconds) {
        map.markSegment(point(100, 0), point(100, 200), SIDE_SCAN, nowSeconds);
    }

    private static Vector3D point(double eastMeters, double northMeters) {
        return new Vector3D(eastMeters, -50, northMeters);
    }

    @Test
    void levelAt_neverMarked_isZero() {
        assertThat(map.levelAt(point(125, 100), 0)).isZero();
    }

    @Test
    void markSegment_cellInTheSeenBand_getsOne() {
        markLegNorth(0);

        assertThat(map.levelAt(point(125, 100), 0)).isCloseTo(1, within(1e-6));
        assertThat(map.levelAt(point(75, 100), 0)).isCloseTo(1, within(1e-6));
    }

    @Test
    void markSegment_cellUnderTheDrone_staysZero() {
        markLegNorth(0);

        assertThat(map.levelAt(point(105, 100), 0)).isZero();
    }

    @Test
    void markSegment_cellBeyondTheSeenBand_staysZero() {
        markLegNorth(0);

        assertThat(map.levelAt(point(145, 100), 0)).isZero();
    }

    @Test
    void markSegment_cellBeyondTheEndOfTheLeg_staysZero() {
        markLegNorth(0);

        assertThat(map.levelAt(point(125, 300), 0)).isZero();
    }

    @Test
    void levelAt_afterOneHalfLife_isHalf() {
        markLegNorth(0);

        assertThat(map.levelAt(point(125, 100), HALF_LIFE_SECONDS))
                .isCloseTo(0.5, within(1e-6));
    }

    @Test
    void levelAt_lastingMapAfterAWholeMission_isStillOne() {
        PheromoneMap searched = PheromoneMap.lasting(SEARCH_AREA, CELL_METERS);
        searched.markSegment(point(100, 0), point(100, 200), SIDE_SCAN, 0);

        assertThat(searched.levelAt(point(125, 100), 365 * 24 * 3600))
                .isCloseTo(1, within(1e-6));
    }

    @Test
    void markSegment_lastingMapPassedTwice_countsTwoPasses() {
        PheromoneMap searched = PheromoneMap.lasting(SEARCH_AREA, CELL_METERS);
        searched.markSegment(point(100, 0), point(100, 200), SIDE_SCAN, 0);

        searched.markSegment(point(100, 0), point(100, 200), SIDE_SCAN, 12 * 3600);

        assertThat(searched.levelAt(point(125, 100), 12 * 3600)).isCloseTo(2, within(1e-6));
    }

    @Test
    void markSegment_secondPassAfterOneHalfLife_addsToWhatIsLeft() {
        markLegNorth(0);

        markLegNorth(HALF_LIFE_SECONDS);

        assertThat(map.levelAt(point(125, 100), HALF_LIFE_SECONDS))
                .isCloseTo(1.5, within(1e-6));
    }

    @Test
    void markSegment_partlyOutsideTheSearchArea_marksOnlyTheCellsInside() {
        map.markSegment(point(390, 0), point(390, 200), SIDE_SCAN, 0);

        assertThat(map.levelAt(point(365, 100), 0)).isCloseTo(1, within(1e-6));
    }

    @Test
    void markSegment_twoSegmentsThatFollow_markTheCellsAtTheJointOnce() {
        map.markSegment(point(100, 0), point(100, 105), SIDE_SCAN, 0);
        map.markSegment(point(100, 105), point(100, 200), SIDE_SCAN, 0);

        assertThat(map.levelAt(point(125, 105), 0)).isCloseTo(1, within(1e-6));
    }

    @Test
    void meanLevelSeenAlong_legAlreadyMarked_isOne() {
        markLegNorth(0);

        assertThat(map.meanLevelSeenAlong(point(100, 0), point(100, 200), SIDE_SCAN, 0))
                .isCloseTo(1, within(1e-6));
    }

    @Test
    void meanLevelSeenAlong_legNeverMarked_isZero() {
        markLegNorth(0);

        assertThat(map.meanLevelSeenAlong(point(300, 0), point(300, 200), SIDE_SCAN, 0))
                .isZero();
    }

    @Test
    void create_cellSizeNotPositive_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new PheromoneMap(SEARCH_AREA, 0, HALF_LIFE_SECONDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cell");
    }

    @Test
    void create_halfLifeNotPositive_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new PheromoneMap(SEARCH_AREA, CELL_METERS, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("half-life");
    }
}
