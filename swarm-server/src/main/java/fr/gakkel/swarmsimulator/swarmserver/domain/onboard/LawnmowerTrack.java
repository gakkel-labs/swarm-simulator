package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.ArrayList;
import java.util.List;

/**
 * The path of one drone over its block of lines, and how far it is on it: the memory of the drone
 * during a lawnmower search. The path is a list of points to reach, the two ends of each line in
 * turn. Once the last one is reached, the drone goes back the other way: a torpedo cannot stop,
 * and a second look gives another chance to see the wreck.
 *
 * <p>Seen from above only: the points have no depth (y is 0). The path is kept in the line frame
 * of {@link LineDirection}, where the lines always go from south to north.
 */
final class LawnmowerTrack {

    private static final double REACHED_TOLERANCE_METERS = 1e-6;

    private final LineDirection lineDirection;
    private List<Vector3D> path;
    private int nextPoint;
    private Vector3D legStart;
    private int legsDone;

    private LawnmowerTrack(LineDirection lineDirection, List<Vector3D> path, Vector3D start) {
        this.lineDirection = lineDirection;
        this.path = path;
        this.legStart = start;
    }

    /**
     * The path over {@code lines} that starts at the corner the nearest to {@code position}. Each
     * line is its distance from the west side for south-north lines, from the south side for
     * west-east lines, in increasing order.
     */
    static LawnmowerTrack from(Vector3D position, List<Double> lines, SearchArea searchArea,
                               LineDirection lineDirection) {
        return inLineFrame(lineDirection.swapIfWestEast(position), lines,
                lineDirection.swapIfWestEast(searchArea), lineDirection);
    }

    private static LawnmowerTrack inLineFrame(Vector3D position, List<Double> linesAcrossMeters,
                                              SearchArea searchArea,
                                              LineDirection lineDirection) {
        boolean startsOnFirstLine = Math.abs(linesAcrossMeters.getFirst() - position.x())
                <= Math.abs(linesAcrossMeters.getLast() - position.x());
        boolean startsSouth = position.z() <= searchArea.lengthNorthMeters() / 2;
        List<Double> orderedLines = startsOnFirstLine ? linesAcrossMeters
                : linesAcrossMeters.reversed();
        List<Vector3D> path = new ArrayList<>(2 * orderedLines.size());
        boolean atSouthEnd = startsSouth;
        for (double lineAcross : orderedLines) {
            path.add(endOfLine(lineAcross, atSouthEnd, searchArea));
            path.add(endOfLine(lineAcross, !atSouthEnd, searchArea));
            atSouthEnd = !atSouthEnd;
        }
        return new LawnmowerTrack(lineDirection, List.copyOf(path), seenFromAbove(position));
    }

    private static Vector3D endOfLine(double lineAcross, boolean south, SearchArea searchArea) {
        return new Vector3D(lineAcross, 0, south ? 0 : searchArea.lengthNorthMeters());
    }

    private static Vector3D seenFromAbove(Vector3D position) {
        return new Vector3D(position.x(), 0, position.z());
    }

    /**
     * The direction to take from {@code position}: towards the point of the path that is
     * {@code lookAheadMeters} in front of the drone. A drone off its line comes back to it
     * smoothly, and a drone on its line follows it.
     */
    Vector3D directionFrom(Vector3D position, double lookAheadMeters) {
        Vector3D drone = seenFromAbove(lineDirection.swapIfWestEast(position));
        while (isNextPointReachedBy(drone)) {
            goToNextLeg();
        }
        Vector3D leg = path.get(nextPoint).subtract(legStart);
        double aimedMeters = Math.max(metersAlongLeg(drone), 0) + lookAheadMeters;
        Vector3D aimedPoint = aimedMeters >= leg.magnitude()
                ? path.get(nextPoint)
                : legStart.add(leg.normalize().scale(aimedMeters));
        return lineDirection.swapIfWestEast(aimedPoint.subtract(drone).normalize());
    }

    /**
     * True while the drone sweeps one of its lines, false while it comes to the first one or
     * turns from a line to the next. The path alternates: a line, then a turn.
     */
    boolean isSweepingALine() {
        return nextPoint % 2 == 1;
    }

    /** True while the drone comes to the first line of the path, from where it started. */
    boolean isComingToItsFirstLine() {
        return nextPoint == 0;
    }

    /** How many legs (lines, turns) the drone has finished on this path. */
    int legsDone() {
        return legsDone;
    }

    /**
     * The line the drone sweeps now, as its distance from the west side (south-north lines) or
     * from the south side (west-east lines).
     */
    double lineSweptMeters() {
        if (!isSweepingALine()) {
            throw new IllegalStateException("the drone sweeps no line now");
        }
        return path.get(nextPoint).x();
    }

    // The drone reached the end of a leg once it passed beside it, even from a few meters: after
    // a turn it is not exactly on its line, and it cannot come back to a missed point.
    private boolean isNextPointReachedBy(Vector3D drone) {
        double legMeters = path.get(nextPoint).subtract(legStart).magnitude();
        return metersAlongLeg(drone) >= legMeters - REACHED_TOLERANCE_METERS;
    }

    private double metersAlongLeg(Vector3D drone) {
        Vector3D legDirection = path.get(nextPoint).subtract(legStart).normalize();
        return drone.subtract(legStart).dot(legDirection);
    }

    private void goToNextLeg() {
        legsDone++;
        legStart = path.get(nextPoint);
        nextPoint++;
        if (nextPoint == path.size()) {
            path = path.reversed();
            // The first point of the path back is where the drone is.
            nextPoint = 1;
        }
    }
}
