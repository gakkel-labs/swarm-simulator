package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.BitSet;
import java.util.Objects;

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
     * the side-scan sonar: a gap between two lines is never hidden by the size of a cell.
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
        Objects.requireNonNull(searchArea, "searchArea");
        // Every cell has the same size, cut to fit the search area exactly: the share of covered
        // cells is then the share of covered seabed.
        double columns = Math.ceil(searchArea.widthEastMeters() / MAX_CELL_SIZE_METERS);
        double rows = Math.ceil(searchArea.lengthNorthMeters() / MAX_CELL_SIZE_METERS);
        if (columns * rows > MAX_CELL_COUNT) {
            throw new IllegalArgumentException("search area " + searchArea
                    + " is too large to compute its coverage: at most 10000 km²");
        }
        this.seabedY = -seabedDepthMeters;
        this.columnCount = (int) columns;
        this.rowCount = (int) rows;
        this.cellWidthMeters = searchArea.widthEastMeters() / columnCount;
        this.cellLengthMeters = searchArea.lengthNorthMeters() / rowCount;
        this.coveredCells = new BitSet(columnCount * rowCount);
    }

    /**
     * Adds the seabed that {@code sensor} saw while its drone moved from {@code startPosition} to
     * {@code end} in one step.
     */
    public void sweep(SearchSensor sensor, Vector3D startPosition, DronePose end) {
        // A side-scan beam also covers what it crossed since the start of the step.
        double reachMeters = sensor.maxRangeMeters() + startPosition.distanceTo(end.position());
        double east = end.position().x();
        double north = end.position().z();
        int firstColumn = Math.max(0, (int) ((east - reachMeters) / cellWidthMeters));
        int lastColumn = Math.min(columnCount - 1, (int) ((east + reachMeters) / cellWidthMeters));
        int firstRow = Math.max(0, (int) ((north - reachMeters) / cellLengthMeters));
        int lastRow = Math.min(rowCount - 1, (int) ((north + reachMeters) / cellLengthMeters));
        SensorSweep sweep = new SensorSweep(sensor, startPosition, end);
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

    /** True once the coverage is at least {@code thresholdPercent} of the search area. */
    public boolean hasReached(double thresholdPercent) {
        return percent() >= thresholdPercent;
    }

    private Vector3D centerOf(int column, int row) {
        return new Vector3D((column + 0.5) * cellWidthMeters, seabedY,
                (row + 0.5) * cellLengthMeters);
    }
}
