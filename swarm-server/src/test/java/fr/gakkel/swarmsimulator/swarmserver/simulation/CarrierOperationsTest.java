package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropAndRecoveryPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedAscent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.OnboardSoftware;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SearchPattern;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CarrierOperationsTest {

    private static final DropPoint DROP_POINT = new DropPoint(1000, 1000);
    private static final Mission MISSION = new Mission(new SearchArea(2000, 2000), 115,
            LossRiskLevel.NONE, Optional.of(DROP_POINT), Optional.of(Duration.ofHours(2)));
    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);

    @Test
    void move_aSearchingDroneOnlyKnowsTheDronesThatSearch() {
        // Boids must not flock with a drone that still dives under the drop point: its sonar is
        // off and it has no horizontal speed.
        List<WorldFactory.OnBoardDrone> onBoard = WorldFactory.createDronesOnBoard(
                List.of(new DroneGroup(TestDrones.scoringDetectionDrone(), 2)), DROP_POINT,
                new Random(42L));
        DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(onBoard.stream()
                .map(drone -> drone.agent().specification()).toList(), CARRIER, MISSION);
        World world = new World(MISSION.searchArea(), MISSION.seabedDepthMeters());
        CarrierOperations operations = new CarrierOperations(plan, onBoard, DROP_POINT,
                CARRIER.recoveryStations(), new PlannedAscent());
        List<Integer> otherDronesKnown = new ArrayList<>();
        SearchPattern recording = knowledge -> {
            otherDronesKnown.add(knowledge.otherDrones().size());
            return Vector3D.ZERO;
        };
        List<SimulationEvent> events = new ArrayList<>();

        // Drone 1 is in the water at 120 s and searches from 220 s; drone 2 dives from 240 s.
        for (int second = 0; second < 300; second++) {
            operations.beforeMove(world, second, 1.0, events);
            operations.move(world, new OnboardSoftware(recording), 1.0);
            operations.afterMove(world, second + 1, events);
        }

        assertThat(world.agentCount()).isEqualTo(2);
        assertThat(otherDronesKnown).isNotEmpty().containsOnly(0);
    }

    // At 300 s drone 1 searches (from 220 s) and drone 2 dives (from 240 s).
    private static final int SECONDS_UNTIL_ONE_SEARCHES_AND_ONE_DIVES = 300;

    private record TwoDrones(CarrierOperations operations, Agent searching,
                             WorldFactory.OnBoardDrone diving) {
    }

    private static TwoDrones runTwoDronesUntilOneSearchesAndOneDives() {
        List<WorldFactory.OnBoardDrone> onBoard = WorldFactory.createDronesOnBoard(
                List.of(new DroneGroup(TestDrones.scoringDetectionDrone(), 2)), DROP_POINT,
                new Random(42L));
        DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(onBoard.stream()
                .map(drone -> drone.agent().specification()).toList(), CARRIER, MISSION);
        World world = new World(MISSION.searchArea(), MISSION.seabedDepthMeters());
        CarrierOperations operations = new CarrierOperations(plan, onBoard, DROP_POINT,
                CARRIER.recoveryStations(), new PlannedAscent());
        List<SimulationEvent> events = new ArrayList<>();
        OnboardSoftware northward =
                new OnboardSoftware(anyKnowledge -> new Vector3D(0, 0, 1));
        for (int second = 0; second < SECONDS_UNTIL_ONE_SEARCHES_AND_ONE_DIVES; second++) {
            operations.beforeMove(world, second, 1.0, events);
            operations.move(world, northward, 1.0);
            operations.afterMove(world, second + 1, events);
        }
        return new TwoDrones(operations, onBoard.get(0).agent(), onBoard.get(1));
    }

    @Test
    void headingOf_searchingDrone_isTheHeadingItFliesAlong() {
        // The true heading of a drone (#179): the search turns it within the turn rate.
        TwoDrones drones = runTwoDronesUntilOneSearchesAndOneDives();

        double heading = drones.operations().headingOf(drones.searching());

        Vector3D velocity = drones.searching().velocity();
        assertThat(heading).isCloseTo(Math.atan2(velocity.z(), velocity.x()), within(1e-12));
    }

    @Test
    void headingOf_divingDrone_keepsTheHeadingDrawnOnBoard() {
        // A drone that dives straight down still points somewhere: where it was put on board.
        TwoDrones drones = runTwoDronesUntilOneSearchesAndOneDives();

        double heading = drones.operations().headingOf(drones.diving().agent());

        assertThat(heading).isEqualTo(drones.diving().headingRadians());
    }
}
