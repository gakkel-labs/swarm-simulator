package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.InputError;
import fr.gakkel.swarmsimulator.swarmserver.config.InvalidInputException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommandStartTest {

    private final ByteArrayOutputStream errorBytes = new ByteArrayOutputStream();
    private final PrintStream errorStream = new PrintStream(errorBytes, true,
            StandardCharsets.UTF_8);

    private String errorOutput() {
        return errorBytes.toString(StandardCharsets.UTF_8);
    }

    @Test
    void validInput_givesWhatWasPrepared() {
        Optional<String> prepared = CommandStart.prepare(() -> "ready", errorStream);

        assertThat(prepared).contains("ready");
        assertThat(errorOutput()).isEmpty();
    }

    @Test
    void invalidMissionFile_printsEveryErrorWithoutAStackTrace() {
        Optional<String> prepared = CommandStart.prepare(() -> {
            throw new InvalidInputException("mission.json", List.of(
                    new InputError("seabedDepthMeters", "-5 is not valid"),
                    new InputError("limitTimeHours", "is missing")));
        }, errorStream);

        assertThat(prepared).isEmpty();
        assertThat(errorOutput())
                .contains("mission.json has 2 errors:")
                .contains("seabedDepthMeters: -5 is not valid")
                .contains("limitTimeHours: is missing")
                .doesNotContain("Exception")
                .doesNotContain("\tat ");
    }

    @Test
    void wrongSetting_printsItsMessageWithoutAStackTrace() {
        Optional<String> prepared = CommandStart.prepare(() -> {
            throw new IllegalArgumentException("a scoring needs SWARM_SCORING_FLEET");
        }, errorStream);

        assertThat(prepared).isEmpty();
        assertThat(errorOutput()).contains("a scoring needs SWARM_SCORING_FLEET")
                .doesNotContain("Exception");
    }

    @Test
    void bugInTheServer_isNotHidden() {
        assertThatThrownBy(() -> CommandStart.prepare(() -> {
            throw new IllegalStateException("bug");
        }, errorStream)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingDroneCatalog_isAWrongInputNotABug() {
        Optional<Object> prepared = CommandStart.prepare(
                () -> CommandStart.loadCatalog("no-such-catalog.json"), errorStream);

        assertThat(prepared).isEmpty();
        assertThat(errorOutput()).contains("no-such-catalog.json").doesNotContain("\tat ");
    }

    @Test
    void exitCode_isTwoForAWrongInput() {
        assertThat(CommandStart.INVALID_INPUT_EXIT_CODE).isEqualTo(2);
    }
}
