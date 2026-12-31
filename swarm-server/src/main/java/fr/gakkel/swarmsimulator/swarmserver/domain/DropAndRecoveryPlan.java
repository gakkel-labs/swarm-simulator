package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The plan of the drone carrier for a mission (ADR-0014): when each drone is launched, when it
 * must be back at the surface at the latest, and which recovery station takes it
 * back on board. Only what the drone carrier decides is planned; the dive, the search and the
 * ascent are simulated.
 *
 * <p>The rules:
 * <ul>
 *   <li>Drones are launched in the order of the fleet, each on the first launch station that is
 *       free, for its own launch time.</li>
 *   <li>The first drone launched is the first recovered. Going back from the limit time, each
 *       drone gets the latest free recovery station: it must be at the surface when that station
 *       starts to recover it, so that every recovery ends before the limit time.</li>
 *   <li>A drone must also be at the surface before its usable endurance is over: the battery
 *       drains at a constant rate from the moment it is in the water (#197 brings a real energy
 *       use).</li>
 * </ul>
 *
 * <p>A plan where a drone has no time left to search, or cannot reach its working depth, is
 * "not possible": {@link #whyNotPossible()} says why. It is a result, not an error, because the
 * optimizer (#83) will try fleets that do not fit.
 */
public final class DropAndRecoveryPlan {

    // The recovery station kept for a drone, and when it must start to recover it at the latest.
    private record RecoverySlot(int station, double latestStartSeconds) {
    }

    private final List<PlannedDrone> drones;
    private final Optional<String> whyNotPossible;

    private DropAndRecoveryPlan(List<PlannedDrone> drones, Optional<String> whyNotPossible) {
        this.drones = List.copyOf(drones);
        this.whyNotPossible = whyNotPossible;
    }

    /**
     * The plan of {@code carrier} for the drones of {@code launchOrder}, on {@code mission}.
     *
     * @param launchOrder the specification of each drone, in the order they are launched
     * @throws IllegalArgumentException if the mission has no limit time, or if the drone carrier
     *                                  cannot carry every drone
     */
    public static DropAndRecoveryPlan of(List<DroneSpecification> launchOrder,
                                         DroneCarrierSpecification carrier, Mission mission) {
        Objects.requireNonNull(launchOrder, "launchOrder");
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(mission, "mission");
        double limitTimeSeconds = mission.limitTime()
                .orElseThrow(() -> new IllegalArgumentException(
                        "a drop and recovery plan needs a mission with a limit time"))
                .toMillis() / 1000.0;
        if (launchOrder.isEmpty()) {
            throw new IllegalArgumentException("a drop and recovery plan needs at least one drone");
        }
        if (launchOrder.size() > carrier.capacity()) {
            throw new IllegalArgumentException("drone carrier '" + carrier.model() + "' carries "
                    + carrier.capacity() + " drones, the fleet has " + launchOrder.size());
        }
        double[] inWaterAt = launchTimes(launchOrder, carrier.launchStations());
        RecoverySlot[] recoverySlots = recoverySlots(launchOrder,
                carrier.recoveryStations(), limitTimeSeconds);
        List<PlannedDrone> drones = new ArrayList<>(launchOrder.size());
        for (int index = 0; index < launchOrder.size(); index++) {
            drones.add(plannedDrone(index, launchOrder.get(index), inWaterAt[index],
                    recoverySlots[index], mission));
        }
        return new DropAndRecoveryPlan(drones, whyNotPossible(drones, mission));
    }

    /** Every drone of the plan, in launch order. */
    public List<PlannedDrone> drones() {
        return drones;
    }

    /** True when every drone can reach its working depth and has some time to search. */
    public boolean isPossible() {
        return whyNotPossible.isEmpty();
    }

    /** Why the plan is not possible, for the operator, or empty when it is possible. */
    public Optional<String> whyNotPossible() {
        return whyNotPossible;
    }

    // A drone must be back at the surface for its recovery slot, and before its energy reserve.
    private static PlannedDrone plannedDrone(int launchIndex, DroneSpecification specification,
                                             double inWaterAtSeconds, RecoverySlot recoverySlot,
                                             Mission mission) {
        double launchStartSeconds =
                inWaterAtSeconds - seconds(specification.launchAndRecovery().launchTime());
        double energyLimitSeconds = inWaterAtSeconds + seconds(specification.usableEndurance());
        double mustBeAtSurfaceBySeconds =
                Math.min(recoverySlot.latestStartSeconds(), energyLimitSeconds);
        double workingDepthMeters =
                mission.seabedDepthMeters() - specification.movement().workingAltitudeMeters();
        return new PlannedDrone(launchIndex, specification, launchStartSeconds, inWaterAtSeconds,
                recoverySlot.station(), mustBeAtSurfaceBySeconds, workingDepthMeters);
    }

    // Each drone takes the launch station that is free first. Returns when each drone is in the
    // water.
    private static double[] launchTimes(List<DroneSpecification> launchOrder, int stations) {
        double[] stationFreeAt = new double[stations];
        double[] inWaterAt = new double[launchOrder.size()];
        for (int index = 0; index < launchOrder.size(); index++) {
            int station = earliest(stationFreeAt);
            double launchSeconds = seconds(launchOrder.get(index).launchAndRecovery().launchTime());
            inWaterAt[index] = stationFreeAt[station] + launchSeconds;
            stationFreeAt[station] = inWaterAt[index];
        }
        return inWaterAt;
    }

    // Going back from the limit time, in the reverse of the recovery order (the launch order):
    // each drone takes the recovery station that stays free the latest.
    private static RecoverySlot[] recoverySlots(List<DroneSpecification> launchOrder,
                                                int stations, double limitTimeSeconds) {
        double[] stationFreeUntil = new double[stations];
        Arrays.fill(stationFreeUntil, limitTimeSeconds);
        RecoverySlot[] slots = new RecoverySlot[launchOrder.size()];
        for (int index = launchOrder.size() - 1; index >= 0; index--) {
            int station = latest(stationFreeUntil);
            double recoverySeconds =
                    seconds(launchOrder.get(index).launchAndRecovery().recoveryTime());
            stationFreeUntil[station] -= recoverySeconds;
            slots[index] = new RecoverySlot(station, stationFreeUntil[station]);
        }
        return slots;
    }

    private static Optional<String> whyNotPossible(List<PlannedDrone> drones, Mission mission) {
        for (PlannedDrone drone : drones) {
            DroneSpecification specification = drone.specification();
            MovementLimits movement = specification.movement();
            String which = "drone " + (drone.launchIndex() + 1) + " of " + drones.size() + " ('"
                    + specification.model() + "')";
            if (drone.workingDepthMeters() <= 0) {
                return Optional.of("the seabed of " + meters(mission.seabedDepthMeters())
                        + " m is not deeper than the working altitude of "
                        + meters(movement.workingAltitudeMeters()) + " m of " + which);
            }
            if (drone.workingDepthMeters() > movement.maxDepthMeters()) {
                return Optional.of("the working depth of " + meters(drone.workingDepthMeters())
                        + " m is deeper than the max depth of "
                        + meters(movement.maxDepthMeters()) + " m of " + which);
            }
            if (!drone.canSearch()) {
                return Optional.of(which + " has no time to search: in the water at "
                        + clock(drone.inWaterAtSeconds()) + ", it must be back at the surface by "
                        + clock(drone.mustBeAtSurfaceBySeconds()) + ", and its dive and ascent"
                        + " take " + clock(drone.diveSeconds() + drone.ascentSeconds()));
            }
        }
        return Optional.empty();
    }

    private static int earliest(double[] times) {
        int best = 0;
        for (int index = 1; index < times.length; index++) {
            if (times[index] < times[best]) {
                best = index;
            }
        }
        return best;
    }

    private static int latest(double[] times) {
        int best = 0;
        for (int index = 1; index < times.length; index++) {
            if (times[index] > times[best]) {
                best = index;
            }
        }
        return best;
    }

    private static double seconds(Duration duration) {
        return duration.toMillis() / 1000.0;
    }

    // "2 h 05 min", or "-1 h 40 min" for a time before the start of the mission. The sign comes
    // from the rounded minutes, so -20 s is written "0 h 00 min", not "-0 h 00 min".
    private static String clock(double seconds) {
        long signedMinutes = Math.round(seconds / 60);
        long minutes = Math.abs(signedMinutes);
        return String.format(Locale.ROOT, "%s%d h %02d min", signedMinutes < 0 ? "-" : "",
                minutes / 60, minutes % 60);
    }

    private static String meters(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
