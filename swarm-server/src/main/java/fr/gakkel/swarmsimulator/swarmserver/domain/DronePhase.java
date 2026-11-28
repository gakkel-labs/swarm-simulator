package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * Where a drone is in its dive (ADR-0014). A drone goes through the phases in this order only:
 * on board, diving, searching, ascending, at the surface. A drone may skip the search and go
 * straight from diving to ascending when it has to come back up early.
 */
public enum DronePhase {
    /** On the drone carrier, not launched yet: not in the water, so not at risk. */
    ON_BOARD,
    /** Going down straight under the drop point, to its working depth. */
    DIVING,
    /** At its working depth: the search pattern moves it and its search sensor works. */
    SEARCHING,
    /** Coming straight up to the surface. */
    ASCENDING,
    /** At the surface, out of the water for the simulation: the drone carrier recovers it. */
    AT_SURFACE
}
