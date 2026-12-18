package fr.gakkel.swarmsimulator.swarmserver.config;

import java.util.Objects;

/**
 * One error in an input written by the operator, such as the mission file (#161): the field and
 * what is wrong with it, usually the wrong value and what is expected.
 *
 * @param field   the field, as the operator wrote it, for example {@code searchArea.widthMeters}
 * @param problem what is wrong, for example {@code -5 is not valid, expected a depth above 0}
 */
public record InputError(String field, String problem) {

    public InputError {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(problem, "problem");
    }

    /** "field: problem", the line shown to the operator. */
    @Override
    public String toString() {
        return field + ": " + problem;
    }
}
