package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requireNotNegative;
import static fr.gakkel.swarmsimulator.swarmserver.domain.SpecificationChecks.requirePositive;

/**
 * A sensor that sees a strip of the seabed and creates contacts (ADR-0011, section 4).
 *
 * <p>The list is sealed: Step 2 has the side-scan sonar of the torpedo drones and the forward
 * imaging sonar of the small 4-thruster drones (#196). When a new search sensor comes (synthetic
 * aperture sonar, magnetometer, camera...), the compiler shows every {@code switch} that must
 * handle it.
 */
public sealed interface SearchSensor {

    /**
     * How far from the drone the sensor can detect something, in meters: one side of a side-scan
     * sonar, the range of a forward imaging sonar. The shape of what each sensor sees, and the
     * chance it detects the wreck there, are in {@link SensorDetection} (#179).
     */
    double maxRangeMeters();

    /**
     * How wide a strip of seabed the sensor sees across the track of the drone, at its range
     * (#245). Two drones closer than this see part of the same seabed: Boids keeps them apart by
     * this width.
     */
    double swathWidthMeters();

    /**
     * A side-scan sonar: a strip of seabed on each side of the drone, with a gap right under it.
     *
     * @param rangePerSideMeters              the range of one side
     * @param nadirHalfWidthMeters            half the width of the gap under the drone (the
     *                                        nadir); 0 means no gap
     * @param detectionCurve                  the chance of detection across the swath
     * @param falseContactsPerSquareKilometer false contacts per km² of seabed swept
     */
    record SideScanSonar(
            double rangePerSideMeters,
            double nadirHalfWidthMeters,
            DetectionCurve detectionCurve,
            double falseContactsPerSquareKilometer) implements SearchSensor {

        public SideScanSonar {
            requirePositive("rangePerSideMeters", rangePerSideMeters);
            requireNotNegative("nadirHalfWidthMeters", nadirHalfWidthMeters);
            if (nadirHalfWidthMeters >= rangePerSideMeters) {
                throw new IllegalArgumentException("nadirHalfWidthMeters (" + nadirHalfWidthMeters
                        + ") must be smaller than rangePerSideMeters (" + rangePerSideMeters + ")");
            }
            Objects.requireNonNull(detectionCurve, "detectionCurve");
            double fullUntil = detectionCurve.fullProbabilityUntilMeters();
            if (fullUntil <= nadirHalfWidthMeters || fullUntil > rangePerSideMeters) {
                throw new IllegalArgumentException("fullProbabilityUntilMeters (" + fullUntil
                        + ") must be between nadirHalfWidthMeters (" + nadirHalfWidthMeters
                        + ") and rangePerSideMeters (" + rangePerSideMeters + ")");
            }
            requireNotNegative("falseContactsPerSquareKilometer", falseContactsPerSquareKilometer);
        }

        @Override
        public double maxRangeMeters() {
            return rangePerSideMeters;
        }

        /** Both sides: the gap under the drone is between them, inside the swath. */
        @Override
        public double swathWidthMeters() {
            return 2 * rangePerSideMeters;
        }
    }

    /**
     * A forward imaging sonar: an acoustic image of a fan of seabed in front of the drone, wide
     * but with no gap under it (Oculus M750d: 130 degrees, up to 120 m, #196). A drone that
     * turns on the spot can sweep it all around itself.
     *
     * @param rangeMeters                     how far in front of the drone it sees
     * @param fieldOfViewDegrees              how wide the fan is, at most a full turn
     * @param detectionCurve                  the chance of detection with the distance: full
     *                                        from the drone to {@code fullProbabilityUntilMeters},
     *                                        then a straight drop to 0 at the range
     * @param falseContactsPerSquareKilometer false contacts per km² of seabed swept
     */
    record ForwardImagingSonar(
            double rangeMeters,
            double fieldOfViewDegrees,
            DetectionCurve detectionCurve,
            double falseContactsPerSquareKilometer) implements SearchSensor {

        private static final double FULL_TURN_DEGREES = 360.0;
        private static final double QUARTER_TURN_DEGREES = 90.0;

        public ForwardImagingSonar {
            requirePositive("rangeMeters", rangeMeters);
            requirePositive("fieldOfViewDegrees", fieldOfViewDegrees);
            if (fieldOfViewDegrees > FULL_TURN_DEGREES) {
                throw new IllegalArgumentException("fieldOfViewDegrees must be <= "
                        + FULL_TURN_DEGREES + ", got " + fieldOfViewDegrees);
            }
            Objects.requireNonNull(detectionCurve, "detectionCurve");
            double fullUntil = detectionCurve.fullProbabilityUntilMeters();
            if (fullUntil > rangeMeters) {
                throw new IllegalArgumentException("fullProbabilityUntilMeters (" + fullUntil
                        + ") must not be beyond rangeMeters (" + rangeMeters + ")");
            }
            requireNotNegative("falseContactsPerSquareKilometer", falseContactsPerSquareKilometer);
        }

        @Override
        public double maxRangeMeters() {
            return rangeMeters;
        }

        /**
         * The width of the fan at its range. A fan wider than a half turn is as wide as two
         * ranges: what it sees behind the drone is not wider.
         */
        @Override
        public double swathWidthMeters() {
            double halfFanDegrees = Math.min(fieldOfViewDegrees / 2, QUARTER_TURN_DEGREES);
            return 2 * rangeMeters * StrictMath.sin(Math.toRadians(halfFanDegrees));
        }
    }
}
