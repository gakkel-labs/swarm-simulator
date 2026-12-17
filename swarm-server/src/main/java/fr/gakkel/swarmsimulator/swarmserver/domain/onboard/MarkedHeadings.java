package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.Random;

/**
 * The probability rule of the ant colony (ADR-0020), shared by the ant colony (#157) and the
 * ant colony + Boids (#159): a drone looks at {@value #HEADING_COUNT} headings and draws one at
 * random, more likely where its maps are less marked, with a weight of
 * {@code (1 / (1 + mean mark)) ^ }{@value #MARK_AVOIDANCE}.
 *
 * <p>It judges a heading by the marks up to {@value #LOOK_AHEAD_METERS} m ahead, or the side of
 * the search area, not only along the next leg: in the middle of a searched place, every short
 * leg looks the same, and the drone would wander there for long.
 */
final class MarkedHeadings {

    /** How many headings a drone compares: one every 22.5 degrees. */
    static final int HEADING_COUNT = 16;
    /** How strongly a drone avoids the marks: 0 would ignore them, more follows them blindly. */
    static final int MARK_AVOIDANCE = 4;
    /**
     * How far ahead a drone looks at the marks to judge a heading, when its leg is shorter. 1 km
     * gave the best first results (ADR-0020); the map of the drone holds it, no sensor is needed.
     */
    static final double LOOK_AHEAD_METERS = 1000;

    private MarkedHeadings() {
    }

    /**
     * Draws the end of the next leg of {@code legMeters} among the headings that stay in the
     * search area, more likely where {@code searched} and {@code intended} are less marked. When
     * no whole leg fits (a search area smaller than a leg), goes as far as it can, to the side of
     * the search area farthest away.
     */
    static Vector3D drawLegEnd(PheromoneMap searched, PheromoneMap intended, SeenBand seenBand,
                               Vector3D position, double legMeters, SearchArea searchArea,
                               double nowSeconds, Random headingRandom) {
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
                        searched.meanLevelSeenAlong(position, lookedAt, seenBand, nowSeconds)
                        + intended.meanLevelSeenAlong(position, lookedAt, seenBand, nowSeconds);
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
}
