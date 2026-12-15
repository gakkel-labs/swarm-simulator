package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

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
     * @param lineSpacing the distances between the lines
     */
    record Lawnmower(LineSpacing lineSpacing) implements SearchPatternSettings {

        public Lawnmower {
            Objects.requireNonNull(lineSpacing, "lineSpacing");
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
     */
    record SpreadLawnmower(LineSpacing lineSpacing, Duration silenceBeforeForgetting)
            implements SearchPatternSettings {

        /**
         * The wait before the drones spread out (#233): longer than a stop at the surface to get
         * a position, shorter than the search.
         */
        public static final Duration DEFAULT_SILENCE = Duration.ofMinutes(30);

        public SpreadLawnmower {
            Objects.requireNonNull(lineSpacing, "lineSpacing");
            Objects.requireNonNull(silenceBeforeForgetting, "silenceBeforeForgetting");
            if (silenceBeforeForgetting.isNegative() || silenceBeforeForgetting.isZero()) {
                throw new IllegalArgumentException("the wait before forgetting a drone must be"
                        + " positive, got " + silenceBeforeForgetting);
            }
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
     * filled with its own track and the positions the others tell it, and avoids the marks.
     *
     * @param cellMeters       the size of a cell of the map of each drone
     * @param seenBand         what the sensor sees on each side of the track, where the drones
     *                         mark their maps
     * @param minimumLegMeters the shortest straight leg the sensor needs, 0 for none
     * @param halfLife         how long a mark takes to fade by half
     * @param messageInterval  how often a drone tells its position to the others
     */
    record AntColony(double cellMeters, SeenBand seenBand, double minimumLegMeters,
                     Duration halfLife, Duration messageInterval)
            implements SearchPatternSettings {

        /**
         * The shortest straight leg of a drone with a side-scan sonar: its image is only good
         * when it goes straight. 300 m is about 3 min at 1.5 m/s; our choice, to tune later.
         */
        public static final double SIDE_SCAN_MINIMUM_LEG_METERS = 300;
        /** Longer than one pass over the search area by the fleet, shorter than the mission. */
        public static final Duration DEFAULT_HALF_LIFE = Duration.ofHours(6);
        /**
         * About 5 bytes every 2 min per drone: 7 bit/s for 20 drones, inside the 10 to 100 bit/s
         * of the acoustic messages of research trials (ADR-0019).
         */
        public static final Duration DEFAULT_MESSAGE_INTERVAL = Duration.ofMinutes(2);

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
            requirePositive(halfLife, "the half-life of a mark");
            requirePositive(messageInterval, "the interval between two messages");
        }

        /**
         * The ant colony for these drones: the band all their sensors see, cells as wide as that
         * band, the longest minimum leg of their sensors and the default times.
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
            return new AntColony(band.widthMeters(), band, minimumLeg, DEFAULT_HALF_LIFE,
                    DEFAULT_MESSAGE_INTERVAL);
        }

        private static double minimumLegFor(SearchSensor sensor) {
            return switch (sensor) {
                case SearchSensor.SideScanSonar sideScan -> SIDE_SCAN_MINIMUM_LEG_METERS;
                case SearchSensor.ForwardImagingSonar forward -> 0;
            };
        }

        private static void requirePositive(Duration duration, String name) {
            Objects.requireNonNull(duration, name);
            if (duration.isNegative() || duration.isZero()) {
                throw new IllegalArgumentException(name + " must be positive, got " + duration);
            }
        }
    }
}
