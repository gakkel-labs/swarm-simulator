package fr.gakkel.swarmsimulator.swarmserver.domain;

import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requireNotNegative;

/**
 * What a fleet used during one mission (#133): it tells apart two fleets with the same score. The
 * energy comes with a realistic energy use (#197): while the battery drains at a constant rate, it
 * says the same thing as the hours in the water.
 *
 * <p>A value object: no id, never changes. "10 drones, 85 hours" equals "10 drones, 85 hours".
 *
 * @param dronesLaunched how many drones the drone carrier put in the water
 * @param hoursInWater   the hours in the water of all these drones together, each one from its
 *                       launch until it is back at the surface, or lost
 */
public record ResourcesUsed(int dronesLaunched, double hoursInWater) {

    public ResourcesUsed {
        if (dronesLaunched < 0) {
            throw new IllegalArgumentException(
                    "drones launched must be >= 0, got " + dronesLaunched);
        }
        requireNotNegative("hoursInWater", hoursInWater);
    }
}
