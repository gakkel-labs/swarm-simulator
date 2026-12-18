package fr.gakkel.swarmsimulator.swarmserver.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvalidInputExceptionTest {

    @Test
    void inputError_namesTheFieldThenTheProblem() {
        InputError error = new InputError("coverageThresholdPercent",
                "950 is not valid, expected a percentage above 0 and up to 100");

        assertThat(error).hasToString("coverageThresholdPercent: 950 is not valid, expected a"
                + " percentage above 0 and up to 100");
    }

    @Test
    void message_listsEveryErrorOnItsOwnLine() {
        InvalidInputException exception = new InvalidInputException("mission.json", List.of(
                new InputError("seabedDepthMeters", "-5 is not valid, expected a depth above 0"),
                new InputError("limitTimeHours", "is missing")));

        assertThat(exception.errors()).hasSize(2);
        assertThat(exception.getMessage()).isEqualTo("mission.json has 2 errors:"
                + System.lineSeparator() + "  - seabedDepthMeters: -5 is not valid, expected a"
                + " depth above 0"
                + System.lineSeparator() + "  - limitTimeHours: is missing");
    }

    @Test
    void oneError_isWrittenInTheSingular() {
        InvalidInputException exception = new InvalidInputException("mission.json",
                List.of(new InputError("limitTimeHours", "is missing")));

        assertThat(exception.getMessage()).startsWith("mission.json has 1 error:");
    }

    @Test
    void noError_isRefused() {
        assertThatThrownBy(() -> new InvalidInputException("mission.json", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
