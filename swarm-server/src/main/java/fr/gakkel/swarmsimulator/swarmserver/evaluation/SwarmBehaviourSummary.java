package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SwarmBehaviour;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * How the swarm behaved over every simulation of a scoring (#195): the mean of each value of
 * {@link SwarmBehaviour}. It sits next to the {@link Score}, not inside it: it explains why a
 * fleet configuration scores better, it never changes its score. It is computed the same way for
 * every search pattern, so the lawnmower and the ant colony alone are a baseline for Boids.
 *
 * <p>A value object: no id, never changes.
 *
 * @param runCount                    the simulations that ran (not the fleets that do not fit)
 * @param meanNeighbourDistanceMeters the mean distance from a drone to its closest neighbour
 * @param meanNearCollisions          the mean number of near-collisions in one simulation
 * @param nearCollisionsPerDroneHour  every near-collision divided by every hour of search of one
 *                                    drone: a long run weighs more than a short one
 * @param meanSpreadMeters            the mean spread around the centre of the swarm
 * @param meanOverlapPercent          the mean share of the searched seabed searched more than once
 */
public record SwarmBehaviourSummary(int runCount, OptionalDouble meanNeighbourDistanceMeters,
                                    OptionalDouble meanNearCollisions,
                                    OptionalDouble nearCollisionsPerDroneHour,
                                    OptionalDouble meanSpreadMeters,
                                    OptionalDouble meanOverlapPercent) {

    public SwarmBehaviourSummary {
        if (runCount < 0) {
            throw new IllegalArgumentException("run count must be >= 0, got " + runCount);
        }
        Objects.requireNonNull(meanNeighbourDistanceMeters, "meanNeighbourDistanceMeters");
        Objects.requireNonNull(meanNearCollisions, "meanNearCollisions");
        Objects.requireNonNull(nearCollisionsPerDroneHour, "nearCollisionsPerDroneHour");
        Objects.requireNonNull(meanSpreadMeters, "meanSpreadMeters");
        Objects.requireNonNull(meanOverlapPercent, "meanOverlapPercent");
    }

    /**
     * The summary of the results of every scenario of a scoring.
     *
     * @throws IllegalArgumentException if there is no result
     */
    public static SwarmBehaviourSummary of(List<SimulationResult> results) {
        if (results.isEmpty()) {
            throw new IllegalArgumentException("a swarm behaviour summary needs a simulation");
        }
        List<SwarmBehaviour> behaviours = results.stream()
                .flatMap(result -> result.swarmBehaviour().stream())
                .toList();
        double droneHours = behaviours.stream().mapToDouble(SwarmBehaviour::droneHours).sum();
        long nearCollisions = behaviours.stream().mapToLong(SwarmBehaviour::nearCollisions).sum();
        return new SwarmBehaviourSummary(behaviours.size(),
                behaviours.stream().flatMapToDouble(
                        behaviour -> behaviour.meanNeighbourDistanceMeters().stream()).average(),
                behaviours.stream().mapToInt(SwarmBehaviour::nearCollisions).average(),
                droneHours > 0
                        ? OptionalDouble.of(nearCollisions / droneHours)
                        : OptionalDouble.empty(),
                behaviours.stream().flatMapToDouble(
                        behaviour -> behaviour.meanSpreadMeters().stream()).average(),
                behaviours.stream().mapToDouble(SwarmBehaviour::overlapPercent).average());
    }

    /** One line for the log, next to the line of the score. */
    public String describe() {
        if (runCount == 0) {
            return "no simulation ran";
        }
        return String.format(Locale.ROOT, "%d simulations | closest neighbour %s"
                        + " | near-collisions %s per simulation, %s per drone-hour"
                        + " | spread %s | overlap %s",
                runCount, format(meanNeighbourDistanceMeters, "%.1f m"),
                format(meanNearCollisions, "%.1f"), format(nearCollisionsPerDroneHour, "%.2f"),
                format(meanSpreadMeters, "%.1f m"), format(meanOverlapPercent, "%.1f %%"));
    }

    private static String format(OptionalDouble value, String pattern) {
        return value.isPresent() ? String.format(Locale.ROOT, pattern, value.getAsDouble()) : "-";
    }
}
