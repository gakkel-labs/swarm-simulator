package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * The chance that a drone's search sensor sees the wreck at the end of one step (#179,
 * ADR-0011).
 *
 * <p>A domain service: the rule needs the sensor, the drone and the wreck together, so it fits in
 * none of them alone. Distances to the side and ahead are taken on the horizontal plane, as on the
 * swath drawings of ADR-0011: the seabed is flat in Step 2. The wreck must also be within the
 * sensor range in height: a drone high in the water column sees nothing on the seabed.
 *
 * <ul>
 *   <li>side-scan sonar: the beam is a line across the drone. The wreck has a chance in the step
 *       where the drone's move takes this line over it, from the band of the catalog (nadir gap,
 *       range, curve). A turn on the spot is not a pass: no seabed went under the drone;
 *   <li>forward imaging sonar: a fan in front of the drone. The wreck has a chance in every step
 *       it is in the fan, from the curve at its distance. {@link SensorLook} turns these steps
 *       into one chance per look, and the look lasts while the wreck is within range
 *       ({@link #keepsLooking}).
 * </ul>
 */
public final class SensorDetection {

    /** Room for rounding when the wreck is exactly on the edge of a fan. */
    private static final double ANGLE_TOLERANCE_RADIANS = 1e-9;

    private SensorDetection() {
    }

    /**
     * The chance that the sensor sees the wreck when the drone moved from {@code startPosition}
     * to {@code end} in this step: 0 when the wreck is out of its sight.
     */
    public static double chance(
            SearchSensor sensor, Vector3D startPosition, DronePose end, Vector3D wreckPosition) {
        if (!isWithinHeightReach(sensor, end, wreckPosition)) {
            return 0.0;
        }
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan ->
                    sideScanChance(sideScan, startPosition, end, wreckPosition);
            case SearchSensor.ForwardImagingSonar forward ->
                    forwardImagingChance(forward, end, wreckPosition);
        };
    }

    /**
     * Whether a look of the sensor at the wreck goes on, in a step where the sensor had no chance
     * to see it. A forward imaging sonar keeps looking while the wreck is within its range: a fan
     * that swings off the wreck and back does not give a new chance. For a side-scan sonar, each
     * pass of the beam is a look of its own.
     */
    public static boolean keepsLooking(SearchSensor sensor, DronePose end, Vector3D wreckPosition) {
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan -> false;
            case SearchSensor.ForwardImagingSonar forward ->
                    isWithinHeightReach(forward, end, wreckPosition)
                            && horizontalOffset(end, wreckPosition).magnitude()
                                    <= forward.rangeMeters();
        };
    }

    private static boolean isWithinHeightReach(SearchSensor sensor, DronePose end,
                                               Vector3D wreck) {
        return Math.abs(wreck.y() - end.position().y()) <= sensor.maxRangeMeters();
    }

    // Both ends of the step are measured along the end heading: only a move of the drone, not a
    // turn, takes the beam across the wreck. The move may go backwards (pushed back by a wall):
    // the beam still went over the wreck.
    private static double sideScanChance(SearchSensor.SideScanSonar sonar, Vector3D startPosition,
                                         DronePose end, Vector3D wreck) {
        DronePose start = new DronePose(startPosition, end.headingRadians());
        boolean aheadAtStart = alongTrackMeters(start, wreck) > 0;
        boolean aheadAtEnd = alongTrackMeters(end, wreck) > 0;
        if (aheadAtStart == aheadAtEnd) {
            return 0.0;
        }
        double sideMeters = Math.abs(acrossTrackMeters(end, wreck));
        return sonar.detectionCurve().chanceAt(
                sideMeters, sonar.nadirHalfWidthMeters(), sonar.rangePerSideMeters());
    }

    private static double forwardImagingChance(SearchSensor.ForwardImagingSonar sonar,
                                               DronePose end, Vector3D wreck) {
        double distanceMeters = horizontalOffset(end, wreck).magnitude();
        if (distanceMeters > sonar.rangeMeters() || !isInFan(sonar, end, wreck, distanceMeters)) {
            return 0.0;
        }
        return sonar.detectionCurve().chanceAt(distanceMeters, 0.0, sonar.rangeMeters());
    }

    private static boolean isInFan(SearchSensor.ForwardImagingSonar sonar, DronePose pose,
                                   Vector3D wreck, double distanceMeters) {
        if (distanceMeters == 0.0) {
            return true;
        }
        double angleFromHeading = StrictMath.atan2(
                Math.abs(acrossTrackMeters(pose, wreck)), alongTrackMeters(pose, wreck));
        double halfFan = Math.toRadians(sonar.fieldOfViewDegrees()) / 2;
        return angleFromHeading <= halfFan + ANGLE_TOLERANCE_RADIANS;
    }

    /** How far ahead of the drone the wreck is, along its heading (negative: behind). */
    private static double alongTrackMeters(DronePose pose, Vector3D wreck) {
        return horizontalOffset(pose, wreck).dot(pose.headingDirection());
    }

    /** How far to the side of the drone's track the wreck is (left positive, right negative). */
    private static double acrossTrackMeters(DronePose pose, Vector3D wreck) {
        return horizontalOffset(pose, wreck).dot(pose.leftDirection());
    }

    /** From the drone to the wreck, on the horizontal plane: the seabed is flat in Step 2. */
    private static Vector3D horizontalOffset(DronePose pose, Vector3D wreck) {
        Vector3D offset = wreck.subtract(pose.position());
        return new Vector3D(offset.x(), 0, offset.z());
    }
}
