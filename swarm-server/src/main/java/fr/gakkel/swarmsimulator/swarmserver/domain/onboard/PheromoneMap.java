package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.IntConsumer;

/**
 * What one drone believes is already searched, for the ant colony search pattern (#157,
 * ADR-0020): a grid over the search area, with a mark in each cell, the "pheromone".
 *
 * <p>Real ants leave their pheromone on the ground. A drone cannot mark the sea, so each drone
 * keeps its own map, filled with its own track and the tracks the others tell it. The mark
 * repels: it means "already searched", and each pass adds one. By default a map of what is
 * searched lasts the whole mission ({@link #lasting}): a wreck does not move, so a place searched
 * stays searched, and the drones go first where the fewest passes were made (ADR-0021). The
 * operator may make it fade, by half every half-life, so a place searched long ago becomes worth
 * a new look. A map of intentions always fades, so the intention of a lost drone is soon gone.
 *
 * <p>A local entity of one drone: it changes over time, and only the drone that owns it reads
 * and writes it, on the simulation thread. Floats, not doubles: a fleet keeps one map per drone,
 * in every run that the scoring runs side by side.
 */
final class PheromoneMap {

    private final double cellMeters;
    private final double halfLifeSeconds;
    private final int columnsEast;
    private final int rowsNorth;
    /** The mark of each cell when it was last marked, row by row from the south-west corner. */
    private final float[] levels;
    /** When each cell was last marked. */
    private final float[] markedAtSeconds;

    /**
     * The half-life of {@code markHalfLife} in seconds, empty when the marks never fade.
     *
     * @throws IllegalArgumentException when the half-life is not positive
     */
    static OptionalDouble halfLifeSeconds(Optional<Duration> markHalfLife) {
        return markHalfLife.map(halfLife -> {
            if (halfLife.isNegative() || halfLife.isZero()) {
                throw new IllegalArgumentException(
                        "the half-life of a mark must be positive, got " + halfLife);
            }
            return OptionalDouble.of(halfLife.toMillis() / 1000.0);
        }).orElse(OptionalDouble.empty());
    }

    /** A map whose marks never fade: what the drone believes searched (ADR-0021). */
    static PheromoneMap lasting(SearchArea searchArea, double cellMeters) {
        return new PheromoneMap(searchArea, cellMeters, Double.POSITIVE_INFINITY);
    }

    /** A map whose marks fade by half every {@code halfLifeSeconds}, infinite for never. */
    PheromoneMap(SearchArea searchArea, double cellMeters, double halfLifeSeconds) {
        // "!(x > 0)" also refuses NaN, which fails every comparison.
        if (!(cellMeters > 0)) {
            throw new IllegalArgumentException("the cell size must be > 0 m, got " + cellMeters);
        }
        if (!(halfLifeSeconds > 0)) {
            throw new IllegalArgumentException(
                    "the half-life of a mark must be > 0 s, got " + halfLifeSeconds);
        }
        this.cellMeters = cellMeters;
        this.halfLifeSeconds = halfLifeSeconds;
        this.columnsEast = (int) Math.ceil(searchArea.widthEastMeters() / cellMeters);
        this.rowsNorth = (int) Math.ceil(searchArea.lengthNorthMeters() / cellMeters);
        this.levels = new float[columnsEast * rowsNorth];
        this.markedAtSeconds = new float[columnsEast * rowsNorth];
    }

    /**
     * Adds one to the mark of each cell that a drone going from {@code from} to {@code to} sees
     * with {@code band}: the cells whose middle is beside the segment, in the band.
     */
    void markSegment(Vector3D from, Vector3D to, SeenBand band, double nowSeconds) {
        forEachCellSeen(from, to, band, cell -> {
            levels[cell] = (float) (levelOf(cell, nowSeconds) + 1);
            markedAtSeconds[cell] = (float) nowSeconds;
        });
    }

    /** The mark at {@code point} now, 0 outside the search area. */
    double levelAt(Vector3D point, double nowSeconds) {
        int column = (int) Math.floor(point.x() / cellMeters);
        int row = (int) Math.floor(point.z() / cellMeters);
        if (column < 0 || row < 0 || column >= columnsEast || row >= rowsNorth) {
            return 0;
        }
        return levelOf(row * columnsEast + column, nowSeconds);
    }

    /**
     * The mean mark of the cells a drone would see going from {@code from} to {@code to}: 0 when
     * none is marked, or when the leg sees no cell of the search area.
     */
    double meanLevelSeenAlong(Vector3D from, Vector3D to, SeenBand band, double nowSeconds) {
        double[] sumAndCount = new double[2];
        forEachCellSeen(from, to, band, cell -> {
            sumAndCount[0] += levelOf(cell, nowSeconds);
            sumAndCount[1]++;
        });
        return sumAndCount[1] == 0 ? 0 : sumAndCount[0] / sumAndCount[1];
    }

    private double levelOf(int cell, double nowSeconds) {
        float level = levels[cell];
        if (level == 0) {
            return 0;
        }
        double ageSeconds = Math.max(0, nowSeconds - markedAtSeconds[cell]);
        return level * StrictMath.pow(0.5, ageSeconds / halfLifeSeconds);
    }

    // The cells whose middle is beside the segment (from its start, up to but not at its end), at
    // a distance from it inside the band. The end is left out, so two segments that follow each
    // other mark a cell once. A segment of no length sees nothing.
    private void forEachCellSeen(Vector3D from, Vector3D to, SeenBand band, IntConsumer action) {
        double eastStep = to.x() - from.x();
        double northStep = to.z() - from.z();
        double lengthSquared = eastStep * eastStep + northStep * northStep;
        if (lengthSquared == 0) {
            return;
        }
        double reach = band.outerMeters();
        int firstColumn = Math.max(0, cellIndexOf(Math.min(from.x(), to.x()) - reach));
        int lastColumn = Math.min(columnsEast - 1,
                cellIndexOf(Math.max(from.x(), to.x()) + reach));
        int firstRow = Math.max(0, cellIndexOf(Math.min(from.z(), to.z()) - reach));
        int lastRow = Math.min(rowsNorth - 1, cellIndexOf(Math.max(from.z(), to.z()) + reach));
        for (int row = firstRow; row <= lastRow; row++) {
            double middleNorth = (row + 0.5) * cellMeters;
            for (int column = firstColumn; column <= lastColumn; column++) {
                double middleEast = (column + 0.5) * cellMeters;
                double along = ((middleEast - from.x()) * eastStep
                        + (middleNorth - from.z()) * northStep) / lengthSquared;
                if (along < 0 || along >= 1) {
                    continue;
                }
                double distance = StrictMath.hypot(middleEast - (from.x() + along * eastStep),
                        middleNorth - (from.z() + along * northStep));
                if (distance >= band.innerMeters() && distance <= band.outerMeters()) {
                    action.accept(row * columnsEast + column);
                }
            }
        }
    }

    private int cellIndexOf(double meters) {
        return (int) Math.floor(meters / cellMeters);
    }
}
