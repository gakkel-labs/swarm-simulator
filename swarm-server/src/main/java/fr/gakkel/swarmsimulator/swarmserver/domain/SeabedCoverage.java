package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The coverage of one run (#133): which part of the seabed of the search area went through the
 * useful band of a search sensor at least once (ADR-0011, section 4).
 *
 * <p>The search area is cut into cells of about 10 m. A cell is covered when a wreck lying at its
 * center would have had a chance to be detected. The rule is the one of {@link SensorDetection},
 * so the coverage and the detection can never disagree on what a sensor sees.
 *
 * <p>It also knows the overlap (#195): the cells searched more than once. A cell is searched
 * again when another drone sweeps it, or when the same drone comes back to it after
 * {@link #SAME_DRONE_RETURN_SECONDS} without sweeping it. The beams of two steps in a row of one
 * drone touch the same cells, and a heading that wobbles, as with Boids, can drop a cell at the
 * edge of the beam for a step or two: that is one pass, not two. An int and a float a cell: 8 MB
 * for a search area of 100 km².
 *
 * <p>It changes during the run and belongs to one simulation: never share it between two runs.
 */
public final class SeabedCoverage {

    /**
     * The largest side of a cell. Smaller than the nadir gap (30 m wide) and the band (35 m) of
     * the side-scan sonar, so neither can disappear. A narrower gap can: a cell counts as soon as
     * its center is covered. On a line along the grid, the edge of a band can be up to half a
     * cell off. Headings that vary, as with Boids, average this out; regular lines (#156) do not.
     */
    static final double MAX_CELL_SIZE_METERS = 10.0;

    // 10,000 km²: far above a search area (50 to 100 km²), and only 12 MB for each run.
    private static final double MAX_CELL_COUNT = 100_000_000;

    private final double seabedY;
    private final int columnCount;
    private final int rowCount;
    private final double cellWidthMeters;
    private final double cellLengthMeters;
    private final BitSet coveredCells;
    private int coveredCount;
    private final BitSet searchedAgainCells;
    private int searchedAgainCount;
    // For each cell, the drone that swept it last (its number from 1, 0 for none) and when. A
    // number instead of the id: an int a cell, not an object. A float is enough for the time:
    // about 0.01 s off after a day of simulation.
    private final int[] lastDroneNumbers;
    private final float[] lastSweptSeconds;
    private final Map<UUID, Integer> droneNumbers = new HashMap<>();
    private double nowSeconds;

    /**
     * @param searchArea        the area to cover
     * @param seabedDepthMeters the depth of the flat seabed, in metres below the surface
     * @throws IllegalArgumentException if the search area is too large for the grid
     */
    public SeabedCoverage(SearchArea searchArea, double seabedDepthMeters) {
        requireComputable(searchArea);
        // Every cell has the same size, cut to fit the search area exactly: the share of covered
        // cells then stands for the share of covered seabed.
        this.seabedY = -seabedDepthMeters;
        this.columnCount = (int) cellCount(searchArea.widthEastMeters());
        this.rowCount = (int) cellCount(searchArea.lengthNorthMeters());
        this.cellWidthMeters = searchArea.widthEastMeters() / columnCount;
        this.cellLengthMeters = searchArea.lengthNorthMeters() / rowCount;
        this.coveredCells = new BitSet(columnCount * rowCount);
        this.searchedAgainCells = new BitSet(columnCount * rowCount);
        this.lastDroneNumbers = new int[columnCount * rowCount];
        this.lastSweptSeconds = new float[columnCount * rowCount];
    }

    /**
     * Checks that the coverage of {@code searchArea} can be computed. The settings of a scoring
     * call it too, to refuse the search area before the simulations start.
     *
     * @throws IllegalArgumentException if the search area is too large for the grid
     */
    public static void requireComputable(SearchArea searchArea) {
        computableProblem(searchArea).ifPresent(problem -> {
            throw new IllegalArgumentException("search area " + problem);
        });
    }

    /**
     * Empty when the coverage of {@code searchArea} can be computed, otherwise what is wrong, for
     * the reader of the mission file (#161).
     */
    public static Optional<String> computableProblem(SearchArea searchArea) {
        Objects.requireNonNull(searchArea, "searchArea");
        if (cellCount(searchArea.widthEastMeters()) * cellCount(searchArea.lengthNorthMeters())
                > MAX_CELL_COUNT) {
            return Optional.of(searchArea + " is not valid, expected a search area small enough"
                    + " to compute its coverage: at most 10000 km²");
        }
        return Optional.empty();
    }

    // A double: the count of a huge search area does not fit in an int.
    private static double cellCount(double sideMeters) {
        return Math.ceil(sideMeters / MAX_CELL_SIZE_METERS);
    }

    /**
     * How long a cell must stay out of the beam of a drone before that drone, coming back, counts
     * it again. At 1.5 m/s a drone is then 90 m away, beyond the reach of its side-scan sonar
     * (50 m): it really went away and came back.
     */
    static final double SAME_DRONE_RETURN_SECONDS = 60;

    /**
     * Starts a new step of the run, at {@code nowSeconds} of simulation time: the sweeps after it
     * happen at that time.
     */
    public void startStep(double nowSeconds) {
        this.nowSeconds = nowSeconds;
    }

    /**
     * Adds the seabed that {@code sensor} of drone {@code droneId} saw while the drone moved from
     * {@code startPosition} to {@code end} in the current step.
     */
    public void sweep(UUID droneId, SearchSensor sensor, Vector3D startPosition,
                      DronePose end) {
        int droneNumber = droneNumbers.computeIfAbsent(
                Objects.requireNonNull(droneId, "droneId"), id -> droneNumbers.size() + 1);
        SensorSweep sweep = new SensorSweep(sensor, startPosition, end);
        double reachEast = sweep.reachEastMeters();
        double reachNorth = sweep.reachNorthMeters();
        double east = end.position().x();
        double north = end.position().z();
        int firstColumn = Math.max(0, (int) ((east - reachEast) / cellWidthMeters));
        int lastColumn = Math.min(columnCount - 1, (int) ((east + reachEast) / cellWidthMeters));
        int firstRow = Math.max(0, (int) ((north - reachNorth) / cellLengthMeters));
        int lastRow = Math.min(rowCount - 1, (int) ((north + reachNorth) / cellLengthMeters));
        for (int row = firstRow; row <= lastRow; row++) {
            for (int column = firstColumn; column <= lastColumn; column++) {
                int cell = row * columnCount + column;
                // A cell searched twice has nothing more to tell.
                if (!searchedAgainCells.get(cell)
                        && sweep.chanceAt(centerOf(column, row)) > 0) {
                    noteSwept(cell, droneNumber);
                }
            }
        }
    }

    private void noteSwept(int cell, int droneNumber) {
        if (!coveredCells.get(cell)) {
            coveredCells.set(cell);
            coveredCount++;
        } else if (lastDroneNumbers[cell] != droneNumber
                || nowSeconds - lastSweptSeconds[cell] > SAME_DRONE_RETURN_SECONDS) {
            searchedAgainCells.set(cell);
            searchedAgainCount++;
        }
        lastDroneNumbers[cell] = droneNumber;
        lastSweptSeconds[cell] = (float) nowSeconds;
    }

    /**
     * The share of the searched seabed that was searched more than once so far, from 0 to 100,
     * and 0 when nothing is searched yet (#195).
     */
    public double overlapPercent() {
        return coveredCount == 0 ? 0 : 100.0 * searchedAgainCount / coveredCount;
    }

    /** The share of the search area covered so far, from 0 to 100. */
    public double percent() {
        return 100.0 * coveredCount / (columnCount * rowCount);
    }

    /**
     * The coverage block by block (#234): the search area cut into {@code columns} x {@code rows}
     * blocks of whole cells, fewer when the search area has fewer cells. Blocks get the same
     * number of cells, give or take one row or column.
     */
    public CoverageMap map(int columns, int rows) {
        if (columns < 1 || rows < 1) {
            throw new IllegalArgumentException(
                    "a coverage map needs at least one block, got " + columns + " x " + rows);
        }
        int mapColumns = Math.min(columns, columnCount);
        int mapRows = Math.min(rows, rowCount);
        int[] coveredByBlock = new int[mapColumns * mapRows];
        int[] cellsByBlock = new int[mapColumns * mapRows];
        for (int row = 0; row < rowCount; row++) {
            int blockRow = (int) ((long) row * mapRows / rowCount);
            for (int column = 0; column < columnCount; column++) {
                int block = blockRow * mapColumns
                        + (int) ((long) column * mapColumns / columnCount);
                cellsByBlock[block]++;
                if (coveredCells.get(row * columnCount + column)) {
                    coveredByBlock[block]++;
                }
            }
        }
        List<Double> percents = new ArrayList<>(cellsByBlock.length);
        for (int block = 0; block < cellsByBlock.length; block++) {
            percents.add(100.0 * coveredByBlock[block] / cellsByBlock[block]);
        }
        return new CoverageMap(mapColumns, mapRows, percents);
    }

    /** True once the coverage is at least {@code goalPercent} of the search area. */
    public boolean hasReached(double goalPercent) {
        return percent() >= goalPercent;
    }

    private Vector3D centerOf(int column, int row) {
        return new Vector3D((column + 0.5) * cellWidthMeters, seabedY,
                (row + 0.5) * cellLengthMeters);
    }
}
