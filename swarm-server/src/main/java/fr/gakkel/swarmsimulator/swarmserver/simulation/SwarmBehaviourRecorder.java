package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * Measures the swarm behaviour of one run (#195), from samples of the drones taken at a fixed
 * interval of simulation time, not at every step, so the scoring stays fast. Nothing random: the
 * same run always gives the same values (ADR-0010).
 *
 * <p>The interval is at most {@link #MAX_SAMPLE_INTERVAL_SECONDS}, and short enough that two
 * drones flying head on at their cruise speed cannot cross the safe distance between two samples.
 * A sample cannot come more often than a step of the engine: a safe distance shorter than what
 * two drones close in one step can still miss a near-collision.
 *
 * <p>It changes during the run and belongs to one simulation: never share it between two runs.
 */
final class SwarmBehaviourRecorder {

    /**
     * The longest time between two samples. Two drones at 1.5 m/s flying head on close 6 m in
     * 2 s, less than the default safe distance of 10 m.
     */
    static final double MAX_SAMPLE_INTERVAL_SECONDS = 2.0;

    private static final double SECONDS_PER_HOUR = 3600.0;
    // Steps of 1/30 s never add up to a round number of seconds as doubles.
    private static final double TIME_TOLERANCE_SECONDS = 1e-9;

    private final double safeDistanceMeters;
    private final NearCollisionCounter nearCollisions;
    // NaN until the first call: the interval depends on the drones.
    private double nextSampleAtSeconds = Double.NaN;
    private double lastSampleAtSeconds = 0;
    private double droneSeconds = 0;
    private double neighbourDistanceSum = 0;
    private double spreadSum = 0;
    private int swarmSampleCount = 0;

    /**
     * @param safeDistanceMeters two drones closer than this are a near-collision
     * @throws IllegalArgumentException if it is not a finite distance above 0
     */
    SwarmBehaviourRecorder(double safeDistanceMeters) {
        this.nearCollisions = new NearCollisionCounter(safeDistanceMeters);
        this.safeDistanceMeters = safeDistanceMeters;
    }

    /**
     * Takes a sample of {@code drones} if the sample interval is over at {@code nowSeconds}.
     * Give only the drones that count: the ones that search, in the sorted order of the world.
     */
    void observe(double nowSeconds, List<Agent> drones) {
        Objects.requireNonNull(drones, "drones");
        if (Double.isNaN(nextSampleAtSeconds)) {
            nextSampleAtSeconds = sampleIntervalFor(drones);
        }
        if (nowSeconds < nextSampleAtSeconds - TIME_TOLERANCE_SECONDS) {
            return;
        }
        // Each drone of the sample stands for the time since the last one: right even when a
        // step is longer than the sample interval.
        droneSeconds += drones.size() * (nowSeconds - lastSampleAtSeconds);
        lastSampleAtSeconds = nowSeconds;
        nextSampleAtSeconds = nowSeconds + sampleIntervalFor(drones);
        Map<UUID, Vector3D> positions = new LinkedHashMap<>();
        for (Agent drone : drones) {
            positions.put(drone.id(), drone.position());
        }
        nearCollisions.record(positions);
        // One drone alone is no swarm: no neighbour, and a spread of 0 would only mean that.
        SwarmSample sample = SwarmSample.of(List.copyOf(positions.values()));
        if (sample.droneCount() >= 2) {
            neighbourDistanceSum += sample.meanNeighbourDistanceMeters().getAsDouble();
            spreadSum += sample.spreadMeters().getAsDouble();
            swarmSampleCount++;
        }
    }

    // Two drones head on close at twice the fastest cruise speed: half the safe distance at most
    // between two samples.
    private double sampleIntervalFor(List<Agent> drones) {
        double fastestMetersPerSecond = drones.stream()
                .mapToDouble(drone -> drone.specification().movement()
                        .cruiseSpeedMetersPerSecond())
                .max().orElse(0);
        if (fastestMetersPerSecond <= 0) {
            return MAX_SAMPLE_INTERVAL_SECONDS;
        }
        return Math.min(MAX_SAMPLE_INTERVAL_SECONDS,
                safeDistanceMeters / (2 * fastestMetersPerSecond));
    }

    /**
     * The swarm behaviour measured so far, with the overlap of the coverage grid (#133), which
     * the coverage knows, not the samples.
     */
    SwarmBehaviour behaviour(double overlapPercent) {
        return new SwarmBehaviour(meanOfSamples(neighbourDistanceSum), nearCollisions.count(),
                droneSeconds / SECONDS_PER_HOUR, meanOfSamples(spreadSum),
                overlapPercent);
    }

    private OptionalDouble meanOfSamples(double sum) {
        return swarmSampleCount == 0
                ? OptionalDouble.empty()
                : OptionalDouble.of(sum / swarmSampleCount);
    }
}
