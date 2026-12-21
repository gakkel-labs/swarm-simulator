package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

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

    private final LineSpacing lineSpacing;
    private final Optional<LineDirection> lineDirection;
    private final Map<Integer, LawnmowerTrack> trackByLaunchIndex = new HashMap<>();

    /**
     * The lawnmower with these lines.
     *
     * @param lineDirection the way the lines go, or empty to choose it from the search area and
     *                      the number of drones
     */
    public LawnmowerSearchPattern(LineSpacing lineSpacing, Optional<LineDirection> lineDirection) {
        this.lineSpacing = Objects.requireNonNull(lineSpacing, "lineSpacing");
        this.lineDirection = Objects.requireNonNull(lineDirection, "lineDirection");
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        LawnmowerTrack track = trackByLaunchIndex.computeIfAbsent(
                knowledge.identity().launchIndex(), launchIndex -> startTrack(knowledge));
        return LawnmowerSteering.along(track, knowledge);
    }

    private LawnmowerTrack startTrack(DroneKnowledge knowledge) {
        DroneIdentity identity = knowledge.identity();
        LineDirection direction = lineDirection.orElseGet(() -> LawnmowerLines.fastestDirection(
                knowledge.searchArea(), lineSpacing, identity.droneCount(),
                identity.turnRadiusMeters()));
        LawnmowerLines lines = LawnmowerLines.over(
                direction.swapIfWestEast(knowledge.searchArea()), lineSpacing,
                identity.droneCount());
        return LawnmowerTrack.from(knowledge.estimatedPosition(),
                lines.blockOf(identity.launchIndex()), knowledge.searchArea(), direction);
    }
}
