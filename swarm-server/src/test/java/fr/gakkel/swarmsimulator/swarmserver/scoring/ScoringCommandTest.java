package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.EvaluationSettings;
import fr.gakkel.swarmsimulator.swarmserver.config.JsonMissionFile;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.EvaluationPlan.CarrierFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.SearchPatternVersion;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ScoringCommandTest {

    @Test
    void fleetToScore_isTheOneConfigurationOfThePlan() {
        // Arrange: one drone carrier, one fleet, one version, as a scoring asks.
        DroneCarrierSpecification carrier = new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);
        DroneCatalog catalog = new DroneCatalog(List.of(TestDrones.scoringDetectionDrone()),
                List.of(carrier));
        String model = TestDrones.scoringDetectionDrone().model();
        EvaluationPlan plan = new EvaluationPlan(
                List.of(new CarrierFleets(carrier.model(),
                        List.of(new PlannedFleet(Map.of(model, 10))))),
                List.of(new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty())),
                300, 42, 80);
        EvaluationSettings settings = new EvaluationSettings(
                JsonMissionFile.read(Path.of("..", "examples", "mission.json")), plan, catalog);

        // Act
        FleetConfiguration fleet = ScoringCommand.fleetToScore(settings);

        // Assert
        List<DroneGroup> groups = List.of(new DroneGroup(TestDrones.scoringDetectionDrone(), 10));
        assertThat(fleet).isEqualTo(new FleetConfiguration(groups,
                SearchPatternSettings.Lawnmower.fittedTo(groups)).withDroneCarrier(carrier));
    }
}
