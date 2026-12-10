package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

/**
 * Where a drone is and which way it points, at one moment. The heading is measured on the
 * horizontal plane from East toward North (ADR-0007): its direction is (cos h, 0, sin h).
 *
 * @param position       the drone's position
 * @param headingRadians the drone's heading
 */
public record DronePose(Vector3D position, double headingRadians) {

    public DronePose {
        Objects.requireNonNull(position, "position");
    }

    /**
     * The pose of a drone that points where it goes: the heading of its horizontal velocity. A
     * drone with no horizontal speed (diving, or stopped) gets a heading of 0, East: it points
     * nowhere in particular. In the search phase a drone always moves at its cruise speed.
     */
    public static DronePose of(Vector3D position, Vector3D velocity) {
        return new DronePose(position, Math.atan2(velocity.z(), velocity.x()));
    }

    /** The horizontal unit vector the drone points to. */
    public Vector3D headingDirection() {
        return new Vector3D(Math.cos(headingRadians), 0, Math.sin(headingRadians));
    }

    /** The horizontal unit vector to the left of the heading (a quarter turn toward North). */
    public Vector3D leftDirection() {
        return new Vector3D(-Math.sin(headingRadians), 0, Math.cos(headingRadians));
    }
}
