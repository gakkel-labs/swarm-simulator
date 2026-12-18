package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Where the drones of the swarm stand from each other at one moment of a run (#195). The swarm
 * behaviour of a run is made of these samples, taken at a fixed interval of simulation time.
 *
 * <p>A value object: no id, never changes.
 *
 * @param droneCount                  how many drones the sample counts
 * @param meanNeighbourDistanceMeters the mean distance from each drone to its closest other
 *                                    drone, or empty with fewer than two drones
 * @param spreadMeters                the spread of the drones around the centre of the swarm,
 *                                    the same value as the cohesion spread of the live demo
 *                                    (#23), or empty with no drone
 */
public record SwarmSample(int droneCount, OptionalDouble meanNeighbourDistanceMeters,
                          OptionalDouble spreadMeters) {

    public SwarmSample {
        if (droneCount < 0) {
            throw new IllegalArgumentException("drone count must be >= 0, got " + droneCount);
        }
        Objects.requireNonNull(meanNeighbourDistanceMeters, "meanNeighbourDistanceMeters");
        Objects.requireNonNull(spreadMeters, "spreadMeters");
    }

    /** The sample of the drones at {@code positions}. */
    public static SwarmSample of(List<Vector3D> positions) {
        Objects.requireNonNull(positions, "positions");
        if (positions.isEmpty()) {
            return new SwarmSample(0, OptionalDouble.empty(), OptionalDouble.empty());
        }
        return new SwarmSample(positions.size(), meanNeighbourDistance(positions),
                OptionalDouble.of(spread(positions, centreOf(positions))));
    }

    /** The centre of the swarm: the mean of the positions. */
    static Vector3D centreOf(List<Vector3D> positions) {
        Vector3D sum = Vector3D.ZERO;
        for (Vector3D position : positions) {
            sum = sum.add(position);
        }
        return sum.scale(1.0 / positions.size());
    }

    /**
     * The spread of the positions around {@code centre}: the square root of the mean squared
     * distance (a standard deviation). A drone far away weighs more than with a plain mean.
     */
    static double spread(List<Vector3D> positions, Vector3D centre) {
        double sumOfSquares = 0;
        for (Vector3D position : positions) {
            double distance = position.distanceTo(centre);
            sumOfSquares += distance * distance;
        }
        return Math.sqrt(sumOfSquares / positions.size());
    }

    // Every pair: a swarm has at most a few dozen drones, and a sample is taken every few seconds.
    private static OptionalDouble meanNeighbourDistance(List<Vector3D> positions) {
        if (positions.size() < 2) {
            return OptionalDouble.empty();
        }
        double sum = 0;
        for (int index = 0; index < positions.size(); index++) {
            double closest = Double.POSITIVE_INFINITY;
            for (int other = 0; other < positions.size(); other++) {
                if (other != index) {
                    closest = Math.min(closest,
                            positions.get(index).distanceTo(positions.get(other)));
                }
            }
            sum += closest;
        }
        return OptionalDouble.of(sum / positions.size());
    }
}
