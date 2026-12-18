package fr.gakkel.swarmsimulator.swarmserver.config;

import java.util.List;

/**
 * An input of the operator with at least one error, with all its errors at once (#161): the
 * operator fixes them in one go instead of one run per error. Nothing is simulated from it.
 */
public final class InvalidInputException extends RuntimeException {

    private final transient List<InputError> errors;

    /**
     * @param source what was read, for example the path of the mission file
     * @param errors every error found, at least one
     */
    public InvalidInputException(String source, List<InputError> errors) {
        super(message(source, errors));
        this.errors = List.copyOf(errors);
    }

    public List<InputError> errors() {
        return errors;
    }

    private static String message(String source, List<InputError> errors) {
        if (errors.isEmpty()) {
            throw new IllegalArgumentException("an invalid input needs at least one error");
        }
        StringBuilder message = new StringBuilder(source).append(" has ").append(errors.size())
                .append(errors.size() == 1 ? " error:" : " errors:");
        for (InputError error : errors) {
            message.append(System.lineSeparator()).append("  - ").append(error);
        }
        return message.toString();
    }
}
