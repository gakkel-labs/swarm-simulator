package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;
import java.util.Optional;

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

    /** Below this, a horizontal move or speed gives no direction. */
    private static final double NO_HORIZONTAL_MOVE_METERS = 1e-9;

    /**
     * The pose of a drone at the end of a step: it points where it went in the step, or, if it
     * did not move sideways, where its velocity points. A drone that neither moved nor heads
     * anywhere on the horizontal plane (it dives straight down) has no pose: its sensor looks
     * nowhere.
     */
    public static Optional<DronePose> afterStep(Vector3D start, Vector3D end, Vector3D velocity) {
        double moveEast = end.x() - start.x();
        double moveNorth = end.z() - start.z();
        if (Math.hypot(moveEast, moveNorth) > NO_HORIZONTAL_MOVE_METERS) {
            return Optional.of(new DronePose(end, Math.atan2(moveNorth, moveEast)));
        }
        if (Math.hypot(velocity.x(), velocity.z()) > NO_HORIZONTAL_MOVE_METERS) {
            return Optional.of(DronePose.of(end, velocity));
        }
        return Optional.empty();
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
