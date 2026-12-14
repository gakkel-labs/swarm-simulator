package fr.gakkel.swarmsimulator.swarmserver.domain;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.Lawnmower;
import java.util.List;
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
    void lawnmowerFittedTo_severalModels_usesTheSensorWithTheShortestRange() {
        assertThat(Lawnmower.fittedTo(List.of(FORWARD_SONAR, SIDE_SCAN)))
                .isEqualTo(new Lawnmower(new LineSpacing(35, 85)));
    }
}
