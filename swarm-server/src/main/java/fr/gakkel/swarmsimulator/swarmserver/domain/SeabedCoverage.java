package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.BitSet;
import java.util.Objects;
import java.util.Optional;

/**
 * The coverage of one run (#133): which part of the seabed of the search area went through the
 * useful band of a search sensor at least once (ADR-0011, section 4).
 *
 * <p>The search area is cut into cells of about 10 m. A cell is covered when a wreck lying at its
 * center would have had a chance to be detected. The rule is the one of {@link SensorDetection},
 * so the coverage and the detection can never disagree on what a sensor sees.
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
     * Adds the seabed that {@code sensor} saw while its drone moved from {@code startPosition} to
     * {@code end} in one step.
     */
    public void sweep(SearchSensor sensor, Vector3D startPosition, DronePose end) {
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
                if (!coveredCells.get(cell) && sweep.chanceAt(centerOf(column, row)) > 0) {
                    coveredCells.set(cell);
                    coveredCount++;
                }
            }
        }
    }

    /** The share of the search area covered so far, from 0 to 100. */
    public double percent() {
        return 100.0 * coveredCount / (columnCount * rowCount);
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
