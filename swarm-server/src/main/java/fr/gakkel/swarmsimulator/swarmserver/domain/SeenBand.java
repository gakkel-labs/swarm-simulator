package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * The band of seabed a search sensor sees on each side of the track of a drone, where its chance
 * of detection is full (#157). A side-scan sonar sees nothing right under the drone, so its band
 * starts after that gap; a forward imaging sonar sees from under the drone.
 *
 * <p>A value object: no id, never changes.
 *
 * @param innerMeters the distance from the track where the band starts, 0 for no gap
 * @param outerMeters the distance from the track where the band stops
 */
public record SeenBand(double innerMeters, double outerMeters) {

    public SeenBand {
        // "!(x >= 0)" also refuses NaN, which fails every comparison.
        if (!(innerMeters >= 0) || !(innerMeters < outerMeters)
                || !Double.isFinite(outerMeters)) {
            throw new IllegalArgumentException("the inner side of a seen band must be >= 0 and"
                    + " before its outer side, got " + innerMeters + " and " + outerMeters);
        }
    }

    /** The band where {@code sensor} has its full chance of detection. */
    public static SeenBand forSensor(SearchSensor sensor) {
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan -> new SeenBand(
                    sideScan.nadirHalfWidthMeters(),
                    sideScan.detectionCurve().fullProbabilityUntilMeters());
            case SearchSensor.ForwardImagingSonar forward ->
                    new SeenBand(0, LineSpacing.fullChanceWidth(forward) / 2);
        };
    }

    public double widthMeters() {
        return outerMeters - innerMeters;
    }

    /**
     * The part of the two bands that both sensors see, for a fleet that mixes drone models.
     *
     * @throws IllegalArgumentException when the two bands have no common part
     */
    public SeenBand closest(SeenBand other) {
        double inner = Math.max(innerMeters, other.innerMeters);
        double outer = Math.min(outerMeters, other.outerMeters);
        if (inner >= outer) {
            throw new IllegalArgumentException("the bands " + this + " and " + other
                    + " have no common part: these drone models cannot search together in an ant"
                    + " colony");
        }
        return new SeenBand(inner, outer);
    }
}
