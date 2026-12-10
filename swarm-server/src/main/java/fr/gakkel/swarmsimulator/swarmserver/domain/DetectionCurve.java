package fr.gakkel.swarmsimulator.swarmserver.domain;

import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requirePositive;

/**
 * The chance that a search sensor detects the wreck, by distance from the drone (ADR-0011):
 * {@code detectionProbability} from the edge of the nadir (or from the drone, for a sensor with
 * no gap under it) to {@code fullProbabilityUntilMeters}, then a straight drop to 0 at the sensor
 * range. The sensor that holds the curve checks that these distances fit its own range.
 */
public record DetectionCurve(double detectionProbability, double fullProbabilityUntilMeters) {

    public DetectionCurve {
        // 0 is refused too: a sensor that never detects anything is a mistake in the catalog.
        if (!(detectionProbability > 0 && detectionProbability <= 1)) {
            throw new IllegalArgumentException(
                    "detectionProbability must be in (0, 1], got " + detectionProbability);
        }
        requirePositive("fullProbabilityUntilMeters", fullProbabilityUntilMeters);
    }

    /**
     * The chance of detecting something at this distance from the drone.
     *
     * @param distanceMeters the distance on the seabed, from the drone's track
     * @param startMeters    where the curve starts: the nadir edge, or 0 for a sensor with no gap
     * @param rangeMeters    the sensor range, where the chance comes down to 0
     * @return 0 before the start and from the range on, {@code detectionProbability} up to
     *     {@code fullProbabilityUntilMeters}, and a straight drop in between
     */
    public double chanceAt(double distanceMeters, double startMeters, double rangeMeters) {
        if (distanceMeters < startMeters || distanceMeters > rangeMeters) {
            return 0.0;
        }
        if (distanceMeters <= fullProbabilityUntilMeters) {
            return detectionProbability;
        }
        double slopeLengthMeters = rangeMeters - fullProbabilityUntilMeters;
        return detectionProbability * (rangeMeters - distanceMeters) / slopeLengthMeters;
    }
}
