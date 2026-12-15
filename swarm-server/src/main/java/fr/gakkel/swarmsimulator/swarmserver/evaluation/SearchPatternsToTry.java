package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The search patterns the optimizer tries, chosen by the operator (#227): Boids, the lawnmower,
 * or both, and for the lawnmower the line spacings of some drone models.
 *
 * <p>A value object: no id, never changes.
 *
 * @param boids               the Boids settings, or empty to try no Boids
 * @param lawnmower           true to try the lawnmower
 * @param lineSpacingsByModel for a drone model named here, the only line spacings to try; the
 *                            other models get the spacings computed from their sonar
 */
public record SearchPatternsToTry(Optional<BoidsConfig> boids, boolean lawnmower,
                                  Map<String, List<LineSpacing>> lineSpacingsByModel) {

    public SearchPatternsToTry {
        Objects.requireNonNull(boids, "boids");
        Objects.requireNonNull(lineSpacingsByModel, "lineSpacingsByModel");
        if (boids.isEmpty() && !lawnmower) {
            throw new IllegalArgumentException("the optimizer needs at least one search pattern");
        }
        if (!lawnmower && !lineSpacingsByModel.isEmpty()) {
            throw new IllegalArgumentException("line spacings are only for the lawnmower, which"
                    + " is not tried");
        }
        Map<String, List<LineSpacing>> copy = new LinkedHashMap<>();
        lineSpacingsByModel.forEach((model, spacings) -> {
            if (spacings.isEmpty()) {
                throw new IllegalArgumentException(
                        "drone model '" + model + "' needs at least one line spacing to try");
            }
            if (Set.copyOf(spacings).size() != spacings.size()) {
                throw new IllegalArgumentException("a line spacing of drone model '" + model
                        + "' is given twice in " + spacings + ": the same fleets would be scored"
                        + " twice");
            }
            copy.put(model, List.copyOf(spacings));
        });
        // Keeps the order of the models, so the messages name them in the operator's order.
        lineSpacingsByModel = Collections.unmodifiableMap(copy);
    }

    /** Boids and the lawnmower, with the spacings computed from each sonar. */
    public static SearchPatternsToTry all(BoidsConfig boids) {
        return new SearchPatternsToTry(Optional.of(boids), true, Map.of());
    }

    /** Boids only. */
    public static SearchPatternsToTry boidsOnly(BoidsConfig boids) {
        return new SearchPatternsToTry(Optional.of(boids), false, Map.of());
    }

    /** The lawnmower only, with the spacings computed from each sonar. */
    public static SearchPatternsToTry lawnmowerOnly() {
        return new SearchPatternsToTry(Optional.empty(), true, Map.of());
    }
}
