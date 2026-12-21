package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The search pattern chosen in a fleet configuration, with its own settings. It says which
 * pattern and how it is tuned; the simulation builds a new {@code SearchPattern} from it for
 * each run, with a random generator taken from that run's seed.
 *
 * <p>The list is sealed: when a new pattern is added, the compiler
 * shows every {@code switch} that must handle it.
 */
public sealed interface SearchPatternSettings {

    /** Free flocking, tuned by the Boids weights and radii. */
    record Boids(BoidsConfig config) implements SearchPatternSettings {

        public Boids {
            Objects.requireNonNull(config, "config");
        }
    }

    /**
     * Parallel lines, back and forth (#156, ADR-0017).
     *
     * @param lineSpacing   the distances between the lines
     * @param lineDirection the way the lines go (#225), or empty to choose it from the search
     *                      area and the number of drones
     */
    record Lawnmower(LineSpacing lineSpacing, Optional<LineDirection> lineDirection)
            implements SearchPatternSettings {

        public Lawnmower {
            Objects.requireNonNull(lineSpacing, "lineSpacing");
            Objects.requireNonNull(lineDirection, "lineDirection");
        }

        /** The lawnmower with these lines, in the direction chosen for each mission. */
        public Lawnmower(LineSpacing lineSpacing) {
            this(lineSpacing, Optional.empty());
        }

        /**
         * The default lawnmower for these drones. With several models, it takes the smallest of
         * each distance, so the lines are never too far apart for one of them. Two side-scan
         * sonars with very different blind gaps may still need a spacing chosen by hand.
         */
        public static Lawnmower fittedTo(List<DroneGroup> droneGroups) {
            return new Lawnmower(droneGroups.stream()
                    .map(group -> LineSpacing.forSensor(group.specification().searchSensor()))
                    .reduce(LineSpacing::closest)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "a lawnmower needs at least one drone group")));
        }
    }

    /**
     * The lines of the lawnmower, but each drone keeps its distance from its neighbors and their
     * strips spread out when one is gone (#233, ADR-0019).
     *
     * @param lineSpacing             the distances between the lines
     * @param silenceBeforeForgetting how long a drone stays silent before its neighbors take its
     *                                place
     * @param lineDirection           the way the lines go (#250), or empty to choose it like
     *                                the lawnmower does
     */
    record SpreadLawnmower(LineSpacing lineSpacing, Duration silenceBeforeForgetting,
                           Optional<LineDirection> lineDirection)
            implements SearchPatternSettings {

        /**
         * The wait before the drones spread out (#233): longer than a stop at the surface to get
         * a position, shorter than the search.
         */
        public static final Duration DEFAULT_SILENCE = Duration.ofMinutes(30);

        public SpreadLawnmower {
            Objects.requireNonNull(lineSpacing, "lineSpacing");
            Objects.requireNonNull(silenceBeforeForgetting, "silenceBeforeForgetting");
            Objects.requireNonNull(lineDirection, "lineDirection");
            if (silenceBeforeForgetting.isNegative() || silenceBeforeForgetting.isZero()) {
                throw new IllegalArgumentException("the wait before forgetting a drone must be"
                        + " positive, got " + silenceBeforeForgetting);
            }
        }

        /** The spread lawnmower with these lines, in the direction chosen for each mission. */
        public SpreadLawnmower(LineSpacing lineSpacing, Duration silenceBeforeForgetting) {
            this(lineSpacing, silenceBeforeForgetting, Optional.empty());
        }

        /**
         * The spread lawnmower with the lines of {@link Lawnmower#fittedTo} and the default wait.
         */
        public static SpreadLawnmower fittedTo(List<DroneGroup> droneGroups) {
            return new SpreadLawnmower(Lawnmower.fittedTo(droneGroups).lineSpacing(),
                    DEFAULT_SILENCE);
        }
    }

    /**
     * The ant colony (#157, ADR-0020): each drone keeps its own map of the places searched,
     * filled with its own track and the legs the others announce, and avoids the marks.
     *
     * @param cellMeters       the size of a cell of the map of each drone
     * @param seenBand         what the sensor sees on each side of the track, where the drones
     *                         mark their maps
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none
     * @param markHalfLife     how long a mark "searched" takes to fade by half, empty for never
     *                         (the default: a wreck does not move, ADR-0021)
     */
    record AntColony(double cellMeters, SeenBand seenBand, double minimumLegMeters,
                     Optional<Duration> markHalfLife)
            implements SearchPatternSettings {

        /**
         * The shortest straight leg of a drone with a side-scan sonar: its image is only good
         * when it goes straight. 300 m is about 3 min at 1.5 m/s; our choice, to tune later.
         */
        public static final double SIDE_SCAN_MINIMUM_LEG_METERS = 300;

        public AntColony {
            // "!(x > 0)" also refuses NaN, which fails every comparison.
            if (!(cellMeters > 0) || !Double.isFinite(cellMeters)) {
                throw new IllegalArgumentException("the cell size must be > 0 m, got "
                        + cellMeters);
            }
            Objects.requireNonNull(seenBand, "seenBand");
            if (!(minimumLegMeters >= 0) || !Double.isFinite(minimumLegMeters)) {
                throw new IllegalArgumentException("the minimum leg must be >= 0 m, got "
                        + minimumLegMeters);
            }
            requireHalfLife(markHalfLife);
        }

        /**
         * The ant colony for these drones: the band all their sensors see, cells as wide as that
         * band and the longest minimum leg of their sensors, with marks that never fade.
         */
        public static AntColony fittedTo(List<DroneGroup> droneGroups) {
            SeenBand band = droneGroups.stream()
                    .map(group -> SeenBand.forSensor(group.specification().searchSensor()))
                    .reduce(SeenBand::closest)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "an ant colony needs at least one drone group"));
            double minimumLeg = droneGroups.stream()
                    .mapToDouble(group -> minimumLegFor(group.specification().searchSensor()))
                    .max()
                    .orElseThrow();
            return new AntColony(band.widthMeters(), band, minimumLeg, Optional.empty());
        }

        /** The same, with marks that fade by half every {@code markHalfLife}. */
        public AntColony withMarkHalfLife(Optional<Duration> markHalfLife) {
            return new AntColony(cellMeters, seenBand, minimumLegMeters, markHalfLife);
        }

        private static double minimumLegFor(SearchSensor sensor) {
            return switch (sensor) {
                case SearchSensor.SideScanSonar sideScan -> SIDE_SCAN_MINIMUM_LEG_METERS;
                case SearchSensor.ForwardImagingSonar forward -> 0;
            };
        }
    }

    /**
     * The ant colony + Boids (#159, ADR-0021): the drones flock with the Boids rules, and the
     * marks of the ant colony are one more force, which pushes each drone towards the places it
     * believes not searched yet.
     *
     * @param boids      the Boids weights and radii
     * @param markWeight the weight of the mark force, next to the Boids weights: 0 for Boids
     *                   alone
     * @param cellMeters the size of a cell of the map of each drone
     * @param seenBand   what the sensor sees on each side of the track, where the drones mark
     *                   their maps
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none: the
     *                         heading of the marks is kept at least that long
     * @param markHalfLife     how long a mark "searched" takes to fade by half, empty for never
     */
    record AntColonyBoids(BoidsConfig boids, double markWeight, double cellMeters,
                          SeenBand seenBand, double minimumLegMeters,
                          Optional<Duration> markHalfLife)
            implements SearchPatternSettings {

        /**
         * Close to the separation weight of Boids (1.8): the marks count as much as keeping
         * apart. Our first choice, measured in ADR-0021.
         */
        public static final double DEFAULT_MARK_WEIGHT = 2;

        public AntColonyBoids {
            Objects.requireNonNull(boids, "boids");
            // "!(x >= 0)" also refuses NaN, which fails every comparison.
            if (!(markWeight >= 0) || !Double.isFinite(markWeight)) {
                throw new IllegalArgumentException("the mark weight must be >= 0, got "
                        + markWeight);
            }
            if (!(cellMeters > 0) || !Double.isFinite(cellMeters)) {
                throw new IllegalArgumentException("the cell size must be > 0 m, got "
                        + cellMeters);
            }
            Objects.requireNonNull(seenBand, "seenBand");
            if (!(minimumLegMeters >= 0) || !Double.isFinite(minimumLegMeters)) {
                throw new IllegalArgumentException("the minimum leg must be >= 0 m, got "
                        + minimumLegMeters);
            }
            requireHalfLife(markHalfLife);
        }

        /**
         * The ant colony + Boids for these drones: the maps of {@link AntColony#fittedTo}, the
         * Boids settings given and the default mark weight.
         */
        public static AntColonyBoids fittedTo(BoidsConfig boids, List<DroneGroup> droneGroups) {
            return fittedTo(boids, DEFAULT_MARK_WEIGHT, droneGroups);
        }

        /** The same, with the mark weight chosen by the operator. */
        public static AntColonyBoids fittedTo(BoidsConfig boids, double markWeight,
                                              List<DroneGroup> droneGroups) {
            AntColony antColony = AntColony.fittedTo(droneGroups);
            return new AntColonyBoids(boids, markWeight, antColony.cellMeters(),
                    antColony.seenBand(), antColony.minimumLegMeters(), Optional.empty());
        }

        /** The same, with marks that fade by half every {@code markHalfLife}. */
        public AntColonyBoids withMarkHalfLife(Optional<Duration> markHalfLife) {
            return new AntColonyBoids(boids, markWeight, cellMeters, seenBand, minimumLegMeters,
                    markHalfLife);
        }
    }

    private static void requireHalfLife(Optional<Duration> markHalfLife) {
        Objects.requireNonNull(markHalfLife, "markHalfLife");
        markHalfLife.ifPresent(halfLife -> {
            if (halfLife.isNegative() || halfLife.isZero()) {
                throw new IllegalArgumentException(
                        "the half-life of a mark must be positive, got " + halfLife);
            }
        });
    }
}
