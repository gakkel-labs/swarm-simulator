package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything a drone knows when it decides where to go (#216, ADR-0016). Only what a real drone
 * can know is here: never the wreck, the true coverage or the simulated world.
 *
 * <p>A value object: no id, never changes. The simulation engine fills a new one for each drone
 * at each step.
 *
 * @param identity          which drone it is in the fleet, and how it can move
 * @param estimatedMotion   where the drone thinks it is, and its speed
 * @param otherDrones       the other drones it knows: their place in the fleet, where the drone
 *                          thinks they are and their speed, always in the same order (ADR-0010)
 * @param searchArea        the search area of the mission
 * @param seabedDepthMeters the depth of the flat seabed, from the mission
 * @param obstacles         the obstacles it knows
 * @param threatPosition    what it must flee: only the predator of the live demo (ADR-0012)
 * @param clockSeconds      the time on the clock of the drone, from the start of the run
 * @param messagesHeard     the messages of the other drones heard since the last step (#233):
 *                          what a drone hears, apart from what it sees
 */
public record DroneKnowledge(
        DroneIdentity identity,
        Motion estimatedMotion,
        List<KnownDrone> otherDrones,
        SearchArea searchArea,
        double seabedDepthMeters,
        List<Obstacle> obstacles,
        Optional<Vector3D> threatPosition,
        double clockSeconds,
        List<DroneMessage> messagesHeard) {

    public DroneKnowledge {
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(estimatedMotion, "estimatedMotion");
        otherDrones = List.copyOf(otherDrones);
        Objects.requireNonNull(searchArea, "searchArea");
        obstacles = List.copyOf(obstacles);
        Objects.requireNonNull(threatPosition, "threatPosition");
        // "!(x >= 0)" also refuses NaN, which fails every comparison.
        if (!(clockSeconds >= 0)) {
            throw new IllegalArgumentException("the clock must be >= 0 s, got " + clockSeconds);
        }
        messagesHeard = List.copyOf(messagesHeard);
    }

    public Vector3D estimatedPosition() {
        return estimatedMotion.position();
    }

    /** The other drones at most {@code radius} meters away, in the order of the known drones. */
    public List<KnownDrone> neighborsWithin(double radius) {
        if (radius < 0) {
            throw new IllegalArgumentException("radius must be >= 0, got " + radius);
        }
        // Squared distances: no square root in the loop the Boids run the most.
        double radiusSquared = radius * radius;
        return otherDrones.stream()
                .filter(other -> estimatedPosition().distanceSquaredTo(other.position())
                        <= radiusSquared)
                .toList();
    }
}
