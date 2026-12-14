package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;

/**
 * Decides when a drone in the water must start to come back up (ADR-0014). It is a decision of
 * the drone (#216): the {@link OnboardSoftware} asks it at every step, while the drone dives or
 * searches.
 *
 * <p>A port, like the repository of the drone catalog: Step 2 uses {@link PlannedAscent} (the
 * plan of the drone carrier and a constant energy drain). A real energy use (#197) or a real seabed
 * (#188) bring another implementation, without changing the engine.
 */
public interface AscentDecision {

    /**
     * True when {@code drone} must start its ascent now, at {@code nowSeconds}, from
     * {@code depthMeters} below the surface, because waiting one more step of
     * {@code stepSeconds} would make it late.
     */
    boolean mustAscendNow(PlannedDrone drone, double depthMeters, double nowSeconds,
                          double stepSeconds);
}
