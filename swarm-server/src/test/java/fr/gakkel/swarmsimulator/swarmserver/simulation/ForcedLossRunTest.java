package fr.gakkel.swarmsimulator.swarmserver.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageMap;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLoss;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLosses;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.Lawnmower;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.LossCause;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Runs where drones are lost on purpose, to measure the resilience of a fleet (#234). */
class ForcedLossRunTest {

    private static final double STEP_SECONDS = 1.0;
    private static final Duration LIMIT_TIME = Duration.ofHours(3);
    private static final double LIMIT_SECONDS = LIMIT_TIME.toSeconds();
    private static final CoverageGoals GOALS = new CoverageGoals(95, 99);
    private static final long SEED = 42L;

    private static final FleetConfiguration FLEET = new FleetConfiguration(
            List.of(new DroneGroup(TestDrones.scoringDetectionDrone(), 2)),
            new Lawnmower(LineSpacing.forSensor(TestDrones.scoringDetectionDrone().searchSensor()),
                    Optional.empty()))
            .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));

    private static Mission mission(LossRiskLevel lossRisk) {
        return new Mission(new SearchArea(600, 400), 115, lossRisk,
                Optional.of(new DropPoint(300, 200)), Optional.of(LIMIT_TIME), GOALS);
    }

    private static SimulationResult run(ForcedLosses forcedLosses, LossRiskLevel lossRisk,
                                        long seed) {
        return Simulation.create(FLEET, mission(lossRisk), Scenario.withoutWreck(seed),
                        EndConditions.missionEnd(LIMIT_SECONDS, GOALS), DemoOptions.none(),
                        EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS, forcedLosses)
                .runToEnd(STEP_SECONDS);
    }

    private static SimulationResult run(ForcedLosses forcedLosses) {
        return run(forcedLosses, LossRiskLevel.NONE, SEED);
    }

    private static ForcedLosses oneLoss(double atSeconds, double latestSeconds) {
        return new ForcedLosses(List.of(new ForcedLoss(atSeconds, latestSeconds, 0.5)));
    }

    private static List<DroneLost> forcedLosses(SimulationResult result) {
        return result.events().stream()
                .filter(event -> event instanceof DroneLost lost
                        && lost.cause() == LossCause.FORCED)
                .map(DroneLost.class::cast)
                .toList();
    }

    @Test
    void runToEnd_noForcedLoss_givesTheSameRunAsAScoringRun() {
        SimulationResult scoringRun = Simulation.create(FLEET, mission(LossRiskLevel.NONE),
                        Scenario.withoutWreck(SEED), EndConditions.missionEnd(LIMIT_SECONDS, GOALS),
                        DemoOptions.none())
                .runToEnd(STEP_SECONDS);

        assertThat(run(ForcedLosses.none())).usingRecursiveComparison().isEqualTo(scoringRun);
    }

    @Test
    void runToEnd_oneForcedLoss_losesOneDroneAtItsTime() {
        SimulationResult result = run(oneLoss(600, LIMIT_SECONDS));

        assertThat(forcedLosses(result)).singleElement()
                .satisfies(lost -> assertThat(lost.atSeconds()).isBetween(600.0, 601.0));
        assertThat(result.forcedLossCount()).isEqualTo(1);
        assertThat(result.lostDroneCount()).isZero();
    }

    @Test
    void runToEnd_lawnmowerLosingADrone_leavesItsLinesUncovered() {
        SimulationResult withoutLoss = run(ForcedLosses.none());

        SimulationResult withLoss = run(oneLoss(600, LIMIT_SECONDS));

        assertThat(withoutLoss.end().reason()).isEqualTo(EndReason.STOP_COVERAGE_REACHED);
        assertThat(withLoss.coveragePercent()).isLessThan(withoutLoss.coveragePercent());
    }

    @Test
    void runToEnd_lawnmowerLosingADrone_showsTheHoleOnTheCoverageMap() {
        CoverageMap withoutLoss = run(ForcedLosses.none()).coverageMap().orElseThrow();

        CoverageMap withLoss = run(oneLoss(600, LIMIT_SECONDS)).coverageMap().orElseThrow();

        assertThat(withLoss.columns()).isEqualTo(CoverageMap.BLOCKS_PER_SIDE);
        assertThat(withoutLoss.minus(withLoss).percents()).anySatisfy(drop ->
                assertThat(drop).isGreaterThan(50));
    }

    @Test
    void runToEnd_noDroneInTheWaterDuringTheWindow_losesNoDrone() {
        SimulationResult result = run(oneLoss(0, 0.5));

        assertThat(result.forcedLossCount()).isZero();
    }

    @Test
    void runToEnd_noDroneInTheWaterYet_waitsForTheFirstDroneInTheWater() {
        SimulationResult result = run(oneLoss(0, LIMIT_SECONDS));

        assertThat(forcedLosses(result)).singleElement()
                .satisfies(lost -> assertThat(lost.atSeconds()).isGreaterThan(0.5));
    }

    @Test
    void runToEnd_sameSeedAndLosses_givesTheSameResult() {
        ForcedLosses forcedLosses = new ForcedLosses(List.of(new ForcedLoss(300, 900, 0.2),
                new ForcedLoss(1200, 2000, 0.9)));

        SimulationResult first = run(forcedLosses, LossRiskLevel.HIGH, 7L);
        SimulationResult second = run(forcedLosses, LossRiskLevel.HIGH, 7L);

        assertThat(second).usingRecursiveComparison().isEqualTo(first);
    }
}
