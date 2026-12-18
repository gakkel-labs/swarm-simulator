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

    @Test
    void combine_keepsTheErrorsOfEachInputUnderItsName() {
        InvalidInputException mission = new InvalidInputException("mission.json",
                List.of(new InputError("limitTimeHours", "is missing")));
        InvalidInputException plan = new InvalidInputException("evaluation-plan.json",
                List.of(new InputError("searchPatterns", "is missing")));

        InvalidInputException both = InvalidInputException.combine(List.of(mission, plan));

        assertThat(both.errors()).containsExactlyElementsOf(
                List.of(mission.errors().getFirst(), plan.errors().getFirst()));
        assertThat(both.getMessage()).isEqualTo(mission.getMessage() + System.lineSeparator()
                + plan.getMessage());
    }

    @Test
    void combine_oneInput_isThatInput() {
        InvalidInputException mission = new InvalidInputException("mission.json",
                List.of(new InputError("limitTimeHours", "is missing")));

        assertThat(InvalidInputException.combine(List.of(mission))).isSameAs(mission);
    }
}
