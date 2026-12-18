package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.InvalidInputException;

import java.io.PrintStream;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Everything a command prepares before its first simulation: the settings, the mission file, the
 * drone catalog and the fleets. A wrong input stops the command there (#161), with its message for
 * the operator and no Java stack trace: a stack trace says "bug" when the input is wrong.
 */
final class CommandStart {

    /** The exit code of a command stopped by a wrong input: no simulation was run. */
    static final int INVALID_INPUT_EXIT_CODE = 2;

    private CommandStart() {}

    /**
     * Runs {@code preparation}. A wrong input (an invalid mission file, a wrong setting, a drone
     * model or a drone carrier missing from the catalog) is written to {@code errorStream} and
     * gives an empty result; any other exception is a bug and goes through.
     */
    static <T> Optional<T> prepare(Supplier<T> preparation, PrintStream errorStream) {
        try {
            return Optional.of(preparation.get());
        } catch (InvalidInputException | IllegalArgumentException exception) {
            errorStream.println("Nothing was simulated: " + exception.getMessage());
            return Optional.empty();
        }
    }
}
