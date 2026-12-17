package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogFleetsTest {

    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);
    private static final BoidsConfig BOIDS = BoidsConfig.builder().build();
    private static final DroneSpecification SIDE_SCAN = TestDrones.scoringDetectionDrone();
    private static final DroneSpecification HOVERING = TestDrones.scoringHoveringDrone();
    private static final DroneSpecification DEMO_DRONE =
            TestDrones.builder(TestDrones.DEMO_DETECTION_DRONE)
                    .model("demo-side-scan-drone").demoOnly(true).build();
    private static final DroneCatalog CATALOG =
            new DroneCatalog(List.of(SIDE_SCAN, DEMO_DRONE, HOVERING), List.of(CARRIER));

    private static FleetConfiguration fleet(DroneSpecification model, int count,
                                            SearchPatternSettings pattern) {
        return FleetConfiguration.ofOneModel(model, count, pattern).withDroneCarrier(CARRIER);
    }

    private static SearchPatternSettings defaultLawnmower(DroneSpecification model, int count) {
        return SearchPatternSettings.Lawnmower.fittedTo(List.of(new DroneGroup(model, count)));
    }

    @Test
    void fleets_eachModelCountAndSearchPattern_inTheOrderOfTheCatalog() {
        SearchPatternSettings boids = new SearchPatternSettings.Boids(BOIDS);
        SearchPatternSettings seenTwice = new SearchPatternSettings.Lawnmower(
                LineSpacing.seenTwice(SIDE_SCAN.searchSensor()).orElseThrow());

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, CARRIER, List.of(5, 10), BOIDS).fleets();

        // The demo drone is left out; the hovering drone has no second spacing to try.
        assertThat(fleets).containsExactly(
                fleet(SIDE_SCAN, 5, boids),
                fleet(SIDE_SCAN, 5, defaultLawnmower(SIDE_SCAN, 5)),
                fleet(SIDE_SCAN, 5, seenTwice),
                fleet(SIDE_SCAN, 10, boids),
                fleet(SIDE_SCAN, 10, defaultLawnmower(SIDE_SCAN, 10)),
                fleet(SIDE_SCAN, 10, seenTwice),
                fleet(HOVERING, 5, boids),
                fleet(HOVERING, 5, defaultLawnmower(HOVERING, 5)),
                fleet(HOVERING, 10, boids),
                fleet(HOVERING, 10, defaultLawnmower(HOVERING, 10)));
    }

    @Test
    void fleets_lawnmowerOnly_triesNoBoids() {
        List<FleetConfiguration> fleets = new CatalogFleets(CATALOG, CARRIER, List.of(5),
                SearchPatternsToTry.lawnmowerOnly()).fleets();

        assertThat(fleets).hasSize(3).allSatisfy(fleet -> assertThat(fleet.searchPattern())
                .isInstanceOf(SearchPatternSettings.Lawnmower.class));
    }

    @Test
    void fleets_boidsOnly_triesNoLawnmower() {
        List<FleetConfiguration> fleets = new CatalogFleets(CATALOG, CARRIER, List.of(5),
                SearchPatternsToTry.boidsOnly(BOIDS)).fleets();

        assertThat(fleets).containsExactly(
                fleet(SIDE_SCAN, 5, new SearchPatternSettings.Boids(BOIDS)),
                fleet(HOVERING, 5, new SearchPatternSettings.Boids(BOIDS)));
    }

    @Test
    void fleets_lineSpacingsOfAModel_replaceTheComputedOnesOfThisModelOnly() {
        LineSpacing pairs = new LineSpacing(40, 70);
        LineSpacing regular = LineSpacing.regular(30);
        SearchPatternsToTry patterns = new SearchPatternsToTry(Optional.empty(), true,
                Map.of(SIDE_SCAN.model(), List.of(pairs, regular)));

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns).fleets();

        // A spacing that leaves gaps is allowed: the score shows it.
        assertThat(fleets).containsExactly(
                fleet(SIDE_SCAN, 5, new SearchPatternSettings.Lawnmower(pairs)),
                fleet(SIDE_SCAN, 5, new SearchPatternSettings.Lawnmower(regular)),
                fleet(HOVERING, 5, defaultLawnmower(HOVERING, 5)));
    }

    @Test
    void fleets_spreadLawnmower_getsTheSameSpacingsAsTheLawnmower() {
        SearchPatternsToTry patterns =
                new SearchPatternsToTry(Optional.empty(), false, Map.of(), true, false);

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns).fleets();

        Duration wait = SearchPatternSettings.SpreadLawnmower.DEFAULT_SILENCE;
        assertThat(fleets).containsExactly(
                fleet(SIDE_SCAN, 5, new SearchPatternSettings.SpreadLawnmower(
                        new LineSpacing(35, 85), wait)),
                fleet(SIDE_SCAN, 5, new SearchPatternSettings.SpreadLawnmower(
                        LineSpacing.seenTwice(SIDE_SCAN.searchSensor()).orElseThrow(), wait)),
                fleet(HOVERING, 5, new SearchPatternSettings.SpreadLawnmower(
                        LineSpacing.forSensor(HOVERING.searchSensor()), wait)));
    }

    @Test
    void fleets_antColonyBoids_getsOneFleetFittedToEachModelWithTheMarkWeight() {
        SearchPatternsToTry patterns = new SearchPatternsToTry(Optional.empty(), false,
                Map.of(), false, false,
                Optional.of(new SearchPatternsToTry.AntColonyBoids(BOIDS, 0.5)),
                Optional.empty());

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns).fleets();

        assertThat(fleets).containsExactly(
                fleet(SIDE_SCAN, 5, SearchPatternSettings.AntColonyBoids.fittedTo(BOIDS, 0.5,
                        List.of(new DroneGroup(SIDE_SCAN, 5)))),
                fleet(HOVERING, 5, SearchPatternSettings.AntColonyBoids.fittedTo(BOIDS, 0.5,
                        List.of(new DroneGroup(HOVERING, 5)))));
    }

    @Test
    void fleets_antColonyWithAHalfLife_givesItToEachFleet() {
        SearchPatternsToTry patterns = new SearchPatternsToTry(Optional.empty(), false,
                Map.of(), false, true, Optional.empty(), Optional.of(Duration.ofHours(6)));

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns).fleets();

        assertThat(fleets).extracting(FleetConfiguration::searchPattern)
                .allSatisfy(pattern -> assertThat(
                        ((SearchPatternSettings.AntColony) pattern).markHalfLife())
                        .contains(Duration.ofHours(6)));
    }

    @Test
    void fleets_antColony_getsOneFleetFittedToEachModel() {
        SearchPatternsToTry patterns =
                new SearchPatternsToTry(Optional.empty(), false, Map.of(), false, true);

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns).fleets();

        assertThat(fleets).containsExactly(
                fleet(SIDE_SCAN, 5, SearchPatternSettings.AntColony.fittedTo(
                        List.of(new DroneGroup(SIDE_SCAN, 5)))),
                fleet(HOVERING, 5, SearchPatternSettings.AntColony.fittedTo(
                        List.of(new DroneGroup(HOVERING, 5)))));
    }

    @Test
    void create_lineSpacingsOfAnUnknownModel_throwsNamingTheModels() {
        SearchPatternsToTry patterns = new SearchPatternsToTry(Optional.empty(), true,
                Map.of("side-scan", List.of(LineSpacing.regular(30))));

        assertThatThrownBy(() -> new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'side-scan'")
                .hasMessageContaining(SIDE_SCAN.model());
    }

    @Test
    void create_lineSpacingsOfADemoOnlyModel_throwsSayingItIsLeftOut() {
        SearchPatternsToTry patterns = new SearchPatternsToTry(Optional.empty(), true,
                Map.of(DEMO_DRONE.model(), List.of(LineSpacing.regular(30))));

        assertThatThrownBy(() -> new CatalogFleets(CATALOG, CARRIER, List.of(5), patterns))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'demo-side-scan-drone'")
                .hasMessageContaining("live demo");
    }

    @Test
    void searchPatternsToTry_sameSpacingTwiceForAModel_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchPatternsToTry(Optional.empty(), true,
                Map.of(SIDE_SCAN.model(),
                        List.of(LineSpacing.regular(35), new LineSpacing(35, 35)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void searchPatternsToTry_lineSpacingsWithoutTheLawnmower_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchPatternsToTry(Optional.of(BOIDS), false,
                Map.of(SIDE_SCAN.model(), List.of(LineSpacing.regular(30)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lawnmower");
    }

    @Test
    void searchPatternsToTry_modelWithNoLineSpacing_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchPatternsToTry(Optional.empty(), true,
                Map.of(SIDE_SCAN.model(), List.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(SIDE_SCAN.model());
    }

    @Test
    void searchPatternsToTry_none_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchPatternsToTry(Optional.empty(), false, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least one search pattern");
    }

    @Test
    void fleets_moreDronesThanTheCarrierTakes_areLeftOut() {
        DroneCarrierSpecification smallCarrier = new DroneCarrierSpecification("small", 8, 1, 1);

        List<FleetConfiguration> fleets =
                new CatalogFleets(CATALOG, smallCarrier, List.of(5, 10), BOIDS).fleets();

        assertThat(fleets).isNotEmpty().allSatisfy(fleet -> {
            assertThat(fleet.droneCount()).isEqualTo(5);
            assertThat(fleet.droneCarrier()).isEqualTo(Optional.of(smallCarrier));
        });
    }

    @Test
    void fleets_noFleetFitsTheCarrier_throwsNamingTheCapacity() {
        DroneCarrierSpecification smallCarrier = new DroneCarrierSpecification("small", 4, 1, 1);

        assertThatThrownBy(() ->
                new CatalogFleets(CATALOG, smallCarrier, List.of(5, 10), BOIDS).fleets())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'small' carries 4 drones")
                .hasMessageContaining("[5, 10]");
    }

    @Test
    void create_sameDroneCountTwice_throwsIllegalArgumentException() {
        // The same fleets would be scored twice, for nothing.
        assertThatThrownBy(() -> new CatalogFleets(CATALOG, CARRIER, List.of(10, 10), BOIDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void create_noDroneCount_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new CatalogFleets(CATALOG, CARRIER, List.of(), BOIDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("drone count");
    }

    @Test
    void create_droneCountBelowOne_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new CatalogFleets(CATALOG, CARRIER, List.of(5, 0), BOIDS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("got 0");
    }
}
