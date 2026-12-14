package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;

/**
 * The ascent decision of Step 2 (ADR-0014): a drone comes back up just in time to be at the
 * surface by the latest time of the plan of the drone carrier. That time already keeps the
 * energy reserve, with a battery that drains at a constant rate.
 *
 * <p>The time to come up is computed from the depth where the drone is now, so a drone still
 * diving can wait longer than a drone at its working depth. It is rounded up to whole steps,
 * because the engine moves the drone step by step: the drone is never late by a part of a step.
 */
public final class PlannedAscent implements AscentDecision {

    private static final double WHOLE_STEP_TOLERANCE = 1e-9;

    @Override
    public boolean mustAscendNow(PlannedDrone drone, double depthMeters, double nowSeconds,
                                 double stepSeconds) {
        MovementLimits movement = drone.specification().movement();
        // If it waits one more step, a diving drone goes on down meanwhile and then needs longer
        // to come back. A searching drone is already at its working depth and stays there.
        double depthAfterStepMeters = Math.min(
                depthMeters + movement.diveSpeedMetersPerSecond() * stepSeconds,
                drone.workingDepthMeters());
        double ascentSeconds = depthAfterStepMeters / movement.ascentSpeedMetersPerSecond();
        // The tiny margin keeps 100.000000001 steps (a rounding error) from becoming 101.
        double ascentInWholeSteps =
                Math.ceil(ascentSeconds / stepSeconds - WHOLE_STEP_TOLERANCE) * stepSeconds;
        return nowSeconds + stepSeconds + ascentInWholeSteps > drone.mustBeAtSurfaceBySeconds();
    }
}
