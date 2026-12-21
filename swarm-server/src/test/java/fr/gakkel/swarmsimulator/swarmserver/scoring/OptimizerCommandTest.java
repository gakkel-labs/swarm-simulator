package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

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
    void describe_spreadLawnmowerWithItsLineDirection_namesTheDirection() {
        assertThat(OptimizerCommand.describe(tenSideScanDrones(
                new SearchPatternSettings.SpreadLawnmower(new LineSpacing(35, 85),
                        Duration.ofMinutes(30), Optional.of(LineDirection.WEST_EAST)))))
                .endsWith(", spread lawnmower, lines in pairs 35 / 85 m, west-east");
    }

    @Test
    void describe_lawnmowerWithItsLineDirection_namesTheDirection() {
        assertThat(OptimizerCommand.describe(tenSideScanDrones(
                new SearchPatternSettings.Lawnmower(new LineSpacing(35, 85),
                        Optional.of(LineDirection.WEST_EAST)))))
                .endsWith(", lawnmower, lines in pairs 35 / 85 m, west-east");
    }

    @Test
    void describe_regularLawnmower_givesOneDistance() {
        assertThat(OptimizerCommand.describe(tenSideScanDrones(
                new SearchPatternSettings.Lawnmower(LineSpacing.regular(46.15)))))
                .endsWith(", lawnmower, lines every 46 m");
    }

    @Test
    void describe_withItsDroneCarrierAndVersionName_namesBoth() {
        FleetConfiguration fleet = tenSideScanDrones(
                new SearchPatternSettings.Boids(BoidsConfig.builder().build()))
                .withDroneCarrier(new DroneCarrierSpecification("large-swarm-carrier", 40, 2, 2));

        assertThat(OptimizerCommand.describe(fleet, Optional.of("spread-out")))
                .isEqualTo("10 x " + TestDrones.scoringDetectionDrone().model()
                        + " on large-swarm-carrier, Boids \"spread-out\"");
    }

    @Test
    void longRunWarning_aboveThirtyThousandSimulations_saysItWillTakeLong() {
        assertThat(OptimizerCommand.longRunWarning(planOf(100, 300))).isEmpty();
        assertThat(OptimizerCommand.longRunWarning(planOf(101, 300))).contains(
                "30300 simulations to run (101 fleet configurations x 300): this will take a"
                        + " long time");
    }

    /** A plan of {@code fleetCount} fleets on one drone carrier, with one version. */
    private static EvaluationPlan planOf(int fleetCount, int simulationCount) {
        List<PlannedFleet> fleets = IntStream.rangeClosed(1, fleetCount)
                .mapToObj(count -> new PlannedFleet("large-swarm-carrier",
                        Map.of("side-scan-drone", count)))
                .toList();
        return new EvaluationPlan(fleets,
                List.of(new SearchPatternVersion.Boids(Optional.empty(),
                        BoidsConfig.builder().build())),
                simulationCount, 42, 80);
    }
}
