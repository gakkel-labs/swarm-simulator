package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OptimizerCommandTest {

    private static FleetConfiguration tenSideScanDrones(SearchPatternSettings pattern) {
        return FleetConfiguration.ofOneModel(TestDrones.scoringDetectionDrone(), 10, pattern);
    }

    @Test
    void describe_boids_namesTheDronesAndThePattern() {
        String model = TestDrones.scoringDetectionDrone().model();

        assertThat(OptimizerCommand.describe(tenSideScanDrones(
                new SearchPatternSettings.Boids(BoidsConfig.builder().build()))))
                .isEqualTo("10 x " + model + ", Boids");
    }

    @Test
    void describe_lawnmowerInPairs_givesBothDistances() {
        assertThat(OptimizerCommand.describe(tenSideScanDrones(
                new SearchPatternSettings.Lawnmower(new LineSpacing(35, 85)))))
                .endsWith(", lawnmower, lines in pairs 35 / 85 m");
    }

    @Test
    void describe_regularLawnmower_givesOneDistance() {
        assertThat(OptimizerCommand.describe(tenSideScanDrones(
                new SearchPatternSettings.Lawnmower(LineSpacing.regular(46.15)))))
                .endsWith(", lawnmower, lines every 46 m");
    }
}
