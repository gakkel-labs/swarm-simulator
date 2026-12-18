package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.CarrierFleets;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PlanFleetsTest {

    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);
    private static final DroneCarrierSpecification LARGE_CARRIER =
            new DroneCarrierSpecification("large-swarm-carrier", 40, 2, 2);
    private static final BoidsConfig BOIDS = BoidsConfig.builder().build();
    private static final BoidsConfig SPREAD_OUT_BOIDS =
            BoidsConfig.builder().separationWeight(3.0).cohesionWeight(0.5).build();
    private static final DroneSpecification SIDE_SCAN = TestDrones.scoringDetectionDrone();
    private static final DroneSpecification HOVERING = TestDrones.scoringHoveringDrone();
    private static final DroneCatalog CATALOG =
            new DroneCatalog(List.of(SIDE_SCAN, HOVERING), List.of(CARRIER, LARGE_CARRIER));

    private static PlannedFleet fleet(String model, int count) {
        return new PlannedFleet(Map.of(model, count));
    }

    private static EvaluationPlan plan(List<CarrierFleets> carriers,
                                       SearchPatternVersion... versions) {
        return new EvaluationPlan(carriers, List.of(versions), 300, 42, 80);
    }

    private static List<DroneGroup> groups(DroneSpecification model, int count) {
        return List.of(new DroneGroup(model, count));
    }

    @Test
    void fleets_eachFleetOfEachCarrierWithEachVersion_inTheOrderOfThePlan() {
        // Arrange
        SearchPatternVersion spreadOut =
                new SearchPatternVersion.Boids(Optional.of("spread-out"), SPREAD_OUT_BOIDS);
        SearchPatternVersion fittedLawnmower =
                new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty());
        EvaluationPlan plan = plan(List.of(
                        new CarrierFleets(CARRIER.model(), List.of(fleet(SIDE_SCAN.model(), 10))),
                        new CarrierFleets(LARGE_CARRIER.model(),
                                List.of(fleet(SIDE_SCAN.model(), 30)))),
                spreadOut, fittedLawnmower);

        // Act
        List<FleetConfiguration> fleets = new PlanFleets(plan, CATALOG).fleets();

        // Assert
        assertThat(fleets).containsExactly(
                FleetConfiguration.ofOneModel(SIDE_SCAN, 10,
                        new SearchPatternSettings.Boids(SPREAD_OUT_BOIDS)).withDroneCarrier(CARRIER),
                FleetConfiguration.ofOneModel(SIDE_SCAN, 10,
                        SearchPatternSettings.Lawnmower.fittedTo(groups(SIDE_SCAN, 10)))
                        .withDroneCarrier(CARRIER),
                FleetConfiguration.ofOneModel(SIDE_SCAN, 30,
                        new SearchPatternSettings.Boids(SPREAD_OUT_BOIDS))
                        .withDroneCarrier(LARGE_CARRIER),
                FleetConfiguration.ofOneModel(SIDE_SCAN, 30,
                        SearchPatternSettings.Lawnmower.fittedTo(groups(SIDE_SCAN, 30)))
                        .withDroneCarrier(LARGE_CARRIER));
    }

    @Test
    void fleets_mixedFleet_keepsTheOrderOfTheModels() {
        Map<String, Integer> drones = new LinkedHashMap<>();
        drones.put(SIDE_SCAN.model(), 8);
        drones.put(HOVERING.model(), 2);
        EvaluationPlan plan = plan(List.of(new CarrierFleets(CARRIER.model(),
                        List.of(new PlannedFleet(drones)))),
                new SearchPatternVersion.Boids(Optional.empty(), BOIDS));

        FleetConfiguration fleet = new PlanFleets(plan, CATALOG).fleets().getFirst();

        assertThat(fleet.droneGroups()).containsExactly(
                new DroneGroup(SIDE_SCAN, 8), new DroneGroup(HOVERING, 2));
    }

    @Test
    void fleets_everySearchPattern_isBuiltWithItsSettings() {
        // Not the spacing fitted to the sonar: the fitted spread lawnmower stays a fleet of its own.
        LineSpacing pairs = new LineSpacing(30, 70);
        Optional<Duration> sixHours = Optional.of(Duration.ofHours(6));
        EvaluationPlan plan = plan(List.of(new CarrierFleets(CARRIER.model(),
                        List.of(fleet(SIDE_SCAN.model(), 10)))),
                new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.of(pairs)),
                new SearchPatternVersion.SpreadLawnmower(Optional.empty(), Optional.of(pairs)),
                new SearchPatternVersion.SpreadLawnmower(Optional.empty(), Optional.empty()),
                new SearchPatternVersion.AntColony(Optional.empty(), sixHours),
                new SearchPatternVersion.AntColonyBoids(Optional.empty(), BOIDS, 2, sixHours));

        List<SearchPatternSettings> patterns = new PlanFleets(plan, CATALOG).fleets().stream()
                .map(FleetConfiguration::searchPattern).toList();

        assertThat(patterns).containsExactly(
                new SearchPatternSettings.Lawnmower(pairs),
                new SearchPatternSettings.SpreadLawnmower(pairs,
                        SearchPatternSettings.SpreadLawnmower.DEFAULT_SILENCE),
                SearchPatternSettings.SpreadLawnmower.fittedTo(groups(SIDE_SCAN, 10)),
                SearchPatternSettings.AntColony.fittedTo(groups(SIDE_SCAN, 10))
                        .withMarkHalfLife(sixHours),
                SearchPatternSettings.AntColonyBoids.fittedTo(BOIDS, 2, groups(SIDE_SCAN, 10))
                        .withMarkHalfLife(sixHours));
    }

    @Test
    void versionName_givesTheNameOfTheVersionOfAFleet() {
        EvaluationPlan plan = plan(List.of(new CarrierFleets(CARRIER.model(),
                        List.of(fleet(SIDE_SCAN.model(), 10)))),
                new SearchPatternVersion.Boids(Optional.of("spread-out"), SPREAD_OUT_BOIDS),
                new SearchPatternVersion.Boids(Optional.empty(), BOIDS));
        PlanFleets planFleets = new PlanFleets(plan, CATALOG);
        List<FleetConfiguration> fleets = planFleets.fleets();

        assertThat(planFleets.versionName(fleets.get(0))).contains("spread-out");
        assertThat(planFleets.versionName(fleets.get(1))).isEmpty();
    }

    @Test
    void fleets_twoVersionsWithTheSameSettingsForAFleet_scoredOnce() {
        // The spacing fitted to the sonar, written by hand: the same lawnmower twice.
        LineSpacing fitted = SearchPatternSettings.Lawnmower.fittedTo(groups(SIDE_SCAN, 10))
                .lineSpacing();
        EvaluationPlan plan = plan(List.of(new CarrierFleets(CARRIER.model(),
                        List.of(fleet(SIDE_SCAN.model(), 10)))),
                new SearchPatternVersion.Lawnmower(Optional.of("fitted"), Optional.empty()),
                new SearchPatternVersion.Lawnmower(Optional.of("by hand"), Optional.of(fitted)));

        PlanFleets planFleets = new PlanFleets(plan, CATALOG);

        assertThat(planFleets.fleets()).hasSize(1);
        assertThat(planFleets.versionName(planFleets.fleets().getFirst())).contains("fitted");
    }
}
