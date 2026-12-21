package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The coverage of the search area block by block (#234): the search area cut into
 * {@code columns} from West to East and {@code rows} from South to North. It shows where the
 * holes are, for example the lines of a lost drone that nobody searched. A value object.
 *
 * @param percents the coverage of each block, from 0 to 100, row by row from the South-West
 *                 corner
 */
public record CoverageMap(int columns, int rows, List<Double> percents) {

    /** The blocks on each side of the map of a resilience report: 64 blocks in all. */
    public static final int BLOCKS_PER_SIDE = 8;

    public CoverageMap {
        if (columns < 1 || rows < 1) {
            throw new IllegalArgumentException(
                    "a coverage map needs at least one block, got " + columns + " x " + rows);
        }
        percents = List.copyOf(Objects.requireNonNull(percents, "percents"));
        if (percents.size() != columns * rows) {
            throw new IllegalArgumentException("a coverage map of " + columns + " x " + rows
                    + " needs " + columns * rows + " blocks, got " + percents.size());
        }
    }

    /** The mean of each block over {@code maps}, which must all have the same size. */
    public static CoverageMap mean(List<CoverageMap> maps) {
        if (maps.isEmpty()) {
            throw new IllegalArgumentException("a mean needs at least one coverage map");
        }
        CoverageMap first = maps.get(0);
        double[] sums = new double[first.percents.size()];
        for (CoverageMap map : maps) {
            first.requireSameSize(map);
            for (int block = 0; block < sums.length; block++) {
                sums[block] += map.percents.get(block);
            }
        }
        List<Double> means = new ArrayList<>(sums.length);
        for (double sum : sums) {
            means.add(sum / maps.size());
        }
        return new CoverageMap(first.columns, first.rows, means);
    }

    /** What each block loses from this map to {@code other}: positive where other covers less. */
    public CoverageMap minus(CoverageMap other) {
        requireSameSize(other);
        List<Double> drops = new ArrayList<>(percents.size());
        for (int block = 0; block < percents.size(); block++) {
            drops.add(percents.get(block) - other.percents.get(block));
        }
        return new CoverageMap(columns, rows, drops);
    }

    /** The coverage of the block in {@code column} (from the West), {@code row} (from the South). */
    public double percentAt(int column, int row) {
        Objects.checkIndex(column, columns);
        Objects.checkIndex(row, rows);
        return percents.get(row * columns + column);
    }

    /** The mean of the blocks. */
    public double meanPercent() {
        return percents.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }

    private void requireSameSize(CoverageMap other) {
        if (other.columns != columns || other.rows != rows) {
            throw new IllegalArgumentException("coverage maps of " + columns + " x " + rows
                    + " and " + other.columns + " x " + other.rows + " cannot be compared");
        }
    }
}
