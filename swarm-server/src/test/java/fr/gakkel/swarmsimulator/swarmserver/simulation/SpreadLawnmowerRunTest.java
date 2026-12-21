package fr.gakkel.swarmsimulator.swarmserver.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.SpreadLawnmower;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A whole mission run with the spread lawnmower (#233), in the engine. */
class SpreadLawnmowerRunTest {

    private static final double STEP_SECONDS = 1.0;
    private static final Duration LIMIT_TIME = Duration.ofHours(3);
    private static final CoverageGoals GOALS = new CoverageGoals(95, 99);

    private static SimulationResult run(LossRiskLevel lossRisk, long seed) {
        return run(Optional.empty(), lossRisk, seed);
    }

    private static SimulationResult run(Optional<LineDirection> lineDirection,
                                        LossRiskLevel lossRisk, long seed) {
        DroneSpecification drone = TestDrones.scoringDetectionDrone();
        Mission mission = new Mission(new SearchArea(600, 400), 115, lossRisk,
                Optional.of(new DropPoint(300, 200)), Optional.of(LIMIT_TIME), GOALS);
        FleetConfiguration fleet = new FleetConfiguration(List.of(new DroneGroup(drone, 2)),
                new SpreadLawnmower(LineSpacing.forSensor(drone.searchSensor()),
                        Duration.ofMinutes(10), lineDirection))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return Simulation.create(fleet, mission, Scenario.withoutWreck(seed),
                EndConditions.missionEnd(LIMIT_TIME.toSeconds(), GOALS), DemoOptions.none())
                .runToEnd(STEP_SECONDS);
    }

    @Test
    void runToEnd_noLoss_coversTheSearchArea() {
        assertThat(run(LossRiskLevel.NONE, 42L).end().reason())
                .isEqualTo(EndReason.STOP_COVERAGE_REACHED);
    }

    @Test
    void runToEnd_sameSeed_givesTheSameResult() {
        SimulationResult first = run(LossRiskLevel.EXTREME, 7L);
        SimulationResult second = run(LossRiskLevel.EXTREME, 7L);

        assertThat(second).usingRecursiveComparison().isEqualTo(first);
    }

    @Test
    void runToEnd_westEastLines_coverTheSearchAreaTheSameWayWithTheSameSeed() {
        Optional<LineDirection> westEast = Optional.of(LineDirection.WEST_EAST);

        SimulationResult first = run(westEast, LossRiskLevel.EXTREME, 7L);
        SimulationResult second = run(westEast, LossRiskLevel.EXTREME, 7L);
        SimulationResult safe = run(westEast, LossRiskLevel.NONE, 42L);
        SimulationResult southNorth = run(Optional.of(LineDirection.SOUTH_NORTH),
                LossRiskLevel.NONE, 42L);

        assertThat(second).usingRecursiveComparison().isEqualTo(first);
        assertThat(safe.end().reason()).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
        assertThat(safe).usingRecursiveComparison().isNotEqualTo(southNorth);
    }
}
