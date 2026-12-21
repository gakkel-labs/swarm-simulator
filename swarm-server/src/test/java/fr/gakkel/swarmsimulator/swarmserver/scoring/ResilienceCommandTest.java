package fr.gakkel.swarmsimulator.swarmserver.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.gakkel.swarmsimulator.swarmserver.config.EvaluationSettings;
import fr.gakkel.swarmsimulator.swarmserver.config.InvalidInputException;
import fr.gakkel.swarmsimulator.swarmserver.config.JsonMissionFile;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResilienceCommandTest {

    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);
    private static final DroneCatalog CATALOG = new DroneCatalog(
            List.of(TestDrones.scoringDetectionDrone()), List.of(CARRIER));

    private static EvaluationSettings settings(int droneCount, ForcedLossSettings forcedLosses) {
        EvaluationPlan plan = new EvaluationPlan(
                List.of(new PlannedFleet(CARRIER.model(),
                        Map.of(TestDrones.scoringDetectionDrone().model(), droneCount))),
                List.of(new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty(),
                                Optional.empty()),
                        new SearchPatternVersion.SpreadLawnmower(Optional.empty(),
                                Optional.empty(), Optional.empty())),
                300, 42, 80, 10, forcedLosses);
        return new EvaluationSettings(
                JsonMissionFile.read(Path.of("..", "examples", "mission.json")), plan, CATALOG);
    }

    @Test
    void prepare_everyConfigurationOfThePlan_withItsTwinRuns() {
        ResilienceCommand.Prepared prepared = ResilienceCommand.prepare(settings(4,
                new ForcedLossSettings(1, 5, List.of(ForcedLossProfile.SPREAD), 20)));

        assertThat(prepared.scorings()).hasSize(2);
        // 4 drones: 1 to 3 lost, the cases of 4 and 5 are not run.
        assertThat(prepared.totalSimulationCount()).isEqualTo(2 * 20 * (1 + 3));
    }

    @Test
    void prepare_noFleetCanLoseTheMinimum_isAnInputError() {
        EvaluationSettings settings = settings(2,
                new ForcedLossSettings(2, 3, List.of(ForcedLossProfile.SPREAD), 20));

        assertThatThrownBy(() -> ResilienceCommand.prepare(settings))
                .isInstanceOf(InvalidInputException.class)
                .hasMessageContaining("forcedLosses.minDrones");
    }
}
