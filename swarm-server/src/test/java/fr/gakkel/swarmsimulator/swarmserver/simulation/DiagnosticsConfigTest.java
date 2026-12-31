package fr.gakkel.swarmsimulator.swarmserver.simulation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

class DiagnosticsConfigTest {

    @Test
    void builder_defaultsAreValid() {
        assertThatCode(() -> DiagnosticsConfig.builder().build()).doesNotThrowAnyException();
    }
}
