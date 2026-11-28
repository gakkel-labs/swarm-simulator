package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

/**
 * The technical values of one drone carrier model (the "drone carrier sheet", ADR-0014): the
 * ship or surface drone that carries the swarm, drops it in the search area and takes it back.
 *
 * <p>It is not a {@link DroneSpecification}: a drone carrier has no search sensor and does not
 * dive. How long one drone takes to launch or to recover belongs to the drone model
 * ({@link LaunchAndRecovery}); the drone carrier says how many drones it holds and how many it
 * can handle at the same time.
 *
 * <p>A value object: no id, never changes. The drone carriers are kept in the
 * {@link DroneCatalog}, with the drones.
 *
 * @param model            the name of the drone carrier model, unique in the catalog
 * @param capacity         how many drones it carries
 * @param launchStations   how many drones it can launch at the same time (ramps, tubes, cranes)
 * @param recoveryStations how many drones it can recover at the same time; independent of the
 *                         launch stations
 */
public record DroneCarrierSpecification(String model, int capacity, int launchStations,
                                        int recoveryStations) {

    public DroneCarrierSpecification {
        Objects.requireNonNull(model, "model");
        if (model.isBlank()) {
            throw new IllegalArgumentException("drone carrier model must not be blank");
        }
        requireAtLeastOne("capacity", capacity);
        requireAtLeastOne("launchStations", launchStations);
        requireAtLeastOne("recoveryStations", recoveryStations);
    }

    private static void requireAtLeastOne(String name, int value) {
        if (value < 1) {
            throw new IllegalArgumentException(name + " must be >= 1, got " + value);
        }
    }
}
