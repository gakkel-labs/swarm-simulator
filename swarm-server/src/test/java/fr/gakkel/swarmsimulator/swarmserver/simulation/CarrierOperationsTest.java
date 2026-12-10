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
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;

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
    void move_theSearchPatternOnlySeesTheDronesThatSearch() {
        // Boids must not flock with a drone that still dives under the drop point: its sonar is
        // off and it has no horizontal speed.
        List<WorldFactory.OnBoardDrone> onBoard = WorldFactory.createDronesOnBoard(
                List.of(new DroneGroup(TestDrones.scoringDetectionDrone(), 2)), DROP_POINT,
                new Random(42L));
        DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(onBoard.stream()
                .map(drone -> drone.agent().specification()).toList(), CARRIER, MISSION);
        World world = new World(MISSION.searchArea(), MISSION.seabedDepthMeters());
        CarrierOperations operations = new CarrierOperations(plan, onBoard, DROP_POINT,
                CARRIER.recoveryStations(), new PlannedAscent(), world);
        List<Integer> dronesSeen = new ArrayList<>();
        SearchPattern recording = (Agent drone, World seen) -> {
            dronesSeen.add(seen.agentCount());
            return Vector3D.ZERO;
        };
        List<SimulationEvent> events = new ArrayList<>();

        // Drone 1 is in the water at 120 s and searches from 220 s; drone 2 dives from 240 s.
        for (int second = 0; second < 300; second++) {
            operations.beforeMove(world, second, 1.0, events);
            operations.move(world, recording, 1.0);
            operations.afterMove(world, second + 1, events);
        }

        assertThat(world.agentCount()).isEqualTo(2);
        assertThat(dronesSeen).isNotEmpty().containsOnly(1);
    }

    @Test
    void headingOf_eachDrone_isTheHeadingTheDroneCarrierKeepsForIt() {
        // The true heading of a drone (#179): drawn on board, kept while it dives, then turned
        // by the search. The sensors read it; a drone always points somewhere.
        List<WorldFactory.OnBoardDrone> onBoard = WorldFactory.createDronesOnBoard(
                List.of(new DroneGroup(TestDrones.scoringDetectionDrone(), 2)), DROP_POINT,
                new Random(42L));
        DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(onBoard.stream()
                .map(drone -> drone.agent().specification()).toList(), CARRIER, MISSION);
        World world = new World(MISSION.searchArea(), MISSION.seabedDepthMeters());
        CarrierOperations operations = new CarrierOperations(plan, onBoard, DROP_POINT,
                CARRIER.recoveryStations(), new PlannedAscent(), world);
        List<SimulationEvent> events = new ArrayList<>();

        // At 300 s drone 1 searches (from 220 s) and drone 2 dives (from 240 s).
        for (int second = 0; second < 300; second++) {
            operations.beforeMove(world, second, 1.0, events);
            operations.move(world, (drone, seen) -> new Vector3D(0, 0, 1), 1.0);
            operations.afterMove(world, second + 1, events);
        }
        Agent searching = onBoard.get(0).agent();
        Agent diving = onBoard.get(1).agent();

        Vector3D searchVelocity = searching.velocity();
        assertThat(operations.headingOf(searching))
                .isCloseTo(Math.atan2(searchVelocity.z(), searchVelocity.x()), within(1e-12));
        assertThat(diving.velocity().x()).isZero();
        assertThat(operations.headingOf(diving)).isEqualTo(onBoard.get(1).headingRadians());
    }
}
