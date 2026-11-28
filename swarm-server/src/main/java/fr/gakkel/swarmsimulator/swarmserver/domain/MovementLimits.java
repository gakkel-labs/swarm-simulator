package fr.gakkel.swarmsimulator.swarmserver.domain;

import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requirePositive;

/**
 * How a drone can move (ADR-0011, ADR-0014). Part of its {@link DroneSpecification}.
 *
 * <p>The dive and the ascent have their own speeds: a deep-water drone often dives faster or
 * slower than it comes back up (Autosub6000: about 1.0 m/s down, 1.5 m/s up, ADR-0014).
 *
 * @param cruiseSpeedMetersPerSecond  the speed of the drone while it searches, also its top speed
 * @param maxTurnRateDegreesPerSecond how fast it can turn
 * @param diveSpeedMetersPerSecond    how fast it goes down, from the surface to its working
 *                                    altitude
 * @param ascentSpeedMetersPerSecond  how fast it comes back up to the surface
 * @param workingAltitudeMeters       the height above the seabed where its search sensor works
 * @param maxDepthMeters              the deepest it can go
 */
public record MovementLimits(
        double cruiseSpeedMetersPerSecond,
        double maxTurnRateDegreesPerSecond,
        double diveSpeedMetersPerSecond,
        double ascentSpeedMetersPerSecond,
        double workingAltitudeMeters,
        double maxDepthMeters) {

    public MovementLimits {
        requirePositive("cruiseSpeedMetersPerSecond", cruiseSpeedMetersPerSecond);
        requirePositive("maxTurnRateDegreesPerSecond", maxTurnRateDegreesPerSecond);
        requirePositive("diveSpeedMetersPerSecond", diveSpeedMetersPerSecond);
        requirePositive("ascentSpeedMetersPerSecond", ascentSpeedMetersPerSecond);
        requirePositive("workingAltitudeMeters", workingAltitudeMeters);
        requirePositive("maxDepthMeters", maxDepthMeters);
    }
}
