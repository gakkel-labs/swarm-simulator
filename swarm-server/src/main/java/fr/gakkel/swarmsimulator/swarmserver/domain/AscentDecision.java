package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * Decides when a drone in the water must start to come back up (ADR-0014). The engine asks it
 * at every step, for every drone that dives or searches.
 *
 * <p>A port, like {@link DroneCatalogRepository}: Step 2 uses {@link PlannedAscent} (the plan of
 * the drone carrier and a constant energy drain). A real energy use (#197) or a real seabed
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
