package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageMap;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.LossCause;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResilienceReportTest {

    private static final double LIMIT_SECONDS = 10_000;
    private static final LossCase ONE_SPREAD = new LossCase(ForcedLossProfile.SPREAD, 1);
    private static final LossCase TWO_SPREAD = new LossCase(ForcedLossProfile.SPREAD, 2);

    private static SimulationResult result(boolean success, double coverage,
                                           int forcedLosses) {
        RunEnded end = new RunEnded(success ? EndReason.TARGET_DETECTED
                : EndReason.LIMIT_TIME_REACHED, 1000);
        List<SimulationEvent> events = new ArrayList<>();
        for (int loss = 0; loss < forcedLosses; loss++) {
            events.add(new DroneLost(new UUID(0, loss), LossCause.FORCED, 100));
        }
        events.add(end);
        return new SimulationResult(end, events, true, coverage, Optional.empty(),
                OptionalDouble.empty(), Optional.empty(), Optional.empty(),
                Optional.of(new CoverageMap(2, 1, List.of(coverage, coverage))));
    }

    private static ScenarioResilience scenario(SimulationResult withoutLoss,
                                               SimulationResult oneLoss) {
        Map<LossCase, SimulationResult> withLosses = new LinkedHashMap<>();
        withLosses.put(ONE_SPREAD, oneLoss);
        return new ScenarioResilience(withoutLoss, withLosses);
    }

    // Ten scenarios: 8 succeed without loss; with one loss, 2 of them fail and no failure turns
    // into a success.
    private static List<ScenarioResilience> tenScenarios() {
        List<ScenarioResilience> scenarios = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            boolean successWithoutLoss = index < 8;
            boolean successWithLoss = index < 6;
            scenarios.add(scenario(result(successWithoutLoss, 90, 0),
                    result(successWithLoss, 70, 1)));
        }
        return scenarios;
    }

    private static ResilienceReport report(List<ScenarioResilience> scenarios) {
        return ResilienceReport.of(List.of(ONE_SPREAD, TWO_SPREAD), 2, LIMIT_SECONDS, scenarios);
    }

    @Test
    void of_withoutLoss_givesTheSuccessAndCoverageOfTheScoringRuns() {
        ResilienceReport report = report(tenScenarios());

        assertThat(report.withoutLoss().percent()).isEqualTo(80.0);
        assertThat(report.meanCoverageWithoutLossPercent()).isCloseTo(90.0, within(1e-9));
    }

    @Test
    void of_oneLoss_countsTheSuccessesThatTheLossBroke() {
        ResilienceReport.Row row = report(tenScenarios()).rows().get(0);

        assertThat(row.withLoss().orElseThrow().percent()).isEqualTo(60.0);
        assertThat(row.brokenSuccesses().orElseThrow().successCount()).isEqualTo(2);
        assertThat(row.brokenSuccesses().orElseThrow().scenarioCount()).isEqualTo(8);
    }

    @Test
    void of_oneLoss_givesTheDropPerLostDrone() {
        ResilienceReport.Row row = report(tenScenarios()).rows().get(0);

        assertThat(row.dropPerLostDronePoints().orElseThrow()).isCloseTo(20.0, within(1e-9));
    }

    @Test
    void of_lossesThatCouldNotHappen_divideTheDropByTheDronesReallyLost() {
        // Two scenarios, both successes without loss. One drone really lost in only one of
        // them, which fails: 50 points lost for 0.5 drone lost on average.
        List<ScenarioResilience> scenarios = List.of(
                scenario(result(true, 90, 0), result(true, 90, 0)),
                scenario(result(true, 90, 0), result(false, 80, 1)));

        ResilienceReport.Row row = report(scenarios).rows().get(0);

        assertThat(row.dropPerLostDronePoints().orElseThrow()).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void of_noDroneReallyLost_hasNoDropPerLostDrone() {
        List<ScenarioResilience> scenarios =
                List.of(scenario(result(true, 90, 0), result(true, 90, 0)));

        ResilienceReport.Row row = report(scenarios).rows().get(0);

        assertThat(row.dropPerLostDronePoints()).isEmpty();
    }

    @Test
    void of_oneLoss_givesTheCoverageLostOnTheMap() {
        ResilienceReport.Row row = report(tenScenarios()).rows().get(0);

        assertThat(row.coverageLost().orElseThrow().percents()).containsExactly(20.0, 20.0);
        assertThat(row.meanCoveragePercent().orElseThrow()).isCloseTo(70.0, within(1e-9));
    }

    @Test
    void of_lossThatCouldNotHappen_isCounted() {
        List<ScenarioResilience> scenarios = List.of(
                scenario(result(true, 90, 0), result(true, 90, 0)),
                scenario(result(true, 90, 0), result(true, 80, 1)));

        ResilienceReport.Row row = report(scenarios).rows().get(0);

        assertThat(row.lossesNotPossible()).isEqualTo(1);
    }

    @Test
    void of_moreLossesThanTheFleetCanTake_isNotRun() {
        ResilienceReport.Row row = report(tenScenarios()).rows().get(1);

        assertThat(row.lossCase()).isEqualTo(TWO_SPREAD);
        assertThat(row.withLoss()).isEmpty();
    }

    @Test
    void describe_showsEachCaseAndTheShareOfTheFleetLost() {
        String text = report(tenScenarios()).describe();

        assertThat(text).contains("without loss: success 80.0 %")
                .contains("spread, 1 drone lost (50 % of the fleet): success 60.0 %")
                .contains("broken 2/8")
                .contains("drop 20.0 points per lost drone")
                .contains("spread, 2 drones lost: not run, the fleet has 2 drones");
    }

    @Test
    void describe_drawsTheMapOfTheLargestLossOfEachProfile() {
        String text = report(tenScenarios()).describe();

        assertThat(text).contains("coverage lost, spread, 1 drone")
                .contains("oo");
    }
}
