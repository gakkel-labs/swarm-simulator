package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

/**
 * How a drone follows its {@link LawnmowerTrack}: the same for the lawnmower (#156) and the
 * spread lawnmower (#233).
 */
final class LawnmowerSteering {

    /**
     * How far ahead on its line a drone aims, in turn radiuses: closer, it swings around the
     * line; farther, it is slow to come back to it after a turn.
     */
    private static final double LOOK_AHEAD_TURN_RADIUSES = 2.0;

    private LawnmowerSteering() {
    }

    /** The steering force that keeps the drone of {@code knowledge} on {@code track}. */
    static Vector3D along(LawnmowerTrack track, DroneKnowledge knowledge) {
        DroneIdentity identity = knowledge.identity();
        Vector3D direction = track.directionFrom(knowledge.estimatedPosition(),
                LOOK_AHEAD_TURN_RADIUSES * identity.turnRadiusMeters());
        Vector3D velocity = knowledge.estimatedMotion().velocity();
        return withoutGoingBackwards(direction, velocity)
                .scale(identity.movement().cruiseSpeedMetersPerSecond())
                .subtract(velocity);
    }

    // A drone cannot go backwards: to reach a point behind it, it first turns to the side. A
    // wish straight behind would only cancel its speed, and it would never start to turn.
    private static Vector3D withoutGoingBackwards(Vector3D direction, Vector3D velocity) {
        Vector3D heading = new Vector3D(velocity.x(), 0, velocity.z()).normalize();
        double forwardPart = direction.dot(heading);
        if (forwardPart >= 0) {
            return direction;
        }
        Vector3D side = direction.subtract(heading.scale(forwardPart)).normalize();
        return side.equals(Vector3D.ZERO)
                ? new Vector3D(-heading.z(), 0, heading.x())
                : side;
    }
}
