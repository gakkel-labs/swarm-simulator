package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;

/**
 * What the optimizer tells while it runs, to show its progress (#231). Each method does
 * nothing by default: implement only the ones you need.
 */
public interface OptimizerProgress {

    /** Before the simulations of a fleet; {@code fleetNumber} counts from 1. */
    default void fleetStarted(int fleetNumber, int fleetCount, FleetConfiguration fleet) {
    }

    /**
     * Each time a simulation ends, with the number ended so far for all the fleets. Called from
     * the simulation threads: keep it short.
     */
    default void simulationsDone(int doneSoFar, int simulationCount) {
    }

    /** After the simulations of a fleet, in the order the fleets are tried. */
    default void fleetRated(int fleetNumber, RatedFleet rated) {
    }
}
