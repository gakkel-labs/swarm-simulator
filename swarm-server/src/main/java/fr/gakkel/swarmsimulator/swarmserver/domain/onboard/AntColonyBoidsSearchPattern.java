package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The ant colony + Boids (#159, ADR-0021): each drone flocks with the Boids rules, and the marks
 * of the ant colony (#157) are one more force, which pushes it towards the places it believes not
 * searched yet.
 *
 * <p>Boids moves the drone: separation, alignment and cohesion keep the swarm together, the sides
 * of the search area and the obstacles push it back. The mark force is a unit vector towards a
 * heading drawn with the probability rule of the ant colony ({@link MarkedHeadings}), times the
 * mark weight of the fleet configuration. With a weight of 0, it is Boids alone.
 *
 * <p>The heading is drawn again after a leg, not at each step: drawing costs a look at the map
 * along 16 headings, and a heading that changes at each step would only make the drone zigzag. A
 * leg lasts {@value #HEADING_INTERVAL_SECONDS} s at cruise speed, or longer when the sensor needs
 * longer straight legs (a side-scan sonar does, a forward-imaging sonar does not), at least a few
 * turn radiuses (a torpedo turns wide) and at least two cells. At each draw, the drone marks its
 * own track since the draw before. The heading is also drawn again when it would take the drone
 * out of the search area at the side: a heavy mark force would beat the walls of Boids, and press
 * the drone against the side until the end of the leg.
 *
 * <p>A Boids drone does not plan its legs, so it cannot announce them like the ant colony. Every
 * {@value #MESSAGE_INTERVAL_SECONDS} s, it tells where it is and its velocity, in a short
 * {@link DroneMessage.Position}. A drone that hears two positions of the same sender that follow
 * each other marks the straight track between them as searched, and keeps the track the sender
 * will do until the next position, at its velocity, as an intention. After a lost position,
 * nothing is marked.
 *
 * <p>The same object steers every drone of a run, so it keeps the memory of each of them, by
 * place in the fleet. A drone never reads the memory of another one: it only hears messages.
 */
public final class AntColonyBoidsSearchPattern implements SearchPattern {

    /** How often a drone draws the heading of its mark force again, when its sensor allows. */
    static final double HEADING_INTERVAL_SECONDS = 60;
    /** How often a drone tells where it is: the 2 minutes planned in ADR-0020. */
    static final double MESSAGE_INTERVAL_SECONDS = 120;
    /** A leg is at least this many turn radiuses long, like in the ant colony. */
    private static final double LEG_TURN_RADIUSES = 4;
    /** A leg is at least this many cells long. */
    private static final double MINIMUM_LEG_CELLS = 2;

    /** What one drone remembers during its search. */
    private static final class DroneMemory {
        /** Where the drone believes the fleet has searched. */
        private final PheromoneMap searched;
        /** Where the other drones are going, from their last position and velocity. */
        private final PheromoneMap intended;
        private final Map<Integer, DroneMessage.Position> lastPositionByLaunchIndex =
                new HashMap<>();
        private Vector3D markForce;
        private Vector3D lastDrawPosition;
        private double nextDrawSeconds;
        private double nextMessageSeconds;
        private int messagesSent;
        private DroneMessage.Position messageToSend;

        private DroneMemory(PheromoneMap searched, PheromoneMap intended) {
            this.searched = searched;
            this.intended = intended;
        }
    }

    private final BoidsRules boidsRules;
    private final double boundaryRadiusMeters;
    private final double markWeight;
    private final double cellMeters;
    private final SeenBand seenBand;
    private final double minimumLegMeters;
    private final OptionalDouble markHalfLifeSeconds;
    private final PerDroneRandom headingRandom;
    private final Map<Integer, DroneMemory> memoryByLaunchIndex = new HashMap<>();

    /**
     * @param boids            the Boids weights and radii
     * @param markWeight       the weight of the mark force, 0 for Boids alone
     * @param cellMeters       the size of a cell of the map of each drone
     * @param seenBand         what the sensor of the drones sees on each side of their track
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none
     * @param markHalfLife     how long a mark "searched" takes to fade by half, empty for never
     * @param wanderRandom     drives the wander force of Boids: build it from the seed
     * @param headingRandom    draws the headings of the mark force: build it from the seed, with
     *                         another salt
     */
    public AntColonyBoidsSearchPattern(BoidsConfig boids, double markWeight, double cellMeters,
                                       SeenBand seenBand, double minimumLegMeters,
                                       Optional<Duration> markHalfLife,
                                       PerDroneRandom wanderRandom,
                                       PerDroneRandom headingRandom) {
        this.boidsRules = new BoidsRules(boids, wanderRandom);
        this.boundaryRadiusMeters = boids.boundaryRepulsionRadius();
        this.markWeight = markWeight;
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
                                AntColonySearchPattern.INTENTION_HALF_LIFE_SECONDS)));
        hear(memory, knowledge, now);
        if (memory.markForce == null || now >= memory.nextDrawSeconds
                || leavesTheSearchArea(position, memory.markForce, knowledge.searchArea())) {
            drawMarkForce(memory, knowledge, position, now);
        }
        if (memory.messageToSend == null && now >= memory.nextMessageSeconds) {
            Vector3D velocity = knowledge.estimatedMotion().velocity();
            memory.messageToSend = new DroneMessage.Position(knowledge.identity().launchIndex(),
                    memory.messagesSent++, position.x(), position.z(), velocity.x(),
                    velocity.z());
            memory.nextMessageSeconds = now + MESSAGE_INTERVAL_SECONDS;
        }
        return boidsRules.steer(knowledge).add(memory.markForce.scale(markWeight));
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

    /** Sends the position told at the last steer, once. */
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

    // Marks the own track since the last draw, then draws the heading the marks push towards.
    private void drawMarkForce(DroneMemory memory, DroneKnowledge knowledge, Vector3D position,
                               double now) {
        if (memory.lastDrawPosition != null) {
            memory.searched.markSegment(memory.lastDrawPosition, position, seenBand, now);
        }
        double cruiseSpeed = knowledge.identity().movement().cruiseSpeedMetersPerSecond();
        double legMeters = Math.max(
                Math.max(minimumLegMeters, MINIMUM_LEG_CELLS * cellMeters),
                Math.max(LEG_TURN_RADIUSES * knowledge.identity().turnRadiusMeters(),
                        HEADING_INTERVAL_SECONDS * cruiseSpeed));
        Vector3D end = MarkedHeadings.drawLegEnd(memory.searched, memory.intended, seenBand,
                position, legMeters, knowledge.searchArea(), now,
                headingRandom.of(knowledge.identity().launchIndex()));
        memory.markForce = end.subtract(position).normalize();
        memory.lastDrawPosition = position;
        memory.nextDrawSeconds = now + legMeters / cruiseSpeed;
    }

    // Keeps the track each position heard announces as an intention, and marks the track since
    // the position before of the same sender as searched.
    private void hear(DroneMemory memory, DroneKnowledge knowledge, double now) {
        int ownLaunchIndex = knowledge.identity().launchIndex();
        for (DroneMessage message : knowledge.messagesHeard()) {
            if (!(message instanceof DroneMessage.Position heard)
                    || heard.senderLaunchIndex() == ownLaunchIndex) {
                continue;
            }
            DroneMessage.Position before =
                    memory.lastPositionByLaunchIndex.get(heard.senderLaunchIndex());
            if (before != null && heard.sequence() <= before.sequence()) {
                continue; // heard again, or late: already known
            }
            memory.lastPositionByLaunchIndex.put(heard.senderLaunchIndex(), heard);
            Vector3D here = new Vector3D(heard.eastMeters(), 0, heard.northMeters());
            Vector3D goingTo = new Vector3D(
                    heard.eastMeters() + heard.eastMetersPerSecond() * MESSAGE_INTERVAL_SECONDS, 0,
                    heard.northMeters()
                            + heard.northMetersPerSecond() * MESSAGE_INTERVAL_SECONDS);
            memory.intended.markSegment(here, goingTo, seenBand, now);
            // Between two positions the drone may have turned: the straight track is a guess,
            // good enough at 2 minutes apart (ADR-0020). After a lost one, nothing is marked.
            if (before != null && heard.sequence() == before.sequence() + 1) {
                memory.searched.markSegment(
                        new Vector3D(before.eastMeters(), 0, before.northMeters()), here,
                        seenBand, now);
            }
        }
    }

    // True when the mark force points out of the search area, from closer to its side than the
    // walls of Boids push.
    private boolean leavesTheSearchArea(Vector3D position, Vector3D markForce,
                                        SearchArea searchArea) {
        double east = position.x() + markForce.x() * boundaryRadiusMeters;
        double north = position.z() + markForce.z() * boundaryRadiusMeters;
        return east < 0 || east > searchArea.widthEastMeters()
                || north < 0 || north > searchArea.lengthNorthMeters();
    }

    private static Vector3D flat(Vector3D position) {
        return new Vector3D(position.x(), 0, position.z());
    }
}
