package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationClock;
import fr.gakkel.swarmsimulator.swarmserver.domain.TriggerSource;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SimulationServiceTest {

    private World world;
    private SimulationClock clock;
    private SimulationService simulationService;

    @BeforeEach
    void setUp() {
        world = new World(100, 100, 50);
        clock = new SimulationClock();
        simulationService = new SimulationService(world, clock);
    }

    @Test
    void placeTarget_setsTargetOnWorld() {
        Vector3D position = new Vector3D(50, -30, 25);

        simulationService.placeTarget(position, TriggerSource.OPERATOR_CLICK);

        assertThat(world.target()).isNotNull();
        assertThat(world.target().position()).isEqualTo(position);
    }

    @Test
    void placeTarget_targetTimeStartsAtTheCurrentSimulationTime() {
        clock.advance(3.0);
        simulationService.placeTarget(new Vector3D(50, -30, 25), TriggerSource.OPERATOR_CLICK);

        clock.advance(2.0);

        assertThat(world.target().elapsedSeconds()).isEqualTo(2.0);
    }

    @Test
    void placeTarget_replacesExistingTarget() {
        Vector3D firstPosition  = new Vector3D(10, -10, 5);
        Vector3D secondPosition = new Vector3D(80, -50, 40);
        simulationService.placeTarget(firstPosition, TriggerSource.OPERATOR_CLICK);

        simulationService.placeTarget(secondPosition, TriggerSource.OPERATOR_CLICK);

        assertThat(world.target().position()).isEqualTo(secondPosition);
    }

    @Test
    void placeTarget_nullPosition_throwsNullPointerException() {
        assertThatThrownBy(() -> simulationService.placeTarget(null, TriggerSource.OPERATOR_CLICK))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void placeTarget_replacesFoundTarget_newTargetIsNotFound() {
        Vector3D firstPosition = new Vector3D(10, -10, 5);
        simulationService.placeTarget(firstPosition, TriggerSource.OPERATOR_CLICK);
        world.target().markFound("some-agent");

        Vector3D secondPosition = new Vector3D(80, -50, 40);
        simulationService.placeTarget(secondPosition, TriggerSource.OPERATOR_CLICK);

        assertThat(world.target().isFound()).isFalse();
        assertThat(world.target().position()).isEqualTo(secondPosition);
    }

    @Test
    void placeTarget_outsideSearchArea_throwsAndKeepsPreviousTarget() {
        // A target outside the search area can never be found by a drone.
        Vector3D insidePosition = new Vector3D(50, -30, 25);
        simulationService.placeTarget(insidePosition, TriggerSource.OPERATOR_CLICK);
        Vector3D belowSeabed = new Vector3D(50, -150, 25);

        assertThatThrownBy(
                () -> simulationService.placeTarget(belowSeabed, TriggerSource.OPERATOR_CLICK))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(world.target().position()).isEqualTo(insidePosition);
    }
}
