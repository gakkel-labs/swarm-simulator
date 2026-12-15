package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.Optional;


/**
 * The way the drones move to cover the search area (Boids, lawnmower, ant colony...). It is a
 * setting of the fleet configuration, so several patterns can be compared on the same mission.
 *
 * <p>A search pattern only says where a drone wants to go. The speed limit, the obstacles and
 * the walls are applied after it by the simulation, the same way for every pattern.
 */
public interface SearchPattern {

    /**
     * The steering force of a drone, from what it knows at the start of the step, and nothing
     * else: never the wreck or the simulated world (#216). The simulation asks every drone before
     * any of them moves.
     */
    Vector3D steer(DroneKnowledge knowledge);

    /**
     * What the drone {@code identity} tells the others now (#233), or empty when this pattern
     * sends nothing. The engine asks every drone before any of them steers, so the messages heard
     * at a step are the ones sent after the steer of the step before.
     */
    default Optional<DroneMessage> messageOf(DroneIdentity identity) {
        return Optional.empty();
    }
}
