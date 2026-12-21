package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The spread lawnmower (#233, ADR-0019): the lines of the lawnmower (#156), but the strip of each
 * drone is not fixed. Each drone tells the middle of its strip to the others, and keeps its
 * distance from its neighbors that are still there ({@link KnownStrips}). When a drone is gone,
 * the drones next to it spread out and sweep its lines too.
 *
 * <p>A drone changes its strip only at the end of a line, never in the middle of one, nor on its
 * way to its first line. It sweeps the lines of the lawnmower that are in its strip, so the
 * spacing of the lines stays the same. When its strip changes, it first sweeps the lines it has
 * not seen in this pass, then starts a new pass over its whole strip.
 *
 * <p>The lines go south-north or west-east (#250). Each drone chooses the direction once, from the
 * mission and the size of the fleet, like the lawnmower: every drone gets the same one, so the
 * strip centers they tell each other are distances across the same lines.
 *
 * <p>The same object steers every drone of a run, so it keeps the memory of each of them, by
 * place in the fleet. A drone never reads the memory of another one: it only hears messages.
 */
public final class SpreadLawnmowerSearchPattern implements SearchPattern {

    /** What one drone remembers during its search. */
    private static final class DroneMemory {
        private final LineDirection lineDirection;
        private final KnownStrips strips;
        private final List<Double> allLinesAcrossMeters;
        /** The lines of the strip, and the ones already swept in this pass. */
        private List<Double> ownLines;
        private final Set<Double> sweptLines = new HashSet<>();
        private Double lineBeingSwept;
        private int legsDone;
        /** True while the track only holds the lines not yet swept in this pass. */
        private boolean leftoverTrack;
        private LawnmowerTrack track;

        private DroneMemory(LineDirection lineDirection, KnownStrips strips,
                            List<Double> allLinesAcrossMeters) {
            this.lineDirection = lineDirection;
            this.strips = strips;
            this.allLinesAcrossMeters = allLinesAcrossMeters;
        }
    }

    private final LineSpacing lineSpacing;
    private final double silenceSeconds;
    private final Optional<LineDirection> lineDirection;
    private final Map<Integer, DroneMemory> memoryByLaunchIndex = new HashMap<>();

    /**
     * @param silenceBeforeForgetting how long a drone stays silent before its neighbors take its
     *                                place
     */
    public SpreadLawnmowerSearchPattern(LineSpacing lineSpacing, Duration silenceBeforeForgetting) {
        this(lineSpacing, silenceBeforeForgetting, Optional.empty());
    }

    /**
     * @param silenceBeforeForgetting how long a drone stays silent before its neighbors take its
     *                                place
     * @param lineDirection           the way the lines go, or empty to choose it for each
     *                                mission, like the lawnmower
     */
    public SpreadLawnmowerSearchPattern(LineSpacing lineSpacing, Duration silenceBeforeForgetting,
                                        Optional<LineDirection> lineDirection) {
        this.lineSpacing = Objects.requireNonNull(lineSpacing, "lineSpacing");
        this.silenceSeconds = silenceBeforeForgetting.toMillis() / 1000.0;
        this.lineDirection = Objects.requireNonNull(lineDirection, "lineDirection");
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        DroneMemory memory = memoryByLaunchIndex.computeIfAbsent(
                knowledge.identity().launchIndex(), launchIndex -> startMemory(knowledge));
        memory.strips.hear(knowledge.messagesHeard(), knowledge.clockSeconds());
        List<Double> lines = linesIn(memory.strips.stripAt(knowledge.clockSeconds()),
                memory.allLinesAcrossMeters, memory.strips.centerAcrossMeters());
        if (memory.track == null) {
            memory.ownLines = lines;
            startTrack(memory, lines, knowledge);
        } else {
            boolean lineJustDone = rememberSweptLines(memory);
            // At the end of a pass, the track turns back onto the same line at once: the end of
            // the line is the only moment between two lines.
            if (lineJustDone || (!memory.track.isSweepingALine()
                    && !memory.track.isComingToItsFirstLine())) {
                followNewLines(memory, lines, knowledge);
            }
        }
        return LawnmowerSteering.along(memory.track, knowledge);
    }

    // True when the drone has just finished a line: it was on one, and it started a new leg.
    private static boolean rememberSweptLines(DroneMemory memory) {
        boolean newLeg = memory.track.legsDone() != memory.legsDone;
        boolean lineJustDone = newLeg && memory.lineBeingSwept != null;
        if (lineJustDone) {
            memory.sweptLines.add(memory.lineBeingSwept);
        }
        memory.legsDone = memory.track.legsDone();
        memory.lineBeingSwept = memory.track.isSweepingALine()
                ? memory.track.lineSweptMeters() : null;
        return lineJustDone;
    }

    // Between two lines: a new pass once every line of the strip is swept, and the lines not yet
    // swept first when the strip changed.
    private static void followNewLines(DroneMemory memory, List<Double> lines,
                                       DroneKnowledge knowledge) {
        if (lines.equals(memory.ownLines)) {
            if (memory.sweptLines.containsAll(lines)) {
                memory.sweptLines.clear();
                if (memory.leftoverTrack) {
                    memory.leftoverTrack = false;
                    startTrack(memory, lines, knowledge);
                }
            }
            return;
        }
        List<Double> notSwept = lines.stream()
                .filter(line -> !memory.sweptLines.contains(line))
                .toList();
        memory.ownLines = lines;
        if (notSwept.isEmpty()) {
            memory.sweptLines.clear();
        }
        memory.leftoverTrack = !notSwept.isEmpty() && notSwept.size() < lines.size();
        startTrack(memory, notSwept.isEmpty() ? lines : notSwept, knowledge);
    }

    private static void startTrack(DroneMemory memory, List<Double> lines,
                                   DroneKnowledge knowledge) {
        memory.track = LawnmowerTrack.from(knowledge.estimatedPosition(), lines,
                knowledge.searchArea(), memory.lineDirection);
        memory.legsDone = 0;
        memory.lineBeingSwept = null;
    }

    @Override
    public Optional<DroneMessage> messageOf(DroneIdentity identity) {
        return Optional.ofNullable(memoryByLaunchIndex.get(identity.launchIndex()))
                .map(memory -> new DroneMessage.StripCenter(identity.launchIndex(),
                        memory.strips.centerAcrossMeters()));
    }

    private DroneMemory startMemory(DroneKnowledge knowledge) {
        DroneIdentity identity = knowledge.identity();
        LineDirection direction = lineDirection.orElseGet(() -> LawnmowerLines.fastestDirection(
                knowledge.searchArea(), lineSpacing, identity.droneCount()));
        SearchArea lineFrame = direction.swapIfWestEast(knowledge.searchArea());
        return new DroneMemory(direction,
                new KnownStrips(identity, lineFrame, silenceSeconds, knowledge.clockSeconds()),
                LawnmowerLines.over(lineFrame, lineSpacing, identity.droneCount()).acrossMeters());
    }

    // The lines of the lawnmower in the strip. A strip narrower than the space between two lines
    // (never with the drones of a real fleet) still gets the line nearest its middle.
    private static List<Double> linesIn(KnownStrips.Strip strip, List<Double> allLines,
                                        double centerAcrossMeters) {
        List<Double> lines = allLines.stream()
                .filter(line -> line >= strip.fromMeters() && line < strip.toMeters())
                .toList();
        if (!lines.isEmpty()) {
            return lines;
        }
        double nearest = allLines.getFirst();
        for (double line : allLines) {
            if (Math.abs(line - centerAcrossMeters) < Math.abs(nearest - centerAcrossMeters)) {
                nearest = line;
            }
        }
        return List.of(nearest);
    }
}
