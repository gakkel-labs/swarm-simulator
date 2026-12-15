package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

/**
 * How a drone goes in a direction at its cruise speed: the same for the lawnmowers (#156, #233)
 * and the ant colony (#157).
 */
final class CruiseSteering {

    private CruiseSteering() {
    }

    /** The steering force that takes the drone of {@code knowledge} towards {@code direction}. */
    static Vector3D towards(Vector3D direction, DroneKnowledge knowledge) {
        Vector3D velocity = knowledge.estimatedMotion().velocity();
        return withoutGoingBackwards(direction, velocity)
                .scale(knowledge.identity().movement().cruiseSpeedMetersPerSecond())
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
