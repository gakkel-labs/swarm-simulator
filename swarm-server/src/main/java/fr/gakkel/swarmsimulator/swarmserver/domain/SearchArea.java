package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The search area of a mission, seen from above: a rectangle facing North, from its south-west
 * corner. The operator chooses it: it comes from the mission, never from the engine (ADR-0011).
 * Its origin in latitude / longitude and other shapes come with the nautical chart (#182).
 *
 * <p>A value object: no id, never changes, two search areas with the same sizes are the same.
 *
 * @param widthEastMeters   the size towards the East, in metres
 * @param lengthNorthMeters the size towards the North, in metres
 */
public record SearchArea(double widthEastMeters, double lengthNorthMeters) {

    private static final double SQUARE_METERS_PER_SQUARE_KILOMETER = 1_000_000.0;

    public SearchArea {
        List<String> problems = new ArrayList<>();
        sizeProblem(widthEastMeters).ifPresent(problem -> problems.add("width " + problem));
        sizeProblem(lengthNorthMeters).ifPresent(problem -> problems.add("length " + problem));
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("search area " + String.join(", ", problems));
        }
    }

    /**
     * The rule of one size of a search area: empty when {@code meters} is a valid size, otherwise
     * the wrong value and what is expected. The reader of the mission file uses it to name the
     * field in error (#161).
     */
    public static Optional<String> sizeProblem(double meters) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(meters > 0) || Double.isInfinite(meters)) {
            return Optional.of(PlainNumbers.of(meters)
                    + " is not valid, expected a length in metres above 0");
        }
        return Optional.empty();
    }

    public double areaSquareKilometers() {
        return widthEastMeters * lengthNorthMeters / SQUARE_METERS_PER_SQUARE_KILOMETER;
    }

    /** For logs and messages: "7000 x 5000 m" (East x North). */
    @Override
    public String toString() {
        return meters(widthEastMeters) + " x " + meters(lengthNorthMeters) + " m";
    }

    private static String meters(double value) {
        return PlainNumbers.of(value);
    }

}
