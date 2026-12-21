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
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.Lawnmower;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A whole mission run with the lawnmower (#156), in the engine. */
class LawnmowerRunTest {

    private static final double STEP_SECONDS = 1.0;
    private static final Duration LIMIT_TIME = Duration.ofHours(3);
    private static final CoverageGoals GOALS = new CoverageGoals(95, 99);
    private static final Mission MISSION = new Mission(new SearchArea(600, 400), 115,
            LossRiskLevel.NONE, Optional.of(new DropPoint(300, 200)), Optional.of(LIMIT_TIME),
            GOALS);

    private static SimulationResult run(DroneSpecification drone, LineSpacing spacing,
                                        LossRiskLevel lossRisk, long seed) {
        return run(drone, spacing, Optional.empty(), lossRisk, seed);
    }

    private static SimulationResult run(DroneSpecification drone, LineSpacing spacing,
                                        Optional<LineDirection> lineDirection,
                                        LossRiskLevel lossRisk, long seed) {
        Mission mission = new Mission(MISSION.searchArea(), MISSION.seabedDepthMeters(), lossRisk,
                MISSION.dropPoint(), MISSION.limitTime(), GOALS);
        FleetConfiguration fleet = new FleetConfiguration(List.of(new DroneGroup(drone, 2)),
                new Lawnmower(spacing, lineDirection))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return Simulation.create(fleet, mission, Scenario.withoutWreck(seed),
                EndConditions.missionEnd(LIMIT_TIME.toSeconds(), GOALS), DemoOptions.none())
                .runToEnd(STEP_SECONDS);
    }

    private static SimulationResult run(DroneSpecification drone) {
        return run(drone, LineSpacing.forSensor(drone.searchSensor()), LossRiskLevel.NONE, 42L);
    }

    private static double secondsToTheThreshold(SimulationResult result) {
        return result.thresholdReached().orElseThrow().atSeconds();
    }

    @Test
    void runToEnd_sideScanDrones_coverTheSearchAreaInOnePass() {
        SimulationResult result = run(TestDrones.scoringDetectionDrone());

        // Ten lines of 400 m for two drones, plus the launches, the dives and the turns. The few
        // cells missed in the turns, on the sides of the search area, wait for the second pass.
        assertThat(secondsToTheThreshold(result)).isLessThan(35 * 60);
        assertThat(result.end().reason()).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
    }

    @Test
    void runToEnd_forwardSonarDrones_coverTheSearchArea() {
        assertThat(run(TestDrones.scoringHoveringDrone()).end().reason())
                .isEqualTo(EndReason.STOP_COVERAGE_REACHED);
    }

    @Test
    void runToEnd_defaultPairs_areFasterThanRegularLinesOf50Meters() {
        DroneSpecification drone = TestDrones.scoringDetectionDrone();

        SimulationResult regular = run(drone, LineSpacing.regular(50), LossRiskLevel.NONE, 42L);

        assertThat(secondsToTheThreshold(run(drone)))
                .isLessThan(secondsToTheThreshold(regular));
    }

    @Test
    void runToEnd_sameSeed_givesTheSameResult() {
        DroneSpecification drone = TestDrones.scoringDetectionDrone();
        LineSpacing spacing = LineSpacing.forSensor(drone.searchSensor());

        SimulationResult first = run(drone, spacing, LossRiskLevel.EXTREME, 7L);
        SimulationResult second = run(drone, spacing, LossRiskLevel.EXTREME, 7L);

        assertThat(second).usingRecursiveComparison().isEqualTo(first);
    }

    @Test
    void runToEnd_westEastLines_coverTheSearchAreaTheSameWayWithTheSameSeed() {
        DroneSpecification drone = TestDrones.scoringDetectionDrone();
        LineSpacing spacing = LineSpacing.forSensor(drone.searchSensor());
        Optional<LineDirection> westEast = Optional.of(LineDirection.WEST_EAST);

        SimulationResult first = run(drone, spacing, westEast, LossRiskLevel.EXTREME, 7L);
        SimulationResult second = run(drone, spacing, westEast, LossRiskLevel.EXTREME, 7L);
        SimulationResult safe = run(drone, spacing, westEast, LossRiskLevel.NONE, 42L);

        assertThat(second).usingRecursiveComparison().isEqualTo(first);
        assertThat(safe.end().reason()).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
    }
}
