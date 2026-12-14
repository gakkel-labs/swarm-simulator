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

    private SensorDetection() {
    }

    /**
     * The chance that the sensor sees the wreck when the drone moved from {@code startPosition}
     * to {@code end} in this step: 0 when the wreck is out of its sight.
     */
    public static double chance(
            SearchSensor sensor, Vector3D startPosition, DronePose end, Vector3D wreckPosition) {
        return new SensorSweep(sensor, startPosition, end).chanceAt(wreckPosition);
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
                    new SensorSweep(forward, end.position(), end).isWithinRange(wreckPosition);
        };
    }
}
