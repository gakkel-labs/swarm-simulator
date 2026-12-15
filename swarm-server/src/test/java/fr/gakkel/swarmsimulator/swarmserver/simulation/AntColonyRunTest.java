package fr.gakkel.swarmsimulator.swarmserver.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.AntColony;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A whole mission run with the ant colony (#157), in the engine. */
class AntColonyRunTest {

    private static final double STEP_SECONDS = 1.0;
    private static final Duration LIMIT_TIME = Duration.ofHours(3);
    private static final CoverageGoals GOALS = new CoverageGoals(95, 99);

    private static SimulationResult run(LossRiskLevel lossRisk, long seed) {
        DroneSpecification drone = TestDrones.scoringDetectionDrone();
        Mission mission = new Mission(new SearchArea(600, 400), 115, lossRisk,
                Optional.of(new DropPoint(300, 200)), Optional.of(LIMIT_TIME), GOALS);
        FleetConfiguration fleet = new FleetConfiguration(List.of(new DroneGroup(drone, 2)),
                AntColony.fittedTo(List.of(new DroneGroup(drone, 2))))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return Simulation.create(fleet, mission, Scenario.withoutWreck(seed),
                EndConditions.missionEnd(LIMIT_TIME.toSeconds(), GOALS), DemoOptions.none())
                .runToEnd(STEP_SECONDS);
    }

    @Test
    void runToEnd_noLoss_coversMostOfTheSearchArea() {
        // Less than the lawnmower, which reaches the 99 % that stop the run: drawn headings
        // leave small gaps that take long to find.
        SimulationResult result = run(LossRiskLevel.NONE, 42L);

        assertThat(result.coveragePercent()).isGreaterThan(90);
        assertThat(result.end().reason()).isEqualTo(EndReason.ALL_DRONES_BACK);
    }

    @Test
    void runToEnd_otherSeed_takesOtherHeadings() {
        SimulationResult first = run(LossRiskLevel.NONE, 7L);
        SimulationResult second = run(LossRiskLevel.NONE, 8L);

        assertThat(second.coveragePercent()).isNotEqualTo(first.coveragePercent());
    }

    @Test
    void runToEnd_sameSeed_givesTheSameResult() {
        SimulationResult first = run(LossRiskLevel.EXTREME, 7L);
        SimulationResult second = run(LossRiskLevel.EXTREME, 7L);

        assertThat(second).usingRecursiveComparison().isEqualTo(first);
    }
}
