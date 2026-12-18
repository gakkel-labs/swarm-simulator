package fr.gakkel.swarmsimulator.swarmserver.simulation;

import java.util.Objects;
import java.util.OptionalDouble;

/**
 * How the swarm behaved during one run (#195): how close the drones flew, how often two of them
 * came too close, how far they spread and how much seabed they searched twice. It explains the score (#82), it never changes it.
 * Only the drones that search count: not the ones lost, diving, coming up or at the surface.
 *
 * <p>A value object: no id, never changes. Two behaviours with the same values are the same.
 *
 * @param meanNeighbourDistanceMeters the mean over the samples of the distance from each drone to
 *                                    its closest other drone, or empty if no sample had two drones
 * @param nearCollisions              how many times two drones came closer than the safe distance
 * @param droneHours                  the hours of search of every drone counted together
 * @param meanSpreadMeters            the mean over the samples of the spread around the centre of
 *                                    the swarm, or empty if no sample had two drones
 * @param overlapPercent              the share of the searched seabed that was searched more than
 *                                    once, from 0 to 100, on the coverage grid of #133
 */
public record SwarmBehaviour(OptionalDouble meanNeighbourDistanceMeters, int nearCollisions,
                             double droneHours, OptionalDouble meanSpreadMeters,
                             double overlapPercent) {

    public SwarmBehaviour {
        Objects.requireNonNull(meanNeighbourDistanceMeters, "meanNeighbourDistanceMeters");
        Objects.requireNonNull(meanSpreadMeters, "meanSpreadMeters");
        if (nearCollisions < 0) {
            throw new IllegalArgumentException(
                    "near-collisions must be >= 0, got " + nearCollisions);
        }
        // "!(x >= 0)" also rejects NaN, which fails every comparison.
        if (!(droneHours >= 0)) {
            throw new IllegalArgumentException("drone hours must be >= 0, got " + droneHours);
        }
        if (!(overlapPercent >= 0) || overlapPercent > 100) {
            throw new IllegalArgumentException(
                    "overlap must be from 0 to 100 %, got " + overlapPercent);
        }
    }

    /**
     * The near-collisions for each hour of search of one drone, to compare swarms of different
     * sizes and durations, or empty if no drone searched.
     */
    public OptionalDouble nearCollisionsPerDroneHour() {
        return droneHours > 0
                ? OptionalDouble.of(nearCollisions / droneHours)
                : OptionalDouble.empty();
    }
}
