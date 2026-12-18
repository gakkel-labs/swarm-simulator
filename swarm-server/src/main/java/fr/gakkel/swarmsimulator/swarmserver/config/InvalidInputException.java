package fr.gakkel.swarmsimulator.swarmserver.config;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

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
        this(errors, message(source, errors));
    }

    private InvalidInputException(List<InputError> errors, String message) {
        super(message);
        this.errors = List.copyOf(errors);
    }

    /**
     * Several wrong inputs at once, such as the mission file and the evaluation plan file: the
     * operator fixes both in one go. Each input keeps its own name and errors in the message.
     *
     * @param inputs at least one wrong input
     */
    public static InvalidInputException combine(List<InvalidInputException> inputs) {
        if (inputs.isEmpty()) {
            throw new IllegalArgumentException("nothing to combine: no wrong input");
        }
        if (inputs.size() == 1) {
            return inputs.getFirst();
        }
        List<InputError> errors = new ArrayList<>();
        StringJoiner message = new StringJoiner(System.lineSeparator());
        for (InvalidInputException input : inputs) {
            errors.addAll(input.errors());
            message.add(input.getMessage());
        }
        return new InvalidInputException(errors, message.toString());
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
