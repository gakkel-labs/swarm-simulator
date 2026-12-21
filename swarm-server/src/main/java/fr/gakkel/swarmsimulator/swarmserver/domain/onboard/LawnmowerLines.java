package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import java.util.ArrayList;
import java.util.List;

/**
 * The parallel lines of the lawnmower over a search area, and the block of neighboring lines of
 * each drone (#156, ADR-0017). In the line frame of {@link LineDirection}, the lines go from south
 * to north, so each one is only its distance across the lines.
 *
 * <p>A value object: every drone computes the same lines from the same mission, with no message.
 *
 * @param acrossMeters the lines, as distances across them from the first side, in increasing
 *                     order
 * @param droneCount how many drones share them
 */
record LawnmowerLines(List<Double> acrossMeters, int droneCount) {

    LawnmowerLines {
        acrossMeters = List.copyOf(acrossMeters);
        if (droneCount < 1) {
            throw new IllegalArgumentException("drone count must be >= 1, got " + droneCount);
        }
    }

    /**
     * Fits a whole number of pairs in the width of the search area. The pairs come closer than
     * {@code spacing} when needed, never farther. A fleet with more drones
     * than lines gets more lines: each drone has at least one.
     */
    static LawnmowerLines over(SearchArea searchArea, LineSpacing spacing, int droneCount) {
        double widthAcross = searchArea.widthEastMeters();
        double widestPairWidth = spacing.withinPairMeters() + spacing.betweenPairsMeters();
        int pairCount = (int) Math.max(Math.ceil(widthAcross / widestPairWidth),
                Math.ceil(droneCount / 2.0));
        double pairWidth = widthAcross / pairCount;
        // In an area narrower than a pair (never a real mission), or with more drones than lines,
        // the two lines of a pair come closer too, to stay inside.
        double withinPair = Math.min(spacing.withinPairMeters(), pairWidth / 2);
        List<Double> lines = new ArrayList<>(2 * pairCount);
        for (int pair = 0; pair < pairCount; pair++) {
            double firstLine = pair * pairWidth + (pairWidth - withinPair) / 2;
            lines.add(firstLine);
            lines.add(firstLine + withinPair);
        }
        return new LawnmowerLines(lines, droneCount);
    }

    /**
     * The default direction of the lines (#225): the one where the drone with the most lines
     * has the shortest way to go. Fewer, longer lines mean fewer turns, but they are harder to
     * share: 34 lines for 10 drones give 4 lines to some of them, and the mission waits for the
     * last one. South-north when both are as long, so a square search area keeps the lines it
     * always had.
     *
     * <p>Only the mission and the size of the fleet count, never the data sheet of one drone:
     * in a fleet of several models, every drone must choose the same lines.
     */
    static LineDirection fastestDirection(SearchArea searchArea, LineSpacing spacing,
                                          int droneCount) {
        double southNorth = longestBlockMeters(searchArea, spacing, droneCount);
        double westEast = longestBlockMeters(LineDirection.WEST_EAST.swapIfWestEast(searchArea),
                spacing, droneCount);
        return westEast < southNorth ? LineDirection.WEST_EAST : LineDirection.SOUTH_NORTH;
    }

    // The lines of the busiest drone and the turns between them, for south-north lines: a turn
    // is the mean distance between two lines. The way to the first line is left out: it is about
    // the same in both directions.
    private static double longestBlockMeters(SearchArea searchArea, LineSpacing spacing,
                                             int droneCount) {
        int lineCount = over(searchArea, spacing, droneCount).acrossMeters().size();
        int busiestBlock = Math.ceilDiv(lineCount, droneCount);
        double turnMeters = searchArea.widthEastMeters() / lineCount;
        return busiestBlock * searchArea.lengthNorthMeters() + (busiestBlock - 1) * turnMeters;
    }

    /**
     * The lines of one drone, from west to east. The blocks have the same number of lines, give
     * or take one.
     *
     * @param launchIndex the place of the drone in the launch order, from 0
     */
    List<Double> blockOf(int launchIndex) {
        if (launchIndex < 0 || launchIndex >= droneCount) {
            throw new IllegalArgumentException("launch index must be from 0 to "
                    + (droneCount - 1) + ", got " + launchIndex);
        }
        return acrossMeters.subList(firstLineOf(launchIndex), firstLineOf(launchIndex + 1));
    }

    private int firstLineOf(int launchIndex) {
        return (int) ((long) launchIndex * acrossMeters.size() / droneCount);
    }
}
