package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.EvaluationPlan.CarrierFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.EvaluationPlan.PlannedFleet;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EvaluationPlanTest {

    private static final BoidsConfig BOIDS = BoidsConfig.builder().build();
    private static final SearchPatternVersion DEFAULT_BOIDS =
            new SearchPatternVersion.Boids(Optional.of("default"), BOIDS);
    private static final SearchPatternVersion FITTED_LAWNMOWER =
            new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty());

    private static PlannedFleet fleet(String model, int count) {
        return new PlannedFleet(Map.of(model, count));
    }

    private static EvaluationPlan plan(List<CarrierFleets> carriers,
                                       List<SearchPatternVersion> versions) {
        return new EvaluationPlan(carriers, versions, 300, 42, 80);
    }

    @Test
    void configurationCount_isEveryFleetOfEveryCarrierTimesEveryVersion() {
        // Arrange: 2 + 1 fleets, 2 versions.
        EvaluationPlan plan = plan(List.of(
                        new CarrierFleets("swarm-carrier",
                                List.of(fleet("side-scan-drone", 5), fleet("side-scan-drone", 10))),
                        new CarrierFleets("large-swarm-carrier",
                                List.of(fleet("side-scan-drone", 30)))),
                List.of(DEFAULT_BOIDS, FITTED_LAWNMOWER));

        // Act + Assert
        assertThat(plan.configurationCount()).isEqualTo(6);
        assertThat(plan.simulationCount() * (long) plan.configurationCount()).isEqualTo(1800);
    }

    @Test
    void singleConfigurationProblems_oneValueEverywhere_none() {
        EvaluationPlan plan = plan(List.of(new CarrierFleets("swarm-carrier",
                List.of(fleet("side-scan-drone", 10)))), List.of(DEFAULT_BOIDS));

        assertThat(plan.singleConfigurationProblems()).isEmpty();
    }

    @Test
    void singleConfigurationProblems_namesEachListWithMoreThanOneValue() {
        EvaluationPlan plan = plan(List.of(
                        new CarrierFleets("swarm-carrier",
                                List.of(fleet("side-scan-drone", 5), fleet("side-scan-drone", 10))),
                        new CarrierFleets("large-swarm-carrier",
                                List.of(fleet("side-scan-drone", 30)))),
                List.of(DEFAULT_BOIDS, FITTED_LAWNMOWER));

        assertThat(plan.singleConfigurationProblems()).containsExactly(
                "droneCarriers has 2 drone carriers: a scoring scores one fleet configuration,"
                        + " use the optimizer to compare them",
                "droneCarriers[0].fleets has 2 fleets: a scoring scores one fleet configuration,"
                        + " use the optimizer to compare them",
                "searchPatterns has 2 versions: a scoring scores one fleet configuration,"
                        + " use the optimizer to compare them");
    }

    @Test
    void constructor_noDroneCarrier_isRefused() {
        assertThatThrownBy(() -> plan(List.of(), List.of(DEFAULT_BOIDS)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("drone carrier");
    }

    @Test
    void constructor_noSearchPatternVersion_isRefused() {
        assertThatThrownBy(() -> plan(List.of(new CarrierFleets("swarm-carrier",
                List.of(fleet("side-scan-drone", 10)))), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("search pattern");
    }

    @Test
    void constructor_wrongScoringMethod_isRefused() {
        List<CarrierFleets> carriers = List.of(new CarrierFleets("swarm-carrier",
                List.of(fleet("side-scan-drone", 10))));
        List<SearchPatternVersion> versions = List.of(DEFAULT_BOIDS);

        assertThatThrownBy(() -> new EvaluationPlan(carriers, versions, 0, 42, 80))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvaluationPlan(carriers, versions, 300, 42, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvaluationPlan(carriers, versions, 300, 42, 100.5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void carrierFleets_noFleet_isRefused() {
        assertThatThrownBy(() -> new CarrierFleets("swarm-carrier", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("swarm-carrier");
    }

    @Test
    void plannedFleet_keepsTheOrderOfTheModels_andCountsTheDrones() {
        Map<String, Integer> drones = new LinkedHashMap<>();
        drones.put("side-scan-drone", 8);
        drones.put("hovering-drone", 2);

        PlannedFleet fleet = new PlannedFleet(drones);

        assertThat(fleet.dronesByModel().keySet())
                .containsExactly("side-scan-drone", "hovering-drone");
        assertThat(fleet.droneCount()).isEqualTo(10);
    }

    @Test
    void plannedFleet_emptyOrCountBelowOne_isRefused() {
        assertThatThrownBy(() -> new PlannedFleet(Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlannedFleet(Map.of("side-scan-drone", 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void searchPatternVersion_wrongValues_areRefused() {
        assertThatThrownBy(() -> new SearchPatternVersion.AntColonyBoids(Optional.empty(), BOIDS,
                -1, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SearchPatternVersion.Boids(Optional.of(" "), BOIDS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void searchPatternVersion_sameSettings_ignoresTheName() {
        SearchPatternVersion named = new SearchPatternVersion.Lawnmower(Optional.of("pairs"),
                Optional.of(new LineSpacing(35, 85)));
        SearchPatternVersion unnamed = new SearchPatternVersion.Lawnmower(Optional.empty(),
                Optional.of(new LineSpacing(35, 85)));

        assertThat(named.sameSettings(unnamed)).isTrue();
        assertThat(named.sameSettings(FITTED_LAWNMOWER)).isFalse();
    }
}
