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
 * {@link PheromoneMap}, filled with its own track and with the legs the others announce.
 *
 * <p>When a drone starts a leg, it announces it once, in a short {@link DroneMessage.Leg}: from
 * where it thinks it is, to where it wants to go. A drone that hears it keeps the new leg as an
 * intention, in a second map whose marks fade fast: it keeps away from where the other is going.
 * The announcement also tells that the leg before is done, from its start to the start of the
 * new one: that one is marked as searched. With one announcement lost, the two around it still
 * give the whole path; with more, nothing is marked that the drone cannot know.
 *
 * <p>A drone goes in straight legs. At the end of a leg, it looks at {@value #HEADING_COUNT}
 * headings and draws one at random, more likely where the marks are low: the probability rule of
 * the ant colony, with a weight of {@code (1 / (1 + mean mark)) ^ }{@value #MARK_AVOIDANCE}. It
 * judges a heading by the marks up to {@value #LOOK_AHEAD_METERS} m ahead, or the side of the
 * search area, not only along the next leg: in the middle of a searched place, every short leg
 * looks the same, and the drone would wander there for long. A leg is as long as the longest of:
 * the minimum leg of the sensor (a side-scan sonar needs to go straight), a few turn radiuses of
 * the drone (a torpedo turns wide, a small drone almost on the spot) and two cells.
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
    private final double halfLifeSeconds;
    private final Random headingRandom;
    private final Map<Integer, DroneMemory> memoryByLaunchIndex = new HashMap<>();

    /**
     * @param cellMeters       the size of a cell of the map of each drone
     * @param seenBand         what the sensor of the drones sees on each side of their track
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none
     * @param halfLife         how long a mark takes to fade by half
     * @param headingRandom    draws the headings: give it a generator built from the seed
     */
    public AntColonySearchPattern(double cellMeters, SeenBand seenBand, double minimumLegMeters,
                                  Duration halfLife, Random headingRandom) {
        this.cellMeters = cellMeters;
        this.seenBand = Objects.requireNonNull(seenBand, "seenBand");
        this.minimumLegMeters = minimumLegMeters;
        this.halfLifeSeconds = halfLife.toMillis() / 1000.0;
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
            memory.legEnd = nextLegEnd(memory, position, legMeters, knowledge.searchArea(), now);
            memory.legDeadlineSeconds = now + LEG_TIME_MARGIN * legMeters
                    / knowledge.identity().movement().cruiseSpeedMetersPerSecond();
            memory.messageToSend = new DroneMessage.Leg(knowledge.identity().launchIndex(),
                    memory.legsStarted++, position.x(), position.z(), memory.legEnd.x(),
                    memory.legEnd.z());
        }
        return CruiseSteering.towards(memory.legEnd.subtract(position).normalize(), knowledge);
    }

    /**
     * The mark of the cell at {@code point} in the map of what drone {@code identity} believes
     * searched, 0 before its first steer. For the tests: a drone never reads another's map.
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
            DroneMessage.Leg before = memory.lastLegByLaunchIndex.put(leg.senderLaunchIndex(), leg);
            Vector3D start = new Vector3D(leg.fromEastMeters(), 0, leg.fromNorthMeters());
            memory.intended.markSegment(start,
                    new Vector3D(leg.toEastMeters(), 0, leg.toNorthMeters()), seenBand, now);
            if (before == null) {
                continue;
            }
            Vector3D startBefore = new Vector3D(before.fromEastMeters(), 0,
                    before.fromNorthMeters());
            int legsLost = leg.sequence() - before.sequence() - 1;
            if (legsLost == 0) {
                memory.searched.markSegment(startBefore, start, seenBand, now);
            } else if (legsLost == 1) {
                // The lost leg started where the one before was going.
                Vector3D endBefore = new Vector3D(before.toEastMeters(), 0,
                        before.toNorthMeters());
                memory.searched.markSegment(startBefore, endBefore, seenBand, now);
                memory.searched.markSegment(endBefore, start, seenBand, now);
            }
        }
    }

    // Draws the end of the next leg among the headings that stay in the search area, more likely
    // where the marks are low. When no whole leg fits (a search area smaller than a leg), goes as
    // far as it can, to the side of the search area farthest away.
    private Vector3D nextLegEnd(DroneMemory memory, Vector3D position, double legMeters,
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
                double meanMark =
                        memory.searched.meanLevelSeenAlong(position, lookedAt, seenBand, now)
                        + memory.intended.meanLevelSeenAlong(position, lookedAt, seenBand, now);
                weights[heading] = StrictMath.pow(1 / (1 + meanMark), MARK_AVOIDANCE);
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
