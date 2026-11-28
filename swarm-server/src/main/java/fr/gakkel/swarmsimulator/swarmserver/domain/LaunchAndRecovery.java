package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * How long the drone carrier takes to put one drone in the water and to take it back on board
 * (ADR-0014). Part of the {@link DroneSpecification}: a small drone is quicker to handle than a
 * two-tonne torpedo lifted by a crane, so the times belong to the drone model.
 *
 * <p>A value object: no id, never changes.
 *
 * @param launchTime   from the start of the launch until the drone is free in the water
 * @param recoveryTime from the moment the drone is at the surface until it is back on board
 */
public record LaunchAndRecovery(Duration launchTime, Duration recoveryTime) {

    public LaunchAndRecovery {
        requirePositive(launchTime, "launch time");
        requirePositive(recoveryTime, "recovery time");
    }

    private static void requirePositive(Duration duration, String name) {
        Objects.requireNonNull(duration, name);
        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive, got " + duration);
        }
    }
}
