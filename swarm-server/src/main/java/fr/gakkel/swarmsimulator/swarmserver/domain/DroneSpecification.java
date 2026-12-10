package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * The technical values of one drone model (the "drone specification" of the glossary,
 * ADR-0011, ADR-0014). Each part of the engine reads only what it needs.
 *
 * <p>A value object: it has no id and never changes. Two specifications with the same values
 * are the same specification. The specifications are kept in the {@link DroneCatalog}, not in
 * the code.
 *
 * @param model                the name of the drone model, unique in the catalog
 * @param role                 the role of the drone in the fleet
 * @param movement             speeds, turn rate, working altitude and max depth
 * @param endurance            how long the drone can work before its battery is empty
 * @param energyReservePercent the share of the endurance the drone keeps for safety, from 0
 *                             (included) to 100 (excluded): it must reach the surface with it
 * @param launchAndRecovery    how long the drone carrier takes to launch and to recover it
 * @param searchSensor         the sensor that finds the wreck
 * @param navigationSensors    the sensors used to move without hitting anything
 * @param acousticModem        how the drone hears its neighbors
 * @param demoOnly             true for a model made for the live demo only (small search area,
 *                             fast drones): a scoring refuses it, because its score would say
 *                             nothing about a real drone (#204)
 */
public record DroneSpecification(
        String model,
        AgentType role,
        MovementLimits movement,
        Duration endurance,
        double energyReservePercent,
        LaunchAndRecovery launchAndRecovery,
        SearchSensor searchSensor,
        NavigationSensors navigationSensors,
        AcousticModem acousticModem,
        boolean demoOnly) {

    private static final double FULL_BATTERY_PERCENT = 100.0;

    public DroneSpecification {
        Objects.requireNonNull(model, "model");
        if (model.isBlank()) {
            throw new IllegalArgumentException("model must not be blank");
        }
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(movement, "movement");
        Objects.requireNonNull(endurance, "endurance");
        if (endurance.isZero() || endurance.isNegative()) {
            throw new IllegalArgumentException("endurance must be positive, got " + endurance);
        }
        // "!(x >= 0)" also refuses NaN, which fails every comparison.
        if (!(energyReservePercent >= 0) || energyReservePercent >= FULL_BATTERY_PERCENT) {
            throw new IllegalArgumentException("energyReservePercent must be from 0 to less than "
                    + "100, got " + energyReservePercent);
        }
        Objects.requireNonNull(launchAndRecovery, "launchAndRecovery");
        Objects.requireNonNull(searchSensor, "searchSensor");
        Objects.requireNonNull(navigationSensors, "navigationSensors");
        Objects.requireNonNull(acousticModem, "acousticModem");
    }

    /** The speed of the drone while it searches, also its top speed. */
    public double cruiseSpeedMetersPerSecond() {
        return movement.cruiseSpeedMetersPerSecond();
    }

    /**
     * How long the drone can stay in the water, from its launch until it is back at the surface,
     * and still keep its energy reserve: the endurance without the reserve. The battery drains
     * at a constant rate in Step 2 (ADR-0014); a real energy use comes with #197.
     */
    public Duration usableEndurance() {
        long usableMillis = Math.round(
                endurance.toMillis() * (1 - energyReservePercent / FULL_BATTERY_PERCENT));
        return Duration.ofMillis(usableMillis);
    }
}
