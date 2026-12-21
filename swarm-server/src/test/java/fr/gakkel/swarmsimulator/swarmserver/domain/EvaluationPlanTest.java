package fr.gakkel.swarmsimulator.swarmserver.domain;

import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

class EvaluationPlanTest {

    private static final BoidsConfig BOIDS = BoidsConfig.builder().build();
    private static final SearchPatternVersion DEFAULT_BOIDS =
            new SearchPatternVersion.Boids(Optional.of("default"), BOIDS);
    private static final SearchPatternVersion FITTED_LAWNMOWER =
            new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty());

    private static PlannedFleet fleet(String carrier, String model, int count) {
        return new PlannedFleet(carrier, Map.of(model, count));
    }

    private static EvaluationPlan plan(List<PlannedFleet> fleets,
                                       List<SearchPatternVersion> versions) {
        return new EvaluationPlan(fleets, versions, 300, 42, 80);
    }

    @Test
    void configurationCount_isEveryFleetTimesEveryVersion() {
        // Arrange: 3 fleets on two drone carriers, 2 versions.
        EvaluationPlan plan = plan(List.of(
                        fleet("swarm-carrier", "side-scan-drone", 5),
                        fleet("swarm-carrier", "side-scan-drone", 10),
                        fleet("large-swarm-carrier", "side-scan-drone", 30)),
                List.of(DEFAULT_BOIDS, FITTED_LAWNMOWER));

        // Act + Assert
        assertThat(plan.configurationCount()).isEqualTo(6);
        assertThat(plan.totalSimulationCount()).isEqualTo(1800);
    }

    @Test
    void singleConfigurationProblems_oneValueEverywhere_none() {
        EvaluationPlan plan = plan(List.of(fleet("swarm-carrier", "side-scan-drone", 10)),
                List.of(DEFAULT_BOIDS));

        assertThat(plan.singleConfigurationProblems()).isEmpty();
    }

    @Test
    void singleConfigurationProblems_namesEachListWithMoreThanOneValue() {
        EvaluationPlan plan = plan(List.of(
                        fleet("swarm-carrier", "side-scan-drone", 5),
                        fleet("large-swarm-carrier", "side-scan-drone", 30)),
                List.of(DEFAULT_BOIDS, FITTED_LAWNMOWER));

        String useTheOptimizer =
                ": a scoring scores one fleet configuration, use the optimizer to compare them";
        assertThat(plan.singleConfigurationProblems()).containsExactly(
                entry("fleets", "has 2 fleets" + useTheOptimizer),
                entry("searchPatterns", "has 2 versions" + useTheOptimizer));
    }

    @Test
    void droneCarrierModels_eachOnceInTheOrderWritten() {
        EvaluationPlan plan = plan(List.of(
                        fleet("large-swarm-carrier", "side-scan-drone", 30),
                        fleet("swarm-carrier", "side-scan-drone", 5),
                        fleet("large-swarm-carrier", "side-scan-drone", 40)),
                List.of(DEFAULT_BOIDS));

        assertThat(plan.droneCarrierModels())
                .containsExactly("large-swarm-carrier", "swarm-carrier");
    }

    @Test
    void constructor_noFleet_isRefused() {
        assertThatThrownBy(() -> plan(List.of(), List.of(DEFAULT_BOIDS)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fleet");
    }

    @Test
    void constructor_noSearchPatternVersion_isRefused() {
        assertThatThrownBy(() -> plan(List.of(fleet("swarm-carrier", "side-scan-drone", 10)),
                List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("search pattern");
    }

    @Test
    void constructor_wrongScoringMethod_isRefused() {
        List<PlannedFleet> fleets = List.of(fleet("swarm-carrier", "side-scan-drone", 10));
        List<SearchPatternVersion> versions = List.of(DEFAULT_BOIDS);

        assertThatThrownBy(() -> new EvaluationPlan(fleets, versions, 0, 42, 80))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvaluationPlan(fleets, versions, 300, 42, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvaluationPlan(fleets, versions, 300, 42, 100.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvaluationPlan(fleets, versions, 300, 42, 80, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvaluationPlan(fleets, versions, 300, 42, 80,
                Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_noSafeDistance_takesTheDefault() {
        EvaluationPlan plan = new EvaluationPlan(
                List.of(fleet("swarm-carrier", "side-scan-drone", 10)), List.of(DEFAULT_BOIDS),
                300, 42, 80);

        assertThat(plan.safeDistanceMeters()).isEqualTo(10.0);
    }

    @Test
    void forcedLossesProblem_aFleetThatCanLoseTheMinimum_none() {
        EvaluationPlan plan = plan(List.of(fleet("swarm-carrier", "side-scan-drone", 1),
                fleet("swarm-carrier", "side-scan-drone", 2)), List.of(DEFAULT_BOIDS));

        assertThat(plan.forcedLossesProblem()).isEmpty();
    }

    @Test
    void forcedLossesProblem_noFleetCanLoseTheMinimumAndKeepADrone_isReported() {
        EvaluationPlan plan = new EvaluationPlan(List.of(fleet("swarm-carrier",
                "side-scan-drone", 3)), List.of(DEFAULT_BOIDS), 300, 42, 80, 10,
                new ForcedLossSettings(3, 4, List.of(ForcedLossProfile.SPREAD), 100));

        assertThat(plan.forcedLossesProblem()).hasValueSatisfying(problem ->
                assertThat(problem).contains("no fleet of the plan can lose 3 drones"));
    }

    @Test
    void forcedLossSettings_sameProfileTwice_isRefused() {
        assertThatThrownBy(() -> new ForcedLossSettings(1, 3,
                List.of(ForcedLossProfile.SPREAD, ForcedLossProfile.SPREAD), 100))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void plannedFleet_keepsTheOrderOfTheModels_andCountsTheDrones() {
        Map<String, Integer> drones = new LinkedHashMap<>();
        drones.put("side-scan-drone", 8);
        drones.put("hovering-drone", 2);

        PlannedFleet fleet = new PlannedFleet("swarm-carrier", drones);

        assertThat(fleet.droneCarrierModel()).isEqualTo("swarm-carrier");
        assertThat(fleet.dronesByModel().keySet())
                .containsExactly("side-scan-drone", "hovering-drone");
        assertThat(fleet.droneCount()).isEqualTo(10);
    }

    @Test
    void plannedFleet_emptyOrCountBelowOne_isRefused() {
        assertThatThrownBy(() -> new PlannedFleet("swarm-carrier", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlannedFleet("swarm-carrier", Map.of("side-scan-drone", 0)))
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
