package fr.gakkel.swarmsimulator.swarmserver.config;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class KnownSettingKeysTest {

    @Test
    void knownKeys_areNotReported() {
        Properties props = new Properties();
        props.setProperty("swarm.boids.cohesion-weight", "1.5");

        assertThat(KnownSettingKeys.unknownKeys(Map.of("SWARM_PORT", "50052"), props)).isEmpty();
    }

    @Test
    void typoInAProperty_isReportedWithTheClosestKey() {
        Properties props = new Properties();
        props.setProperty("swarm.boids.cohesion-weigth", "1.5");

        assertThat(KnownSettingKeys.unknownKeys(Map.of(), props)).containsExactly(
                "swarm.boids.cohesion-weigth is not a setting of the server, it is ignored;"
                        + " did you mean swarm.boids.cohesion-weight?");
    }

    @Test
    void typoInAVariable_isReportedWithTheClosestVariable() {
        assertThat(KnownSettingKeys.unknownKeys(Map.of("SWARM_PROT", "50052"), new Properties()))
                .containsExactly("SWARM_PROT is not a setting of the server, it is ignored;"
                        + " did you mean SWARM_PORT?");
    }

    @Test
    void variablesOfOtherPrograms_areNotOurs() {
        assertThat(KnownSettingKeys.unknownKeys(Map.of("PATH", "/bin", "JAVA_HOME", "/jdk"),
                new Properties())).isEmpty();
    }

    @Test
    void keyFarFromEveryKnownOne_isReportedWithoutSuggestion() {
        Properties props = new Properties();
        props.setProperty("swarm.weather", "storm");

        assertThat(KnownSettingKeys.unknownKeys(Map.of(), props)).containsExactly(
                "swarm.weather is not a setting of the server, it is ignored");
    }

    @Test
    void demoSettings_unknownKey_isOnlyAWarning() {
        Properties props = new Properties();
        props.setProperty("swarm.boids.cohesion-weigth", "1.5");

        assertThat(Settings.load(Map.of(), props).port()).isEqualTo(50051);
    }
}
