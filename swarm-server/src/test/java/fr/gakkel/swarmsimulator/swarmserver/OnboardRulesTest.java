package fr.gakkel.swarmsimulator.swarmserver;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.Target;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneKnowledge;
import fr.gakkel.swarmsimulator.swarmserver.simulation.Simulation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Checks that the onboard rule of {@link ArchitectureTest} (#216) really catches a search pattern
 * that cheats, and lets through one that uses what the drone knows. Each small class below is a
 * search pattern that uses one thing.
 */
class OnboardRulesTest {

    private static final ArchRule USES_ONLY_WHAT_A_DRONE_HAS =
            classes().should().onlyDependOnClassesThat(ArchitectureTest.ON_BOARD_A_DRONE);

    @ParameterizedTest
    @ValueSource(classes = {
        ReadsTheWreck.class, ReadsTheWorld.class, ReadsTheTrueDrone.class,
        ReadsTheScenario.class, ReadsTheSimulation.class
    })
    void whatOnlyTheEngineKnows_isForbidden(Class<?> cheater) {
        JavaClasses classes = new ClassFileImporter().importClasses(cheater);

        assertThat(USES_ONLY_WHAT_A_DRONE_HAS.evaluate(classes).hasViolation()).isTrue();
    }

    @Test
    void whatTheDroneKnows_isAllowed() {
        JavaClasses classes = new ClassFileImporter().importClasses(ReadsItsKnowledge.class);

        assertThat(USES_ONLY_WHAT_A_DRONE_HAS.evaluate(classes).hasViolation()).isFalse();
    }

    // The classes below are only read by ArchUnit, never run.

    static class ReadsTheWreck {
        Vector3D steer(Target wreck) { return wreck.position(); }
    }

    static class ReadsTheWorld {
        int steer(World world) { return world.agentCount(); }
    }

    static class ReadsTheTrueDrone {
        Vector3D steer(Agent drone) { return drone.position(); }
    }

    static class ReadsTheScenario {
        Object steer(Scenario scenario) { return scenario.wreckPosition(); }
    }

    static class ReadsTheSimulation {
        Object steer(Simulation simulation) { return simulation.coveragePercent(); }
    }

    static class ReadsItsKnowledge {
        Vector3D steer(DroneKnowledge knowledge) {
            return knowledge.estimatedPosition().scale(knowledge.searchArea().widthEastMeters());
        }
    }
}
