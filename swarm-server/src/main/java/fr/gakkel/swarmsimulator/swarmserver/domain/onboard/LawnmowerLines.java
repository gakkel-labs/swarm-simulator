package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import java.util.ArrayList;
import java.util.List;

/**
 * The parallel lines of the lawnmower over a search area, and the block of neighboring lines of
 * each drone (#156, ADR-0017). The lines go from south to north, so each one is only its distance
 * from the west side.
 *
 * <p>A value object: every drone computes the same lines from the same mission, with no message.
 *
 * @param eastMeters the lines, from west to east
 * @param droneCount how many drones share them
 */
record LawnmowerLines(List<Double> eastMeters, int droneCount) {

    LawnmowerLines {
        eastMeters = List.copyOf(eastMeters);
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
        double widthEast = searchArea.widthEastMeters();
        double widestPairWidth = spacing.withinPairMeters() + spacing.betweenPairsMeters();
        int pairCount = (int) Math.max(Math.ceil(widthEast / widestPairWidth),
                Math.ceil(droneCount / 2.0));
        double pairWidth = widthEast / pairCount;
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
        return eastMeters.subList(firstLineOf(launchIndex), firstLineOf(launchIndex + 1));
    }

    private int firstLineOf(int launchIndex) {
        return (int) ((long) launchIndex * eastMeters.size() / droneCount);
    }
}
