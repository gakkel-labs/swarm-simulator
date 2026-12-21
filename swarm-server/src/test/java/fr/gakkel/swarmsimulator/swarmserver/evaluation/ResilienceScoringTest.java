package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings.Lawnmower;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResilienceScoringTest {

    private static final FleetConfiguration FLEET = FleetConfiguration.ofOneModel(
                    TestDrones.scoringDetectionDrone(), 2,
                    new Lawnmower(LineSpacing.forSensor(
                            TestDrones.scoringDetectionDrone().searchSensor()), Optional.empty()))
            .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
    private static final LossCase ONE_SPREAD = new LossCase(ForcedLossProfile.SPREAD, 1);
    private static final LossCase TWO_SPREAD = new LossCase(ForcedLossProfile.SPREAD, 2);

    private static Mission mission(LossRiskLevel lossRisk) {
        return new Mission(new SearchArea(600, 400), 115, lossRisk,
                Optional.of(new DropPoint(300, 200)), Optional.of(Duration.ofHours(3)));
    }

    private static ResilienceScoring scoring(LossRiskLevel lossRisk) {
        Mission mission = mission(lossRisk);
        return new ResilienceScoring(FLEET, mission, ScenarioSet.draw(mission, 2, 42L),
                List.of(ONE_SPREAD, TWO_SPREAD));
    }

    @Test
    void simulate_runWithoutLoss_isTheScoringRunWithoutLossRisk() {
        Mission withoutRisk = mission(LossRiskLevel.NONE);
        Scoring scoring = new Scoring(FLEET, withoutRisk, ScenarioSet.draw(withoutRisk, 2, 42L));

        ScenarioResilience scenario = scoring(LossRiskLevel.EXTREME).simulate(1);

        assertThat(scenario.withoutLoss()).usingRecursiveComparison()
                .isEqualTo(scoring.simulate(1));
    }

    @Test
    void simulate_caseTheFleetCanTake_losesItsDrones() {
        ScenarioResilience scenario = scoring(LossRiskLevel.NONE).simulate(0);

        assertThat(scenario.withLosses()).containsOnlyKeys(ONE_SPREAD);
        assertThat(scenario.withLosses().get(ONE_SPREAD).forcedLossCount()).isEqualTo(1);
    }

    @Test
    void report_hasARowForEveryCaseAsked() {
        ResilienceScoring scoring = scoring(LossRiskLevel.NONE);

        ResilienceReport report = scoring.report(List.of(scoring.simulate(0),
                scoring.simulate(1)));

        assertThat(report.rows()).extracting(ResilienceReport.Row::lossCase)
                .containsExactly(ONE_SPREAD, TWO_SPREAD);
        assertThat(report.fleetDroneCount()).isEqualTo(2);
    }

    @Test
    void lossCasesAll_goesProfileByProfileFromTheMinimumToTheMaximum() {
        List<LossCase> cases = LossCase.all(
                List.of(ForcedLossProfile.START, ForcedLossProfile.SPREAD), 1, 2);

        assertThat(cases).containsExactly(new LossCase(ForcedLossProfile.START, 1),
                new LossCase(ForcedLossProfile.START, 2), ONE_SPREAD, TWO_SPREAD);
    }

    @Test
    void lossCasesAll_maximumBelowTheMinimum_isRefused() {
        assertThatThrownBy(() -> LossCase.all(List.of(ForcedLossProfile.SPREAD), 3, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
