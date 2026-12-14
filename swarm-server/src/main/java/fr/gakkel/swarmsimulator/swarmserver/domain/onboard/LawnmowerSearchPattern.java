package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The lawnmower: each drone sweeps its own block of parallel lines, back and forth (#156,
 * ADR-0017). Nothing is random. The drones do not talk to each other: when one is lost, nobody
 * takes its lines.
 *
 * <p>It does not avoid obstacles: it is made for the scoring, which has none.
 *
 * <p>The same object steers every drone of a run, so it keeps the memory of each of them, by
 * place in the fleet. A drone never reads the memory of another one.
 */
public final class LawnmowerSearchPattern implements SearchPattern {

    /**
     * How far ahead on its line a drone aims, in turn radiuses: closer, it swings around the
     * line; farther, it is slow to come back to it after a turn.
     */
    private static final double LOOK_AHEAD_TURN_RADIUSES = 2.0;

    private final LineSpacing lineSpacing;
    private final Map<Integer, LawnmowerTrack> trackByLaunchIndex = new HashMap<>();

    public LawnmowerSearchPattern(LineSpacing lineSpacing) {
        this.lineSpacing = Objects.requireNonNull(lineSpacing, "lineSpacing");
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        DroneIdentity identity = knowledge.identity();
        LawnmowerTrack track = trackByLaunchIndex.computeIfAbsent(identity.launchIndex(),
                launchIndex -> startTrack(knowledge));
        Vector3D direction = track.directionFrom(knowledge.estimatedPosition(),
                LOOK_AHEAD_TURN_RADIUSES * identity.turnRadiusMeters());
        Vector3D velocity = knowledge.estimatedMotion().velocity();
        return withoutGoingBackwards(direction, velocity)
                .scale(identity.movement().cruiseSpeedMetersPerSecond())
                .subtract(velocity);
    }

    private LawnmowerTrack startTrack(DroneKnowledge knowledge) {
        DroneIdentity identity = knowledge.identity();
        LawnmowerLines lines = LawnmowerLines.over(knowledge.searchArea(), lineSpacing,
                identity.droneCount());
        return LawnmowerTrack.from(knowledge.estimatedPosition(),
                lines.blockOf(identity.launchIndex()), knowledge.searchArea());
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
