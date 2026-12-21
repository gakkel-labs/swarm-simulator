package fr.gakkel.swarmsimulator.swarmserver.domain;


import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One version of a search pattern that an evaluation plan tries (#239): Boids with one set of
 * weights, the lawnmower with one line spacing… Each version is tried with every fleet of the
 * plan. What depends on the fleet (the cells of the ant colonies, a spacing fitted to the sonars)
 * is computed when the fleet is known.
 *
 * <p>A value object: no id, never changes. The name is only for the operator, to read the
 * results: two versions with the same settings are tried once, whatever their names.
 */
public sealed interface SearchPatternVersion {

    /** The name the operator gave, shown in the results, or empty. */
    Optional<String> name();

    /** The same version with no name, to compare the settings alone. */
    SearchPatternVersion withoutName();

    /** The settings of this version for a fleet of {@code groups}. */
    SearchPatternSettings fittedTo(List<DroneGroup> groups);

    /** True when both versions try the same settings, whatever their names. */
    default boolean sameSettings(SearchPatternVersion other) {
        return withoutName().equals(other.withoutName());
    }

    /**
     * Boids with one set of weights and radii.
     *
     * @param boids the weights and radii
     */
    record Boids(Optional<String> name, BoidsConfig boids) implements SearchPatternVersion {

        public Boids {
            checkName(name);
            Objects.requireNonNull(boids, "boids");
        }

        @Override
        public SearchPatternVersion withoutName() {
            return new Boids(Optional.empty(), boids);
        }

        @Override
        public SearchPatternSettings fittedTo(List<DroneGroup> groups) {
            return new SearchPatternSettings.Boids(boids);
        }
    }

    /**
     * The lawnmower (#156).
     *
     * @param lineSpacing   the distances between the lines, or empty for the ones that fit the
     *                      sonars of each fleet
     * @param lineDirection the way the lines go (#225), or empty to choose it for each mission
     */
    record Lawnmower(Optional<String> name, Optional<LineSpacing> lineSpacing,
                     Optional<LineDirection> lineDirection) implements SearchPatternVersion {

        public Lawnmower {
            checkName(name);
            Objects.requireNonNull(lineSpacing, "lineSpacing");
            Objects.requireNonNull(lineDirection, "lineDirection");
        }

        /** The lawnmower with the line direction chosen for each mission. */
        public Lawnmower(Optional<String> name, Optional<LineSpacing> lineSpacing) {
            this(name, lineSpacing, Optional.empty());
        }

        @Override
        public SearchPatternVersion withoutName() {
            return new Lawnmower(Optional.empty(), lineSpacing, lineDirection);
        }

        @Override
        public SearchPatternSettings fittedTo(List<DroneGroup> groups) {
            LineSpacing spacing = lineSpacing.orElseGet(
                    () -> SearchPatternSettings.Lawnmower.fittedTo(groups).lineSpacing());
            return new SearchPatternSettings.Lawnmower(spacing, lineDirection);
        }
    }

    /**
     * The spread lawnmower (#233).
     *
     * @param lineSpacing   the distances between the lines, or empty for the ones that fit the
     *                      sonars of each fleet
     * @param lineDirection the way the lines go (#250), or empty to choose it for each mission
     */
    record SpreadLawnmower(Optional<String> name, Optional<LineSpacing> lineSpacing,
                           Optional<LineDirection> lineDirection)
            implements SearchPatternVersion {

        public SpreadLawnmower {
            checkName(name);
            Objects.requireNonNull(lineSpacing, "lineSpacing");
            Objects.requireNonNull(lineDirection, "lineDirection");
        }

        /** The spread lawnmower with the line direction chosen for each mission. */
        public SpreadLawnmower(Optional<String> name, Optional<LineSpacing> lineSpacing) {
            this(name, lineSpacing, Optional.empty());
        }

        @Override
        public SearchPatternVersion withoutName() {
            return new SpreadLawnmower(Optional.empty(), lineSpacing, lineDirection);
        }

        @Override
        public SearchPatternSettings fittedTo(List<DroneGroup> groups) {
            LineSpacing spacing = lineSpacing.orElseGet(
                    () -> SearchPatternSettings.Lawnmower.fittedTo(groups).lineSpacing());
            return new SearchPatternSettings.SpreadLawnmower(spacing,
                    SearchPatternSettings.SpreadLawnmower.DEFAULT_SILENCE, lineDirection);
        }
    }

    /**
     * The ant colony (#157).
     *
     * @param markHalfLife how long a mark "searched" takes to fade by half, empty for never
     */
    record AntColony(Optional<String> name, Optional<Duration> markHalfLife)
            implements SearchPatternVersion {

        public AntColony {
            checkName(name);
            checkHalfLife(markHalfLife);
        }

        @Override
        public SearchPatternVersion withoutName() {
            return new AntColony(Optional.empty(), markHalfLife);
        }

        @Override
        public SearchPatternSettings fittedTo(List<DroneGroup> groups) {
            return SearchPatternSettings.AntColony.fittedTo(groups).withMarkHalfLife(markHalfLife);
        }
    }

    /**
     * The ant colony + Boids (#159).
     *
     * @param boids        the weights and radii of Boids
     * @param markWeight   the weight of the marks next to the Boids weights, at least 0
     * @param markHalfLife how long a mark "searched" takes to fade by half, empty for never
     */
    record AntColonyBoids(Optional<String> name, BoidsConfig boids, double markWeight,
                          Optional<Duration> markHalfLife) implements SearchPatternVersion {

        public AntColonyBoids {
            checkName(name);
            Objects.requireNonNull(boids, "boids");
            markWeightProblem(markWeight).ifPresent(problem -> {
                throw new IllegalArgumentException("markWeight " + problem);
            });
            checkHalfLife(markHalfLife);
        }

        /** Empty when {@code weight} is a valid weight of the marks, otherwise what is wrong. */
        public static Optional<String> markWeightProblem(double weight) {
            // "!(x >= 0)" also rejects NaN, which fails every comparison.
            if (!(weight >= 0) || Double.isInfinite(weight)) {
                return Optional.of(weight + " is not valid, expected a weight of at least 0");
            }
            return Optional.empty();
        }

        @Override
        public SearchPatternVersion withoutName() {
            return new AntColonyBoids(Optional.empty(), boids, markWeight, markHalfLife);
        }

        @Override
        public SearchPatternSettings fittedTo(List<DroneGroup> groups) {
            return SearchPatternSettings.AntColonyBoids.fittedTo(boids, markWeight, groups)
                    .withMarkHalfLife(markHalfLife);
        }
    }

    private static void checkName(Optional<String> name) {
        Objects.requireNonNull(name, "name");
        if (name.filter(String::isBlank).isPresent()) {
            throw new IllegalArgumentException("the name of a version must not be blank");
        }
    }

    private static void checkHalfLife(Optional<Duration> markHalfLife) {
        Objects.requireNonNull(markHalfLife, "markHalfLife");
        if (markHalfLife.filter(halfLife -> halfLife.isNegative() || halfLife.isZero())
                .isPresent()) {
            throw new IllegalArgumentException("the half-life of the marks must be above 0, got "
                    + markHalfLife.get());
        }
    }
}
