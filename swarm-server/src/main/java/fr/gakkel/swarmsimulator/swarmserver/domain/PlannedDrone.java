package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * What the drone carrier plans for one drone, before the run starts (ADR-0014): when it is
 * launched, and its turn to be recovered. Everything else (when it reaches the seabed, when it
 * really comes back up) is simulated.
 *
 * <p>A value object: no id, never changes. Times are in seconds of simulation time since the
 * start of the mission.
 *
 * @param launchIndex        the place of the drone in the launch order, from 0
 * @param specification      the drone model
 * @param inWaterAtSeconds   when it is free in the water, at the drop point
 * @param recoverySlot       the turn that the drone carrier keeps to recover it
 * @param workingDepthMeters the depth where it searches: the seabed less its working altitude
 *                           (flat seabed in Step 2)
 */
public record PlannedDrone(int launchIndex, DroneSpecification specification,
                           double inWaterAtSeconds, RecoverySlot recoverySlot,
                           double workingDepthMeters) {

    public PlannedDrone {
        if (launchIndex < 0) {
            throw new IllegalArgumentException("launch index must be >= 0, got " + launchIndex);
        }
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(recoverySlot, "recoverySlot");
    }

    /** When the drone carrier starts to launch it. */
    public double launchStartSeconds() {
        return inWaterAtSeconds - seconds(specification.launchAndRecovery().launchTime());
    }

    /**
     * The latest time it can be back at the surface: early enough for its turn to be recovered,
     * and to keep its energy reserve.
     */
    public double mustBeAtSurfaceBySeconds() {
        double energyLimitSeconds = inWaterAtSeconds + seconds(specification.usableEndurance());
        return Math.min(recoverySlot.latestStartSeconds(), energyLimitSeconds);
    }

    /** How long the drone takes to go down from the surface to its working depth. */
    public double diveSeconds() {
        return workingDepthMeters / specification.movement().diveSpeedMetersPerSecond();
    }

    /** How long the drone takes to come back up from its working depth to the surface. */
    public double ascentSeconds() {
        return workingDepthMeters / specification.movement().ascentSpeedMetersPerSecond();
    }

    /** When the drone reaches its working depth and starts to search. */
    public double searchStartSeconds() {
        return inWaterAtSeconds + diveSeconds();
    }

    /** The latest time it can leave its working depth and still be at the surface in time. */
    public double latestAscentStartSeconds() {
        return mustBeAtSurfaceBySeconds() - ascentSeconds();
    }

    /** True when there is some time left to search between the dive and the last ascent. */
    public boolean canSearch() {
        return latestAscentStartSeconds() > searchStartSeconds();
    }

    private static double seconds(Duration duration) {
        return duration.toMillis() / 1000.0;
    }
}
