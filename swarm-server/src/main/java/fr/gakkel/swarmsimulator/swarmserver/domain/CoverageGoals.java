package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * The two coverages the operator sets for a mission, in percent of the search area (#133, #217).
 * From the threshold on, a mission with no wreck is a success. The drones then go on searching
 * until the stop coverage, while there is time: the wreck may lie in what is left, or the first
 * pass may have missed it.
 *
 * <p>A value object: the two values only make sense together. A search that stops below the
 * threshold could never show that the wreck is not here.
 *
 * @param thresholdPercent the least coverage for a success, above 0 and up to 100
 * @param stopPercent      the coverage where the search stops, from the threshold up to 100
 */
public record CoverageGoals(double thresholdPercent, double stopPercent) {

    /** When the operator sets none: the threshold of the problem sheet, the stop of ADR-0015. */
    public static final CoverageGoals DEFAULT = new CoverageGoals(95.0, 99.0);

    public CoverageGoals {
        requirePercent("coverage threshold", thresholdPercent);
        requirePercent("stop coverage", stopPercent);
        if (stopPercent < thresholdPercent) {
            throw new IllegalArgumentException("stop coverage " + stopPercent
                    + " % is lower than the coverage threshold " + thresholdPercent + " %");
        }
    }

    private static void requirePercent(String name, double percent) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(percent > 0) || percent > 100) {
            throw new IllegalArgumentException(
                    name + " must be above 0 and up to 100 %, got " + percent);
        }
    }
}
