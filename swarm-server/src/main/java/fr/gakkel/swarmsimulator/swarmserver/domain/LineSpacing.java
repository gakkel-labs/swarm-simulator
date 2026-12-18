package fr.gakkel.swarmsimulator.swarmserver.domain;

import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requirePositive;

import java.util.Optional;

/**
 * The distances between the parallel lines of the lawnmower (#156, ADR-0017). The lines come in
 * pairs: a short distance inside a pair, so that each line sees the blind gap under the other
 * one, then a long distance to the next pair, because there is no gap left to fill.
 *
 * <p>A value object: no id, never changes. The same distance twice gives regular lines.
 *
 * @param withinPairMeters   between the two lines of a pair
 * @param betweenPairsMeters between the last line of a pair and the first line of the next one,
 *                           at least {@code withinPairMeters}
 */
public record LineSpacing(double withinPairMeters, double betweenPairsMeters) {

    private static final double MAX_HALF_FAN_DEGREES = 90.0;

    /** The closest lines an operator can ask for: closer makes no sense and fills the memory. */
    public static final double MIN_ASKED_METERS = 1.0;

    public LineSpacing {
        requirePositive("withinPairMeters", withinPairMeters);
        requirePositive("betweenPairsMeters", betweenPairsMeters);
        if (withinPairMeters > betweenPairsMeters) {
            throw new IllegalArgumentException("the lines of a pair (" + withinPairMeters
                    + " m) must not be farther apart than two pairs (" + betweenPairsMeters
                    + " m)");
        }
    }

    /**
     * The rule of a spacing asked for by the operator (#227, #239): empty when the distances are
     * valid, otherwise the wrong value and what is expected.
     */
    public static Optional<String> askedProblem(double withinPairMeters,
                                                double betweenPairsMeters) {
        // "!(x >= 1)" also rejects NaN, which fails every comparison.
        if (!(withinPairMeters >= MIN_ASKED_METERS) || !(betweenPairsMeters >= MIN_ASKED_METERS)
                || Double.isInfinite(betweenPairsMeters)
                || withinPairMeters > betweenPairsMeters) {
            return Optional.of(PlainNumbers.of(withinPairMeters) + " m / "
                    + PlainNumbers.of(betweenPairsMeters) + " m is not valid, expected one"
                    + " distance, or two with the shortest first, each of at least "
                    + PlainNumbers.of(MIN_ASKED_METERS) + " m");
        }
        return Optional.empty();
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

    /**
     * Regular lines that see every point of the seabed twice, as in the search for the AF447
     * wreck: one line every "range minus half the blind gap" (35 m for a range of 50 m and a gap
     * of 2 x 15 m, #227). Each line then sees the gaps under its two neighbours. On a small
     * search area, where there is time to cover it all, seeing the seabed twice can find more
     * than the pairs of {@link #forSensor} (#156). Empty for a sensor whose default lines are
     * already regular: there is no other spacing to try.
     */
    public static Optional<LineSpacing> seenTwice(SearchSensor sensor) {
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan -> Optional.of(regular(
                            sideScan.rangePerSideMeters() - sideScan.nadirHalfWidthMeters()))
                    // A wide blind gap already gives these regular lines in forSensor.
                    .filter(spacing -> !spacing.equals(forSensor(sensor)));
            case SearchSensor.ForwardImagingSonar forward -> Optional.empty();
        };
    }

    /** The smallest of each distance, so the lines suit the drones of both spacings. */
    LineSpacing closest(LineSpacing other) {
        return new LineSpacing(Math.min(withinPairMeters, other.withinPairMeters),
                Math.min(betweenPairsMeters, other.betweenPairsMeters));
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

    // How wide the fan is at the end of its full chance, where it is the widest. SeenBand uses it
    // too (#157).
    static double fullChanceWidth(SearchSensor.ForwardImagingSonar sonar) {
        double halfFanDegrees = Math.min(sonar.fieldOfViewDegrees() / 2, MAX_HALF_FAN_DEGREES);
        return 2 * sonar.detectionCurve().fullProbabilityUntilMeters()
                * StrictMath.sin(Math.toRadians(halfFanDegrees));
    }
}
