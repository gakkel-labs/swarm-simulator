package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

/**
 * What the drone carrier plans for one drone, before the run starts (ADR-0014): when it is
 * launched, when it must be back at the surface at the latest, and which recovery station takes it
 * back on board. Everything else (when it
 * reaches the seabed, when it really comes back up) is simulated.
 *
 * <p>A value object: no id, never changes. Times are in seconds of simulation time since the
 * start of the mission.
 *
 * @param launchIndex              the place of the drone in the launch order, from 0
 * @param specification            the drone model
 * @param launchStartSeconds       when the drone carrier starts to launch it
 * @param inWaterAtSeconds         when it is free in the water, at the drop point
 * @param recoveryStation          the recovery station kept for it on the drone carrier, from 0
 * @param mustBeAtSurfaceBySeconds the latest time it can be back at the surface: early enough
 *                                 to keep its energy reserve, and to fit every recovery in the
 *                                 limit time of the mission
 * @param workingDepthMeters       the depth where it searches: the seabed less its working
 *                                 altitude (flat seabed in Step 2)
 */
public record PlannedDrone(int launchIndex, DroneSpecification specification,
                           double launchStartSeconds, double inWaterAtSeconds,
                           int recoveryStation, double mustBeAtSurfaceBySeconds,
                           double workingDepthMeters) {

    public PlannedDrone {
        if (launchIndex < 0) {
            throw new IllegalArgumentException("launch index must be >= 0, got " + launchIndex);
        }
        Objects.requireNonNull(specification, "specification");
        if (recoveryStation < 0) {
            throw new IllegalArgumentException(
                    "recovery station must be >= 0, got " + recoveryStation);
        }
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
        return mustBeAtSurfaceBySeconds - ascentSeconds();
    }

    /** True when there is some time left to search between the dive and the last ascent. */
    public boolean canSearch() {
        return latestAscentStartSeconds() > searchStartSeconds();
    }
}
