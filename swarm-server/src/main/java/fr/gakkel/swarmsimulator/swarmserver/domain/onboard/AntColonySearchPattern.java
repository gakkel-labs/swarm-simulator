package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;

/**
 * The ant colony (#157, ADR-0020): each drone avoids the places it believes already searched.
 *
 * <p>Not the ant colony optimization of Dorigo, where the pheromone attracts the ants to a short
 * path. Here the mark repels and fades (evaporation): it is a coverage by stigmergy. Real ants
 * mark the ground; a drone cannot mark the sea. So each drone keeps its own
 * {@link PheromoneMap}, filled with its own track and with the positions the others tell it now
 * and then, in a short {@link DroneMessage.Position}. Between two positions of the same drone, it
 * marks what that drone saw.
 *
 * <p>A drone goes in straight legs. At the end of a leg, it looks at {@value #HEADING_COUNT}
 * headings and draws one at random, more likely where the marks are low: the probability rule of
 * the ant colony, with a weight of {@code (1 / (1 + mean mark)) ^ }{@value #MARK_AVOIDANCE}. It
 * judges a heading by the marks up to {@value #LOOK_AHEAD_METERS} m ahead, or the side of the
 * search area, not only along the next leg: in the middle of a searched place, every short leg
 * looks the same, and the drone would wander there for long. A
 * leg is as long as the longest of: the minimum leg of the sensor (a side-scan sonar needs to go
 * straight), a few turn radiuses of the drone (a torpedo turns wide, a small drone almost on the
 * spot) and two cells.
 *
 * <p>The same object steers every drone of a run, so it keeps the memory of each of them, by
 * place in the fleet. A drone never reads the memory of another one: it only hears messages.
 */
public final class AntColonySearchPattern implements SearchPattern {

    /** How many headings a drone compares at the end of a leg: one every 22.5 degrees. */
    static final int HEADING_COUNT = 16;
    /** How strongly a drone avoids the marks: 0 would ignore them, more follows them blindly. */
    static final int MARK_AVOIDANCE = 4;
    /**
     * How far ahead a drone looks at the marks to judge a heading, when its leg is shorter. 1 km
     * gave the best first results (ADR-0020); the map of the drone holds it, no sensor is needed.
     */
    static final double LOOK_AHEAD_METERS = 1000;
    /** A leg is at least this many turn radiuses long. */
    private static final double LEG_TURN_RADIUSES = 4;
    /** A leg is at least this many cells long. */
    private static final double LEG_CELLS = 2;
    /** A drone is at the end of its leg this many turn radiuses away from it. */
    private static final double ARRIVAL_TURN_RADIUSES = 2;
    /** A drone that takes this many times longer than planned to finish a leg picks another. */
    private static final double LEG_TIME_MARGIN = 2;
    /**
     * Two positions of a drone heard this many message intervals apart or less are joined: more,
     * and the drone may have surfaced or been lost in between.
     */
    private static final double JOINED_MESSAGE_INTERVALS = 2.5;

    /** What one drone remembers during its search. */
    private static final class DroneMemory {
        private final PheromoneMap map;
        private final Map<Integer, HeardPosition> lastHeardByLaunchIndex = new HashMap<>();
        private Vector3D lastMarked;
        private double nextMessageSeconds;
        private DroneMessage.Position messageToSend;
        private Vector3D legEnd;
        private double legDeadlineSeconds;

        private DroneMemory(PheromoneMap map, Vector3D start, double startSeconds) {
            this.map = map;
            this.lastMarked = start;
            this.nextMessageSeconds = startSeconds;
        }
    }

    private record HeardPosition(Vector3D position, double heardAtSeconds) {
    }

    private final double cellMeters;
    private final SeenBand seenBand;
    private final double minimumLegMeters;
    private final double halfLifeSeconds;
    private final double messageIntervalSeconds;
    private final Random headingRandom;
    private final Map<Integer, DroneMemory> memoryByLaunchIndex = new HashMap<>();

    /**
     * @param cellMeters       the size of a cell of the map of each drone
     * @param seenBand         what the sensor of the drones sees on each side of their track
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none
     * @param halfLife         how long a mark takes to fade by half
     * @param messageInterval  how often a drone tells its position
     * @param headingRandom    draws the headings: give it a generator built from the seed
     */
    public AntColonySearchPattern(double cellMeters, SeenBand seenBand, double minimumLegMeters,
                                  Duration halfLife, Duration messageInterval,
                                  Random headingRandom) {
        this.cellMeters = cellMeters;
        this.seenBand = Objects.requireNonNull(seenBand, "seenBand");
        this.minimumLegMeters = minimumLegMeters;
        this.halfLifeSeconds = halfLife.toMillis() / 1000.0;
        this.messageIntervalSeconds = messageInterval.toMillis() / 1000.0;
        this.headingRandom = Objects.requireNonNull(headingRandom, "headingRandom");
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        double now = knowledge.clockSeconds();
        Vector3D position = flat(knowledge.estimatedPosition());
        DroneMemory memory = memoryByLaunchIndex.computeIfAbsent(
                knowledge.identity().launchIndex(),
                launchIndex -> new DroneMemory(
                        new PheromoneMap(knowledge.searchArea(), cellMeters, halfLifeSeconds),
                        position, now));
        hear(memory, knowledge, now);
        if (now >= memory.nextMessageSeconds) {
            markOwnTrack(memory, position, now);
            memory.messageToSend = new DroneMessage.Position(knowledge.identity().launchIndex(),
                    position.x(), position.z());
            memory.nextMessageSeconds = now + messageIntervalSeconds;
        }
        double turnRadius = knowledge.identity().turnRadiusMeters();
        if (memory.legEnd == null
                || position.distanceTo(memory.legEnd) <= ARRIVAL_TURN_RADIUSES * turnRadius
                || now > memory.legDeadlineSeconds) {
            markOwnTrack(memory, position, now);
            double legMeters = Math.max(minimumLegMeters,
                    Math.max(LEG_TURN_RADIUSES * turnRadius, LEG_CELLS * cellMeters));
            memory.legEnd = nextLegEnd(memory.map, position, legMeters, knowledge.searchArea(),
                    now);
            memory.legDeadlineSeconds = now + LEG_TIME_MARGIN * legMeters
                    / knowledge.identity().movement().cruiseSpeedMetersPerSecond();
        }
        return CruiseSteering.towards(memory.legEnd.subtract(position).normalize(), knowledge);
    }

