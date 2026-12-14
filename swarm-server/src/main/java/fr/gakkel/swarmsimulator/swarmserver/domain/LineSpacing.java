package fr.gakkel.swarmsimulator.swarmserver.domain;

import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requirePositive;

/**
 * The distances between the parallel lines of the lawnmower (#156, ADR-0017). The lines come in
 * pairs: a short distance inside a pair, so that each line sees the blind gap under the other
 * one, then a long distance to the next pair, because there is no gap left to fill.
 *
 * <p>A value object: no id, never changes. The same distance twice gives regular lines.
 *
 * @param withinPairMeters   between the two lines of a pair
 * @param betweenPairsMeters between the last line of a pair and the first line of the next one
 */
public record LineSpacing(double withinPairMeters, double betweenPairsMeters) {

    private static final double MAX_HALF_FAN_DEGREES = 90.0;

    public LineSpacing {
        requirePositive("withinPairMeters", withinPairMeters);
        requirePositive("betweenPairsMeters", betweenPairsMeters);
    }

    /** Lines that are all at the same distance. */
    public static LineSpacing regular(double meters) {
        return new LineSpacing(meters, meters);
    }

    /**
     * The default spacing for {@code sensor}: as far as possible with no blind gap, and where the
     * chance of one line drops, the next line takes over at its full chance.
     */
    public static LineSpacing forSensor(SearchSensor sensor) {
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan -> forSideScan(sideScan);
            case SearchSensor.ForwardImagingSonar forward -> regular(fullChanceWidth(forward));
        };
    }

    private static LineSpacing forSideScan(SearchSensor.SideScanSonar sonar) {
        double nadirHalfWidth = sonar.nadirHalfWidthMeters();
        double fullChanceUntil = sonar.detectionCurve().fullProbabilityUntilMeters();
        double betweenPairs = sonar.rangePerSideMeters() + fullChanceUntil;
        if (nadirHalfWidth == 0) {
            return regular(betweenPairs);
        }
        // Closer, the gaps of the two lines overlap; farther, the beam of one line no longer
        // reaches the far side of the gap of the other.
        double closest = 2 * nadirHalfWidth;
        double farthest = sonar.rangePerSideMeters() - nadirHalfWidth;
        if (closest > farthest) {
            // One line cannot fill the gap of another: it takes the two lines around it.
            return regular(farthest);
        }
        return new LineSpacing(Math.clamp(fullChanceUntil, closest, farthest), betweenPairs);
    }

    // How wide the fan is at the end of its full chance, where it is the widest.
    private static double fullChanceWidth(SearchSensor.ForwardImagingSonar sonar) {
        double halfFanDegrees = Math.min(sonar.fieldOfViewDegrees() / 2, MAX_HALF_FAN_DEGREES);
        return 2 * sonar.detectionCurve().fullProbabilityUntilMeters()
                * StrictMath.sin(Math.toRadians(halfFanDegrees));
    }
}
