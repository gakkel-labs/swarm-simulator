package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;

import java.util.List;

/**
 * Where the optimizer gets the fleets it compares (#83). The optimizer does not know where they
 * come from: today they are built from the drone catalog ({@link CatalogFleets}), later they will
 * be read from the database (Step 3), like the catalog behind its repository.
 */
public interface FleetsToTry {

    /** The fleets to compare, in a fixed order: the same order gives the same proposals. */
    List<FleetConfiguration> fleets();
}
