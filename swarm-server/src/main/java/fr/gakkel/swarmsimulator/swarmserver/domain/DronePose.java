package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

/**
 * Where a drone is and which way it points, at one moment. The heading is measured on the
 * horizontal plane from East toward North (ADR-0007): its direction is (cos h, 0, sin h). It is
 * the true heading the engine keeps for the drone, even when the drone does not move (#179).
 *
 * @param position       the drone's position
 * @param headingRadians the drone's heading
 */
public record DronePose(Vector3D position, double headingRadians) {

    public DronePose {
        Objects.requireNonNull(position, "position");
    }

    /** The horizontal unit vector the drone points to. */
    public Vector3D headingDirection() {
        return new Vector3D(StrictMath.cos(headingRadians), 0, StrictMath.sin(headingRadians));
    }

    /** The horizontal unit vector to the left of the heading (a quarter turn toward North). */
    public Vector3D leftDirection() {
        return new Vector3D(-StrictMath.sin(headingRadians), 0, StrictMath.cos(headingRadians));
    }
}
