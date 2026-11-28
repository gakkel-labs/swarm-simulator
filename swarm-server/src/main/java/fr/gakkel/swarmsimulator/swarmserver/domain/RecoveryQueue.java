package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * How the drone carrier takes the drones back on board (ADR-0014): each drone is recovered as
 * soon as it is at the surface and a recovery station is free, for its own recovery time. The
 * first drone at the surface is the first recovered; two drones at the surface at the same time
 * are recovered in their launch order.
 *
 * <p>A pure function: the same surfacings always give the same end. The recovery is not
 * simulated step by step: only its end counts for the mission.
 */
public final class RecoveryQueue {

    /**
     * A drone back at the surface, waiting for the drone carrier.
     *
     * @param launchIndex  the place of the drone in the launch order, for ties
     * @param atSeconds    when it reached the surface, in seconds of simulation time
     * @param recoveryTime how long the drone carrier takes to take it back on board
     */
    public record Surfacing(int launchIndex, double atSeconds, Duration recoveryTime) {

        public Surfacing {
            Objects.requireNonNull(recoveryTime, "recoveryTime");
        }
    }

    private RecoveryQueue() {}

    /**
     * When the last drone is back on board, or empty when no drone came back to the surface.
     *
     * @param recoveryStations how many drones the drone carrier recovers at the same time
     */
    public static OptionalDouble endOfLastRecovery(List<Surfacing> surfacings,
                                                   int recoveryStations) {
        if (recoveryStations < 1) {
            throw new IllegalArgumentException(
                    "recovery stations must be >= 1, got " + recoveryStations);
        }
        if (surfacings.isEmpty()) {
            return OptionalDouble.empty();
        }
        List<Surfacing> inRecoveryOrder = surfacings.stream()
                .sorted(Comparator.comparingDouble(Surfacing::atSeconds)
                        .thenComparingInt(Surfacing::launchIndex))
                .toList();
        double[] stationFreeAt = new double[recoveryStations];
        double lastEnd = 0;
        for (Surfacing surfacing : inRecoveryOrder) {
            int station = 0;
            for (int index = 1; index < recoveryStations; index++) {
                if (stationFreeAt[index] < stationFreeAt[station]) {
                    station = index;
                }
            }
            double start = Math.max(surfacing.atSeconds(), stationFreeAt[station]);
            double end = start + surfacing.recoveryTime().toMillis() / 1000.0;
            stationFreeAt[station] = end;
            lastEnd = Math.max(lastEnd, end);
        }
        return OptionalDouble.of(lastEnd);
    }
}