    /** Sends the position prepared at the last steer, once. */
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

    // Marks what each other drone saw between its last two positions heard.
    private void hear(DroneMemory memory, DroneKnowledge knowledge, double now) {
        int ownLaunchIndex = knowledge.identity().launchIndex();
        for (DroneMessage message : knowledge.messagesHeard()) {
            if (!(message instanceof DroneMessage.Position heard)
                    || heard.senderLaunchIndex() == ownLaunchIndex) {
                continue;
            }
            Vector3D position = new Vector3D(heard.eastMeters(), 0, heard.northMeters());
            HeardPosition previous = memory.lastHeardByLaunchIndex.put(heard.senderLaunchIndex(),
                    new HeardPosition(position, now));
            if (previous != null && now - previous.heardAtSeconds()
                    <= JOINED_MESSAGE_INTERVALS * messageIntervalSeconds) {
                memory.map.markSegment(previous.position(), position, seenBand, now);
            }
        }
    }

    private void markOwnTrack(DroneMemory memory, Vector3D position, double now) {
        memory.map.markSegment(memory.lastMarked, position, seenBand, now);
        memory.lastMarked = position;
    }

    // Draws the end of the next leg among the headings that stay in the search area, more likely
    // where the marks are low. When no whole leg fits (a search area smaller than a leg), goes as
    // far as it can, to the side of the search area farthest away.
    private Vector3D nextLegEnd(PheromoneMap map, Vector3D position, double legMeters,
                                SearchArea searchArea, double now) {
        Vector3D[] ends = new Vector3D[HEADING_COUNT];
        double[] weights = new double[HEADING_COUNT];
        double totalWeight = 0;
        for (int heading = 0; heading < HEADING_COUNT; heading++) {
            double angle = 2 * Math.PI * heading / HEADING_COUNT;
            Vector3D end = new Vector3D(position.x() + legMeters * StrictMath.cos(angle), 0,
                    position.z() + legMeters * StrictMath.sin(angle));
            if (isInside(end, searchArea)) {
                ends[heading] = end;
                double lookAhead = Math.min(Math.max(legMeters, LOOK_AHEAD_METERS),
                        distanceToTheSide(position, angle, searchArea));
                Vector3D lookedAt = new Vector3D(
                        position.x() + lookAhead * StrictMath.cos(angle), 0,
                        position.z() + lookAhead * StrictMath.sin(angle));
                weights[heading] = StrictMath.pow(
                        1 / (1 + map.meanLevelSeenAlong(position, lookedAt, seenBand, now)),
                        MARK_AVOIDANCE);
                totalWeight += weights[heading];
            }
        }
        if (totalWeight == 0) {
            return farthestSide(position, searchArea);
        }
        double draw = headingRandom.nextDouble() * totalWeight;
        Vector3D chosen = null;
        for (int heading = 0; heading < HEADING_COUNT; heading++) {
            if (ends[heading] != null) {
                chosen = ends[heading];
                draw -= weights[heading];
                if (draw < 0) {
                    break;
                }
            }
        }
        return chosen;
    }

    private static Vector3D farthestSide(Vector3D position, SearchArea searchArea) {
        double bestAngle = 0;
        double bestDistance = -1;
        for (int heading = 0; heading < HEADING_COUNT; heading++) {
            double angle = 2 * Math.PI * heading / HEADING_COUNT;
            double distance = distanceToTheSide(position, angle, searchArea);
            if (distance > bestDistance) {
                bestDistance = distance;
                bestAngle = angle;
            }
        }
        return new Vector3D(position.x() + bestDistance * StrictMath.cos(bestAngle), 0,
                position.z() + bestDistance * StrictMath.sin(bestAngle));
    }

    // How far the drone can go from position at angle before it reaches a side of the search
    // area.
    private static double distanceToTheSide(Vector3D position, double angle,
                                            SearchArea searchArea) {
        double east = StrictMath.cos(angle);
        double north = StrictMath.sin(angle);
        double distance = Double.MAX_VALUE;
        if (east > 0) {
            distance = Math.min(distance, (searchArea.widthEastMeters() - position.x()) / east);
        } else if (east < 0) {
            distance = Math.min(distance, -position.x() / east);
        }
        if (north > 0) {
            distance = Math.min(distance, (searchArea.lengthNorthMeters() - position.z()) / north);
        } else if (north < 0) {
            distance = Math.min(distance, -position.z() / north);
        }
        return distance;
    }

    private static boolean isInside(Vector3D point, SearchArea searchArea) {
        return point.x() >= 0 && point.x() <= searchArea.widthEastMeters()
                && point.z() >= 0 && point.z() <= searchArea.lengthNorthMeters();
    }

    private static Vector3D flat(Vector3D position) {
        return new Vector3D(position.x(), 0, position.z());
    }
}
