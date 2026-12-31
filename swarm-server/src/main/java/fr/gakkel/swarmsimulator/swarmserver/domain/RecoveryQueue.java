package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * How the drone carrier takes the drones back on board (ADR-0014, ADR-0029): each drone is
 * recovered on the station that the {@link DropAndRecoveryPlan} keeps for it, as soon as it is at
 * the surface and this station is free, for its own recovery time. On each station, the first
 * drone at the surface is the first recovered; two drones at the surface at the same time are
 * recovered in their launch order.
 *
 * <p>When every drone is at the surface in time for the plan, the last recovery ends within the
 * limit time of the mission, even if some drones are lost. A single queue for all the stations
 * does not keep this promise when the recovery times are different (#219).
 *
 * <p>A pure function: the same surfacings always give the same end. The recovery is not
 * simulated step by step: only its end counts for the mission.
 */
public final class RecoveryQueue {

    /**
     * A drone back at the surface, waiting for the drone carrier.
     *
     * @param launchIndex     the place of the drone in the launch order, for ties
     * @param recoveryStation the station that the plan keeps for it, from 0
     * @param atSeconds       when it reached the surface, in seconds of simulation time
     * @param recoveryTime    how long the drone carrier takes to take it back on board
     */
    public record Surfacing(int launchIndex, int recoveryStation, double atSeconds,
                            Duration recoveryTime) {

        public Surfacing {
            if (recoveryStation < 0) {
                throw new IllegalArgumentException(
                        "recovery station must be >= 0, got " + recoveryStation);
            }
            Objects.requireNonNull(recoveryTime, "recoveryTime");
        }
    }

    private RecoveryQueue() {}

    /** When the last drone is back on board, or empty when no drone came back to the surface. */
    public static OptionalDouble endOfLastRecovery(List<Surfacing> surfacings) {
        if (surfacings.isEmpty()) {
            return OptionalDouble.empty();
        }
        List<Surfacing> inRecoveryOrder = surfacings.stream()
                .sorted(Comparator.comparingDouble(Surfacing::atSeconds)
                        .thenComparingInt(Surfacing::launchIndex))
                .toList();
        Map<Integer, Double> stationFreeAt = new HashMap<>();
        double lastEnd = 0;
        for (Surfacing surfacing : inRecoveryOrder) {
            double start = Math.max(surfacing.atSeconds(),
                    stationFreeAt.getOrDefault(surfacing.recoveryStation(), 0.0));
            double end = start + surfacing.recoveryTime().toMillis() / 1000.0;
            stationFreeAt.put(surfacing.recoveryStation(), end);
            lastEnd = Math.max(lastEnd, end);
        }
        return OptionalDouble.of(lastEnd);
    }
}
