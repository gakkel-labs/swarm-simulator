package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The ant colony (#157, ADR-0020): each drone avoids the places it believes already searched.
 *
 * <p>Not the ant colony optimization of Dorigo, where the pheromone attracts the ants to a short
 * path. Here the mark repels and fades (evaporation): it is a coverage by stigmergy. Real ants
 * mark the ground; a drone cannot mark the sea. So each drone keeps its own
 * {@link PheromoneMap}, filled with its own track and with the legs the others announce.
 *
 * <p>When a drone starts a leg, it announces it once, in a short {@link DroneMessage.Leg}: from
 * where it thinks it is, to where it wants to go. A drone that hears it keeps the new leg as an
 * intention, in a second map whose marks fade fast: it keeps away from where the other is going.
 * The announcement also tells that the leg before is done, from its start to the start of the
 * new one: that one is marked as searched. After a lost announcement, nothing is marked: a leg
 * can end before its announced end, so the drone cannot know where the lost one went.
 *
 * <p>A drone goes in straight legs. At the end of a leg, it draws the next heading with the
 * probability rule of the ant colony ({@link MarkedHeadings}), more likely where the marks are
 * low. A leg is as long as the longest of: the minimum leg of the sensor (a side-scan sonar
 * needs to go straight, a forward-imaging sonar does not), a few turn radiuses of the drone (a
 * torpedo turns wide, a small drone almost on the spot) and two cells.
 *
 * <p>The same object steers every drone of a run, so it keeps the memory of each of them, by
 * place in the fleet. A drone never reads the memory of another one: it only hears messages.
 */
public final class AntColonySearchPattern implements SearchPattern {

    /**
     * How long the mark of a leg announced but not done yet takes to fade by half: longer than a
     * leg, so the intention lasts while the other drone sweeps it, and short enough to be gone
     * soon when that drone is lost.
     */
    static final double INTENTION_HALF_LIFE_SECONDS = 15 * 60;
    /** A leg is at least this many turn radiuses long. */
    private static final double LEG_TURN_RADIUSES = 4;
    /** A leg is at least this many cells long. */
    private static final double LEG_CELLS = 2;
    /** A drone is at the end of its leg this many turn radiuses away from it. */
    private static final double ARRIVAL_TURN_RADIUSES = 2;
    /** A drone that takes this many times longer than planned to finish a leg picks another. */
    private static final double LEG_TIME_MARGIN = 2;

    /** What one drone remembers during its search. */
    private static final class DroneMemory {
        /** Where the drone believes the fleet has searched. */
        private final PheromoneMap searched;
        /** Where the other drones said they are going. */
        private final PheromoneMap intended;
        private final Map<Integer, DroneMessage.Leg> lastLegByLaunchIndex = new HashMap<>();
        private Vector3D legStart;
        private Vector3D legEnd;
        private double legDeadlineSeconds;
        private int legsStarted;
        private DroneMessage.Leg messageToSend;

        private DroneMemory(PheromoneMap searched, PheromoneMap intended) {
            this.searched = searched;
            this.intended = intended;
        }
    }

    private final double cellMeters;
    private final SeenBand seenBand;
    private final double minimumLegMeters;
    private final OptionalDouble markHalfLifeSeconds;
    private final PerDroneRandom headingRandom;
    private final Map<Integer, DroneMemory> memoryByLaunchIndex = new HashMap<>();

    /**
     * @param cellMeters       the size of a cell of the map of each drone
     * @param seenBand         what the sensor of the drones sees on each side of their track
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none
     * @param markHalfLife     how long a mark "searched" takes to fade by half, empty for never
     * @param headingRandom    draws the headings: build it from the seed
     */
    public AntColonySearchPattern(double cellMeters, SeenBand seenBand, double minimumLegMeters,
                                  Optional<Duration> markHalfLife,
                                  PerDroneRandom headingRandom) {
        this.cellMeters = cellMeters;
        this.seenBand = Objects.requireNonNull(seenBand, "seenBand");
        this.minimumLegMeters = minimumLegMeters;
        this.markHalfLifeSeconds = PheromoneMap.halfLifeSeconds(markHalfLife);
        this.headingRandom = Objects.requireNonNull(headingRandom, "headingRandom");
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        double now = knowledge.clockSeconds();
        Vector3D position = flat(knowledge.estimatedPosition());
        DroneMemory memory = memoryByLaunchIndex.computeIfAbsent(
                knowledge.identity().launchIndex(),
                launchIndex -> new DroneMemory(
                        markHalfLifeSeconds.isPresent()
                                ? new PheromoneMap(knowledge.searchArea(), cellMeters,
                                        markHalfLifeSeconds.getAsDouble())
                                : PheromoneMap.lasting(knowledge.searchArea(), cellMeters),
                        new PheromoneMap(knowledge.searchArea(), cellMeters,
                                INTENTION_HALF_LIFE_SECONDS)));
        hear(memory, knowledge, now);
        double turnRadius = knowledge.identity().turnRadiusMeters();
        if (memory.legEnd == null
                || position.distanceTo(memory.legEnd) <= ARRIVAL_TURN_RADIUSES * turnRadius
                || now > memory.legDeadlineSeconds) {
            if (memory.legStart != null) {
                memory.searched.markSegment(memory.legStart, position, seenBand, now);
            }
            double legMeters = Math.max(minimumLegMeters,
                    Math.max(LEG_TURN_RADIUSES * turnRadius, LEG_CELLS * cellMeters));
            memory.legStart = position;
            memory.legEnd = MarkedHeadings.drawLegEnd(memory.searched, memory.intended, seenBand,
                    position, legMeters, knowledge.searchArea(), now,
                    headingRandom.of(knowledge.identity().launchIndex()));
            memory.legDeadlineSeconds = now + LEG_TIME_MARGIN * legMeters
                    / knowledge.identity().movement().cruiseSpeedMetersPerSecond();
            memory.messageToSend = new DroneMessage.Leg(knowledge.identity().launchIndex(),
                    memory.legsStarted++, position.x(), position.z(), memory.legEnd.x(),
                    memory.legEnd.z());
        }
        return CruiseSteering.towards(memory.legEnd.subtract(position).normalize(), knowledge);
    }

    /**
     * Only for the tests, never for steering: the mark of the cell at {@code point} in the map of
     * what drone {@code identity} believes searched, 0 before its first steer. A drone never reads
     * the map of another one.
     */
    double markAt(DroneIdentity identity, Vector3D point, double nowSeconds) {
        DroneMemory memory = memoryByLaunchIndex.get(identity.launchIndex());
        return memory == null ? 0 : memory.searched.levelAt(point, nowSeconds);
    }

    /** Sends the leg announced at the last steer, once. */
    @Override
    public Optional<DroneMessage> messageOf(DroneIdentity identity) {
        DroneMemory memory = memoryByLaunchIndex.get(identity.launchIndex());
        if (memory == null || memory.messageToSend == null) {
            return Optional.empty();
        }
        DroneMessage message = memory.messageToSend;
        memory.messageToSend = null;
        return Optional.of(message);
    }

    // Keeps each leg heard as an intention, and marks the leg it closes as searched.
    private void hear(DroneMemory memory, DroneKnowledge knowledge, double now) {
        int ownLaunchIndex = knowledge.identity().launchIndex();
        for (DroneMessage message : knowledge.messagesHeard()) {
            if (!(message instanceof DroneMessage.Leg leg)
                    || leg.senderLaunchIndex() == ownLaunchIndex) {
                continue;
            }
            DroneMessage.Leg before = memory.lastLegByLaunchIndex.get(leg.senderLaunchIndex());
            if (before != null && leg.sequence() <= before.sequence()) {
                continue; // heard again, or late: already known
            }
            memory.lastLegByLaunchIndex.put(leg.senderLaunchIndex(), leg);
            Vector3D start = new Vector3D(leg.fromEastMeters(), 0, leg.fromNorthMeters());
            memory.intended.markSegment(start,
                    new Vector3D(leg.toEastMeters(), 0, leg.toNorthMeters()), seenBand, now);
            // A leg can end before its announced end (late, or close enough): only the next
            // announcement tells where. After a lost announcement, nothing is marked.
            if (before != null && leg.sequence() == before.sequence() + 1) {
                Vector3D startBefore = new Vector3D(before.fromEastMeters(), 0,
                        before.fromNorthMeters());
                memory.searched.markSegment(startBefore, start, seenBand, now);
            }
        }
    }

    private static Vector3D flat(Vector3D position) {
        return new Vector3D(position.x(), 0, position.z());
    }
}
