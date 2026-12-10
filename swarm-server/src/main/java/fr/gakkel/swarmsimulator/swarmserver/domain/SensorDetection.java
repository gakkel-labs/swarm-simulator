package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * The chance that a drone's search sensor detects the wreck during one step (#179, ADR-0011).
 *
 * <p>A domain service: the rule needs the sensor, the drone and the wreck together, so it fits in
 * none of them alone. Distances are taken on the horizontal plane, as on the swath drawings of
 * ADR-0011: the seabed is flat in Step 2.
 *
 * <p>Each sensor gives one chance per look, not one per step, so the result does not depend on
 * the length of a step:
 *
 * <ul>
 *   <li>side-scan sonar: the beam is a line across the drone; the wreck gets a chance in the step
 *       where this line crosses it, from the band of the catalog (nadir gap, range, curve);
 *   <li>forward imaging sonar: a fan in front of the drone; the wreck gets a chance in the step
 *       where it comes into the fan, by a move or a turn of the drone.
 * </ul>
 */
public final class SensorDetection {

    /** Room for rounding when the wreck is exactly on the edge of a fan. */
    private static final double ANGLE_TOLERANCE_RADIANS = 1e-9;

    private SensorDetection() {
    }

    /**
     * The chance that the sensor detects the wreck during the step from {@code start} to
     * {@code end}: 0 when the wreck got no new look in this step.
     */
    public static double chance(
            SearchSensor sensor, DronePose start, DronePose end, Vector3D wreckPosition) {
        return switch (sensor) {
            case SearchSensor.SideScanSonar sideScan ->
                    sideScanChance(sideScan, start, end, wreckPosition);
            case SearchSensor.ForwardImagingSonar forward ->
                    forwardImagingChance(forward, start, end, wreckPosition);
        };
    }

    private static double sideScanChance(
            SearchSensor.SideScanSonar sonar, DronePose start, DronePose end, Vector3D wreck) {
        boolean aheadAtStart = alongTrackMeters(start, wreck) > 0;
        boolean reachedAtEnd = alongTrackMeters(end, wreck) <= 0;
        if (!(aheadAtStart && reachedAtEnd)) {
            return 0.0;
        }
        double sideMeters = Math.abs(acrossTrackMeters(end, wreck));
        return sonar.detectionCurve().chanceAt(
                sideMeters, sonar.nadirHalfWidthMeters(), sonar.rangePerSideMeters());
    }

    private static double forwardImagingChance(
            SearchSensor.ForwardImagingSonar sonar, DronePose start, DronePose end, Vector3D wreck) {
        if (isInFan(sonar, start, wreck) || !isInFan(sonar, end, wreck)) {
            return 0.0;
        }
        return sonar.detectionCurve().chanceAt(
                horizontalDistanceMeters(end, wreck), 0.0, sonar.rangeMeters());
    }

    private static boolean isInFan(
            SearchSensor.ForwardImagingSonar sonar, DronePose pose, Vector3D wreck) {
        double distanceMeters = horizontalDistanceMeters(pose, wreck);
        if (distanceMeters > sonar.rangeMeters()) {
            return false;
        }
        if (distanceMeters == 0.0) {
            return true;
        }
        double angleFromHeading = Math.atan2(
                Math.abs(acrossTrackMeters(pose, wreck)), alongTrackMeters(pose, wreck));
        double halfFan = Math.toRadians(sonar.fieldOfViewDegrees()) / 2;
        return angleFromHeading <= halfFan + ANGLE_TOLERANCE_RADIANS;
    }

    /** How far ahead of the drone the wreck is, along its heading (negative: behind). */
    private static double alongTrackMeters(DronePose pose, Vector3D wreck) {
        double toEast = wreck.x() - pose.position().x();
        double toNorth = wreck.z() - pose.position().z();
        return toEast * Math.cos(pose.headingRadians()) + toNorth * Math.sin(pose.headingRadians());
    }

    /** How far to the side of the drone's track the wreck is (left positive, right negative). */
    private static double acrossTrackMeters(DronePose pose, Vector3D wreck) {
        double toEast = wreck.x() - pose.position().x();
        double toNorth = wreck.z() - pose.position().z();
        return toNorth * Math.cos(pose.headingRadians()) - toEast * Math.sin(pose.headingRadians());
    }

    private static double horizontalDistanceMeters(DronePose pose, Vector3D wreck) {
        return Math.hypot(wreck.x() - pose.position().x(), wreck.z() - pose.position().z());
    }
}
