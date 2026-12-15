package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The spread lawnmower (#233, ADR-0019): the lines of the lawnmower (#156), but the strip of each
 * drone is not fixed. Each drone tells the middle of its strip to the others, and keeps its
 * distance from its neighbors that are still there ({@link KnownStrips}). When a drone is gone,
 * the drones next to it spread out and sweep its lines too.
 *
 * <p>A drone changes its strip only at the end of a line, never in the middle of one. It sweeps
 * the lines of the lawnmower that are in its strip, so the spacing of the lines stays the same.
 *
 * <p>The same object steers every drone of a run, so it keeps the memory of each of them, by
 * place in the fleet. A drone never reads the memory of another one: it only hears messages.
 */
public final class SpreadLawnmowerSearchPattern implements SearchPattern {

    /** What one drone remembers during its search. */
    private static final class DroneMemory {
        private final KnownStrips strips;
        private final List<Double> allLinesEastMeters;
        private List<Double> ownLines;
        private LawnmowerTrack track;

        private DroneMemory(KnownStrips strips, List<Double> allLinesEastMeters) {
            this.strips = strips;
            this.allLinesEastMeters = allLinesEastMeters;
        }
    }

    private final LineSpacing lineSpacing;
    private final double silenceSeconds;
    private final Map<Integer, DroneMemory> memoryByLaunchIndex = new HashMap<>();

    /**
     * @param silenceBeforeForgetting how long a drone stays silent before its neighbors take its
     *                                place
     */
    public SpreadLawnmowerSearchPattern(LineSpacing lineSpacing, Duration silenceBeforeForgetting) {
        this.lineSpacing = Objects.requireNonNull(lineSpacing, "lineSpacing");
        this.silenceSeconds = silenceBeforeForgetting.toMillis() / 1000.0;
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        DroneMemory memory = memoryByLaunchIndex.computeIfAbsent(
                knowledge.identity().launchIndex(), launchIndex -> startMemory(knowledge));
        memory.strips.hear(knowledge.messagesHeard(), knowledge.clockSeconds());
        List<Double> lines = linesIn(memory.strips.stripAt(knowledge.clockSeconds()),
                memory.allLinesEastMeters, memory.strips.centerEastMeters());
        if (memory.track == null
                || (!lines.equals(memory.ownLines) && !memory.track.isSweepingALine())) {
            memory.ownLines = lines;
            memory.track = LawnmowerTrack.from(knowledge.estimatedPosition(), lines,
                    knowledge.searchArea());
        }
        return LawnmowerSteering.along(memory.track, knowledge);
    }

    @Override
    public Optional<DroneMessage> messageOf(DroneIdentity identity) {
        return Optional.ofNullable(memoryByLaunchIndex.get(identity.launchIndex()))
                .map(memory -> new DroneMessage(identity.launchIndex(),
                        memory.strips.centerEastMeters()));
    }

    private DroneMemory startMemory(DroneKnowledge knowledge) {
        DroneIdentity identity = knowledge.identity();
        SearchArea searchArea = knowledge.searchArea();
        return new DroneMemory(
                new KnownStrips(identity, searchArea, silenceSeconds, knowledge.clockSeconds()),
                LawnmowerLines.over(searchArea, lineSpacing, identity.droneCount()).eastMeters());
    }

    // The lines of the lawnmower in the strip. A strip narrower than the space between two lines
    // (never with the drones of a real fleet) still gets the line nearest its middle.
    private static List<Double> linesIn(KnownStrips.Strip strip, List<Double> allLines,
                                        double centerEastMeters) {
        List<Double> lines = allLines.stream()
                .filter(line -> line >= strip.westMeters() && line < strip.eastMeters())
                .toList();
        if (!lines.isEmpty()) {
            return lines;
        }
        double nearest = allLines.getFirst();
        for (double line : allLines) {
            if (Math.abs(line - centerEastMeters) < Math.abs(nearest - centerEastMeters)) {
                nearest = line;
            }
        }
        return List.of(nearest);
    }
}
