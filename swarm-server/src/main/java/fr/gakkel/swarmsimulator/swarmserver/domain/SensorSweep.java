package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

/**
 * What the search sensor of a drone can see during one step: the drone moved from a start position
 * to an end pose (#179). The detection asks it for one point, the wreck; the coverage asks it for
 * hundreds of points of the seabed (#133). The directions of the drone are computed only once for
 * all these points, because sines and cosines are slow.
 *
 * <p>Distances to the side and ahead are taken on the horizontal plane: the seabed is flat in
 * Step 2. The rules of each sensor are explained in {@link SensorDetection}.
 */
final class SensorSweep {

    /** Room for rounding when the wreck is exactly on the edge of a fan. */
    private static final double ANGLE_TOLERANCE_RADIANS = 1e-9;

    private final SearchSensor sensor;
    private final Vector3D startPosition;
    private final Vector3D endPosition;
    private final Vector3D headingDirection;
    private final Vector3D leftDirection;

    SensorSweep(SearchSensor sensor, Vector3D startPosition, DronePose end) {
        this.sensor = Objects.requireNonNull(sensor, "sensor");
        this.startPosition = Objects.requireNonNull(startPosition, "startPosition");
        this.endPosition = end.position();
        this.headingDirection = end.headingDirection();
        this.leftDirection = end.leftDirection();
    }

    /** The chance that the sensor sees a wreck lying at {@code point}: 0 when out of sight. */
    double chanceAt(Vector3D point) {
        if (!isWithinHeightReach(point)) {
            return 0.0;
        }
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan -> sideScanChance(sideScan, point);
            case SearchSensor.ForwardImagingSonar forward -> forwardImagingChance(forward, point);
        };
    }

    /**
     * How far towards the East or the West of the end position the sensor can see in this step.
     * The line of a side-scan beam only reaches its full range straight to the side of the drone:
     * looking no farther saves most of the points to check.
     */
    double reachEastMeters() {
        return reachMeters(leftDirection.x());
    }

    /** How far towards the North or the South of the end position, like the East. */
    double reachNorthMeters() {
        return reachMeters(leftDirection.z());
    }

    // The side-scan beam also covers what it crossed since the start of the step.
    private double reachMeters(double leftComponent) {
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan ->
                    sideScan.rangePerSideMeters() * Math.abs(leftComponent)
                            + startPosition.distanceTo(endPosition);
            case SearchSensor.ForwardImagingSonar forward -> forward.rangeMeters();
        };
    }

    /** True when {@code point} is within the sensor range, whatever the side the drone faces. */
    boolean isWithinRange(Vector3D point) {
        return isWithinHeightReach(point)
                && horizontalOffset(endPosition, point).magnitude() <= sensor.maxRangeMeters();
    }

    private boolean isWithinHeightReach(Vector3D point) {
        return Math.abs(point.y() - endPosition.y()) <= sensor.maxRangeMeters();
    }

    // Both ends of the step are measured along the end heading: only a move of the drone, not a
    // turn, takes the beam across the wreck. The move may go backwards (pushed back by a wall):
    // the beam still went over the wreck.
    private double sideScanChance(SearchSensor.SideScanSonar sonar, Vector3D point) {
        boolean aheadAtStart = horizontalOffset(startPosition, point).dot(headingDirection) > 0;
        Vector3D offset = horizontalOffset(endPosition, point);
        boolean aheadAtEnd = offset.dot(headingDirection) > 0;
        if (aheadAtStart == aheadAtEnd) {
            return 0.0;
        }
        double sideMeters = Math.abs(offset.dot(leftDirection));
        return sonar.detectionCurve().chanceAt(
                sideMeters, sonar.nadirHalfWidthMeters(), sonar.rangePerSideMeters());
    }

    private double forwardImagingChance(SearchSensor.ForwardImagingSonar sonar, Vector3D point) {
        Vector3D offset = horizontalOffset(endPosition, point);
        double distanceMeters = offset.magnitude();
        if (distanceMeters > sonar.rangeMeters() || !isInFan(sonar, offset, distanceMeters)) {
            return 0.0;
        }
        return sonar.detectionCurve().chanceAt(distanceMeters, 0.0, sonar.rangeMeters());
    }

    private boolean isInFan(SearchSensor.ForwardImagingSonar sonar, Vector3D offset,
                            double distanceMeters) {
        if (distanceMeters == 0.0) {
            return true;
        }
        double angleFromHeading = StrictMath.atan2(
                Math.abs(offset.dot(leftDirection)), offset.dot(headingDirection));
        double halfFan = Math.toRadians(sonar.fieldOfViewDegrees()) / 2;
        return angleFromHeading <= halfFan + ANGLE_TOLERANCE_RADIANS;
    }

    /** From the drone to the point, on the horizontal plane: the seabed is flat in Step 2. */
    private static Vector3D horizontalOffset(Vector3D dronePosition, Vector3D point) {
        return new Vector3D(point.x() - dronePosition.x(), 0, point.z() - dronePosition.z());
    }
}
