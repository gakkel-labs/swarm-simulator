package fr.gakkel.swarmsimulator.swarmserver.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.AntColony;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.AntColonyBoids;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.Lawnmower;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.SpreadLawnmower;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SearchPatternSettingsTest {

    private static final DroneGroup SIDE_SCAN =
            new DroneGroup(TestDrones.scoringDetectionDrone(), 2);
    private static final DroneGroup FORWARD_SONAR =
            new DroneGroup(TestDrones.scoringHoveringDrone(), 3);

    @Test
    void lawnmowerFittedTo_oneModel_usesTheSpacingOfItsSensor() {
        assertThat(Lawnmower.fittedTo(List.of(SIDE_SCAN)))
                .isEqualTo(new Lawnmower(new LineSpacing(35, 85)));
    }

    @Test
    void spreadLawnmowerVersionFittedTo_directionGiven_keepsItWithTheSpacingOfTheSonars() {
        SearchPatternVersion version = new SearchPatternVersion.SpreadLawnmower(Optional.empty(),
                Optional.empty(), Optional.of(LineDirection.WEST_EAST));

        assertThat(version.fittedTo(List.of(SIDE_SCAN))).isEqualTo(new SpreadLawnmower(
                new LineSpacing(35, 85), SpreadLawnmower.DEFAULT_SILENCE,
                Optional.of(LineDirection.WEST_EAST)));
    }

    @Test
    void spreadLawnmowerFittedTo_noDirection_leavesItToEachMission() {
        assertThat(SpreadLawnmower.fittedTo(List.of(SIDE_SCAN)).lineDirection()).isEmpty();
    }

    @Test
    void lawnmowerFittedTo_severalModels_usesTheSmallestOfEachDistance() {
        assertThat(Lawnmower.fittedTo(List.of(FORWARD_SONAR, SIDE_SCAN)))
                .isEqualTo(new Lawnmower(new LineSpacing(35, 85)));
    }

    @Test
    void lawnmowerFittedTo_shortForwardSonarWithSideScan_keepsThePairAndBringsThemCloser() {
        // The forward sonar sees 30 m to each side, the side-scan sonar has a gap under it.
        DroneGroup shortForwardSonar = new DroneGroup(
                TestDrones.builder(TestDrones.scoringHoveringDrone())
                        .searchSensor(new SearchSensor.ForwardImagingSonar(40, 180,
                                new DetectionCurve(0.9, 30), 0))
                        .build(), 1);

        assertThat(Lawnmower.fittedTo(List.of(SIDE_SCAN, shortForwardSonar)))
                .isEqualTo(new Lawnmower(new LineSpacing(35, 60)));
    }

    @Test
    void antColonyFittedTo_sideScanSonar_marksBesideTheGapAndGoesStraight() {
        AntColony antColony = AntColony.fittedTo(List.of(SIDE_SCAN));

        assertThat(antColony).isEqualTo(new AntColony(20, new SeenBand(15, 35),
                AntColony.SIDE_SCAN_MINIMUM_LEG_METERS, Optional.empty()));
    }

    @Test
    void antColonyFittedTo_forwardSonar_needsNoMinimumLeg() {
        AntColony antColony = AntColony.fittedTo(List.of(FORWARD_SONAR));

        assertThat(antColony.seenBand().innerMeters()).isZero();
        assertThat(antColony.cellMeters())
                .isCloseTo(antColony.seenBand().widthMeters(), within(1e-9));
        assertThat(antColony.minimumLegMeters()).isZero();
    }

    @Test
    void antColonyFittedTo_bothSonars_keepsTheBandBothSeeAndTheLongestMinimumLeg() {
        AntColony antColony = AntColony.fittedTo(List.of(FORWARD_SONAR, SIDE_SCAN));

        assertThat(antColony.seenBand()).isEqualTo(new SeenBand(15, 35));
        assertThat(antColony.minimumLegMeters())
                .isEqualTo(AntColony.SIDE_SCAN_MINIMUM_LEG_METERS);
    }

    @Test
    void antColony_halfLifeNotPositive_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new AntColony(20, new SeenBand(15, 35), 300,
                Optional.of(Duration.ZERO)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("half-life");
    }

    @Test
    void antColonyBoids_halfLifeNotPositive_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new AntColonyBoids(BoidsConfig.builder().build(), 2, 20,
                new SeenBand(15, 35), 300, Optional.of(Duration.ofHours(-1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("half-life");
    }

    @Test
    void antColony_cellNotPositive_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new AntColony(0, new SeenBand(15, 35), 300, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cell");
    }

    @Test
    void antColonyBoidsFittedTo_sideScan_takesTheMapsOfTheAntColonyAndTheDefaultWeight() {
        BoidsConfig boids = BoidsConfig.builder().build();

        AntColonyBoids antColonyBoids = AntColonyBoids.fittedTo(boids, List.of(SIDE_SCAN));

        AntColony antColony = AntColony.fittedTo(List.of(SIDE_SCAN));
        assertThat(antColonyBoids).isEqualTo(new AntColonyBoids(boids,
                AntColonyBoids.DEFAULT_MARK_WEIGHT, antColony.cellMeters(),
                antColony.seenBand(), antColony.minimumLegMeters(), Optional.empty()));
    }

    @Test
    void antColonyBoids_negativeMarkWeight_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new AntColonyBoids(BoidsConfig.builder().build(), -1, 20,
                new SeenBand(15, 35), 300, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mark weight");
    }

    @Test
    void antColonyBoids_markWeightNotFinite_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new AntColonyBoids(BoidsConfig.builder().build(), Double.NaN,
                20, new SeenBand(15, 35), 300, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mark weight");
    }

    @Test
    void antColonyBoids_cellNotPositive_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new AntColonyBoids(BoidsConfig.builder().build(), 2, 0,
                new SeenBand(15, 35), 300, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cell");
    }
}
