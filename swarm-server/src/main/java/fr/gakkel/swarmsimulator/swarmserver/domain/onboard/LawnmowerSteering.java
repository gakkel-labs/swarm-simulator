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
        Vector3D direction = track.directionFrom(knowledge.estimatedPosition(),
                LOOK_AHEAD_TURN_RADIUSES * knowledge.identity().turnRadiusMeters());
        return CruiseSteering.towards(direction, knowledge);
    }
}
