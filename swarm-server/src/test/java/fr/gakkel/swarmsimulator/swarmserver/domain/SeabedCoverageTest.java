package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The share of the search area the search sensors swept at least once (#133). Axes (ADR-0007):
 * x = East, z = North, y = up; a heading of 0 points East. The search area is cut into squares
 * of 10 m, each one judged at its center.
 */
class SeabedCoverageTest {

    private static final double EAST = 0.0;
    private static final double WEST = Math.PI;
    private static final double SEABED_DEPTH = 115.0;
    private static final double WORKING_DEPTH = 100.0;
    /** 100 x 200 m: 10 columns and 20 rows of 10 m cells. */
    private static final SearchArea SEARCH_AREA = new SearchArea(100, 200);
    /** ADR-0011: sees from 15 m to 50 m on each side, nothing under the drone. */
    private static final SearchSensor SIDE_SCAN =
            TestDrones.scoringDetectionDrone().searchSensor();
    /** A fan of 130 degrees, up to 120 m in front of the drone. */
    private static final SearchSensor FORWARD = TestDrones.scoringHoveringDrone().searchSensor();

    private static final UUID DRONE = new UUID(0, 1);
    private static final UUID OTHER_DRONE = new UUID(0, 2);

    private final SeabedCoverage coverage = new SeabedCoverage(SEARCH_AREA, SEABED_DEPTH);

    private static Vector3D at(double east, double north) {
        return new Vector3D(east, -WORKING_DEPTH, north);
    }

    private void sweep(SearchSensor sensor, Vector3D start, Vector3D end, double heading) {
        sweep(DRONE, sensor, start, end, heading);
    }

    private void sweep(UUID droneId, SearchSensor sensor, Vector3D start, Vector3D end,
                       double heading) {
        coverage.sweep(droneId, sensor, start, new DronePose(end, heading));
    }

    @Test
    void percent_nothingSweptYet_isZero() {
        assertThat(coverage.percent()).isZero();
    }

    @Nested
    class SideScanSonar {

        @Test
        void percent_oneStraightPass_countsTheBandOnEachSideButNotTheNadirGap() {
            // The whole width at north = 100 m. The cell centers are 5, 15, 25... m to the side:
            // 15, 25, 35 and 45 m are in the band, 5 m is in the nadir gap. So 4 rows out of 20
            // on each side.
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);

            assertThat(coverage.percent()).isCloseTo(40.0, within(1e-9));
        }

        @Test
        void percent_sameLineTwice_countsTheSeabedOnce() {
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);
            sweep(SIDE_SCAN, at(100, 100), at(0, 100), WEST);

            assertThat(coverage.percent()).isCloseTo(40.0, within(1e-9));
        }

        @Test
        void percent_passCutIntoSmallSteps_countsTheSameSeabed() {
            for (int step = 0; step < 100; step++) {
                sweep(SIDE_SCAN, at(step, 100), at(step + 1, 100), EAST);
            }

            assertThat(coverage.percent()).isCloseTo(40.0, within(1e-9));
        }

        @Test
        void percent_neighbourLines_fillTheNadirGapOfTheLineBetweenThem() {
            // Lines 50 m apart (ADR-0011, section 6). Each neighbour sees half of the gap of the
            // middle line. Only the outer half of the gaps of the two end lines stays: 2 rows.
            sweep(SIDE_SCAN, at(0, 50), at(100, 50), EAST);
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);
            sweep(SIDE_SCAN, at(0, 150), at(100, 150), EAST);

            assertThat(coverage.percent()).isCloseTo(90.0, within(1e-9));
        }

        @Test
        void percent_turnOnTheSpot_countsNothing() {
            sweep(SIDE_SCAN, at(50, 100), at(50, 100), Math.PI / 3);

            assertThat(coverage.percent()).isZero();
        }

        @Test
        void percent_passAlongTheEdge_ignoresTheSeabedOutsideTheSearchArea() {
            // Only the north side of the beam is in the search area: 4 rows out of 20.
            sweep(SIDE_SCAN, at(0, 0), at(100, 0), EAST);

            assertThat(coverage.percent()).isCloseTo(20.0, within(1e-9));
        }

        @Test
        void percent_droneTooHighToSeeTheSeabed_countsNothing() {
            Vector3D start = new Vector3D(0, -20, 100);
            Vector3D end = new Vector3D(100, -20, 100);

            sweep(SIDE_SCAN, start, end, EAST);

            assertThat(coverage.percent()).isZero();
        }
    }

    @Nested
    class ForwardImagingSonar {

        @Test
        void percent_droneThatHovers_countsTheSeabedInItsFan() {
            // At the west edge, looking East: the fan has no gap, so the seabed right in front
            // of the drone counts, and the seabed straight to its side does not.
            sweep(FORWARD, at(0, 100), at(0, 100), EAST);

            assertThat(coverage.percent()).isBetween(50.0, 75.0);
        }

        @Test
        void percent_droneLookingOut_countsNothing() {
            sweep(FORWARD, at(0, 100), at(0, 100), WEST);

            assertThat(coverage.percent()).isZero();
        }
    }

    /**
     * The coverage only looks at the cells a sensor can reach, to go faster: whatever the
     * heading, it must find the same cells as the detection rule asked for every cell.
     */
    @ParameterizedTest
    @ValueSource(doubles = {0, 0.4, 1.1, 1.5707963267948966, 2.5, 3.9, 5.6})
    void percent_anyHeading_matchesTheDetectionRuleOnEveryCell(double heading) {
        for (SearchSensor sensor : List.of(SIDE_SCAN, FORWARD)) {
            SeabedCoverage swept = new SeabedCoverage(SEARCH_AREA, SEABED_DEPTH);
            Vector3D start = at(48, 97);
            DronePose end = new DronePose(start.add(new Vector3D(
                    30 * Math.cos(heading), 0, 30 * Math.sin(heading))), heading);

            swept.sweep(DRONE, sensor, start, end);

            int expectedCells = 0;
            for (double east = 5; east < 100; east += 10) {
                for (double north = 5; north < 200; north += 10) {
                    Vector3D center = new Vector3D(east, -SEABED_DEPTH, north);
                    if (SensorDetection.chance(sensor, start, end, center) > 0) {
                        expectedCells++;
                    }
                }
            }
            assertThat(expectedCells).isPositive();
            assertThat(swept.percent()).isCloseTo(expectedCells / 2.0, within(1e-9));
        }
    }

    @Nested
    class Grid {

        @Test
        void percent_sizesNotAMultipleOfTheCell_canStillReachOneHundred() {
            SeabedCoverage odd = new SeabedCoverage(new SearchArea(33, 47), SEABED_DEPTH);

            odd.sweep(DRONE, FORWARD, at(16, 0), new DronePose(at(16, 0), Math.PI / 2));
            odd.sweep(DRONE, FORWARD, at(16, 47), new DronePose(at(16, 47), -Math.PI / 2));

            assertThat(odd.percent()).isEqualTo(100.0);
        }

        @Test
        void constructor_searchAreaTooLargeForTheGrid_throwsIllegalArgumentException() {
            SearchArea ocean = new SearchArea(1_000_000, 1_000_000);

            assertThatThrownBy(() -> new SeabedCoverage(ocean, SEABED_DEPTH))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("1000000 x 1000000 m");
        }
    }

    @ParameterizedTest
    @CsvSource({"39.9, true", "40.0, true", "40.1, false"})
    void hasReached_comparesWithTheThreshold(double thresholdPercent, boolean reached) {
        sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);

        assertThat(coverage.hasReached(thresholdPercent)).isEqualTo(reached);
    }

    /** The share of the searched seabed that was searched more than once (#195). */
    @Nested
    class Overlap {

        @Test
        void overlapPercent_nothingSweptYet_isZero() {
            assertThat(coverage.overlapPercent()).isZero();
        }

        @Test
        void overlapPercent_oneDroneAlongALineInSmallSteps_isZero() {
            // The beams of two steps in a row touch the same cells: that is one pass, not two.
            for (int step = 0; step < 100; step++) {
                coverage.startStep(step);
                sweep(SIDE_SCAN, at(step, 100), at(step + 1, 100), EAST);
            }

            assertThat(coverage.percent()).isCloseTo(40.0, within(1e-9));
            assertThat(coverage.overlapPercent()).isZero();
        }

        @Test
        void overlapPercent_twoDronesOnTheSameLine_isOneHundred() {
            coverage.startStep(0);
            sweep(DRONE, SIDE_SCAN, at(0, 100), at(100, 100), EAST);
            sweep(OTHER_DRONE, SIDE_SCAN, at(0, 100), at(100, 100), EAST);

            assertThat(coverage.overlapPercent()).isCloseTo(100.0, within(1e-9));
        }

        @Test
        void overlapPercent_sameDroneBackLater_countsTheCellsAgain() {
            coverage.startStep(0);
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);
            coverage.startStep(SeabedCoverage.SAME_DRONE_RETURN_SECONDS + 1);
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);

            assertThat(coverage.overlapPercent()).isCloseTo(100.0, within(1e-9));
        }

        @Test
        void overlapPercent_cellOutOfTheBeamForAFewSteps_isStillOnePass() {
            // A heading that wobbles, as with Boids, can drop a cell at the edge of the beam for
            // a step or two: the drone has not come back, it never left.
            coverage.startStep(0);
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);
            coverage.startStep(1);
            coverage.startStep(2);
            coverage.startStep(3);
            sweep(SIDE_SCAN, at(0, 100), at(100, 100), EAST);

            assertThat(coverage.overlapPercent()).isZero();
        }

        @Test
        void overlapPercent_twoLinesThatShareTwoRows_isTheirShareOfTheSearchedSeabed() {
            // At north = 100 m, the band covers the rows at 55 to 85 and 115 to 145 m; at
            // north = 140 m, the rows at 95 to 125 and 155 to 185 m. Rows 115 and 125 are seen
            // twice: 2 rows out of the 14 searched.
            coverage.startStep(0);
            sweep(DRONE, SIDE_SCAN, at(0, 100), at(100, 100), EAST);
            sweep(OTHER_DRONE, SIDE_SCAN, at(0, 140), at(100, 140), EAST);

            assertThat(coverage.percent()).isCloseTo(70.0, within(1e-9));
            assertThat(coverage.overlapPercent()).isCloseTo(100.0 * 2 / 14, within(1e-9));
        }
    }

    /** Where the seabed is covered, block by block, to show the holes a lost drone leaves (#234). */
    @Nested
    class BlockMap {

        @Test
        void map_sweepInTheSouth_leavesTheNorthBlocksEmpty() {
            sweep(SIDE_SCAN, at(0, 30), at(40, 30), EAST);

            CoverageMap map = coverage.map(2, 2);

            assertThat(map.percentAt(0, 1)).isZero();
            assertThat(map.percentAt(1, 1)).isZero();
            assertThat(map.percentAt(0, 0)).isPositive();
        }

        @Test
        void map_blocksOfTheSameSize_haveTheCoverageOfTheSearchAreaAsMean() {
            sweep(SIDE_SCAN, at(0, 30), at(40, 30), EAST);
            sweep(FORWARD, at(50, 150), at(90, 150), EAST);

            CoverageMap map = coverage.map(2, 2);

            assertThat(map.meanPercent()).isCloseTo(coverage.percent(), within(1e-9));
        }

        @Test
        void map_moreBlocksThanCells_keepsOneBlockForEachCell() {
            CoverageMap map = coverage.map(50, 4);

            assertThat(map.columns()).isEqualTo(10);
            assertThat(map.rows()).isEqualTo(4);
        }

        @Test
        void map_noBlock_isRefused() {
            assertThatThrownBy(() -> coverage.map(0, 2))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
