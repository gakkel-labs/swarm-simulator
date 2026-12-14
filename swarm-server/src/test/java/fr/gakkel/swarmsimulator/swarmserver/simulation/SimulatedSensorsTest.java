package fr.gakkel.swarmsimulator.swarmserver.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.DronePose;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationClock;
import fr.gakkel.swarmsimulator.swarmserver.domain.Target;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SensorMeasure;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** A hovering drone that faces East and does not move: full chance (0.9) up to 60 m ahead. */
class SimulatedSensorsTest {

    private static final double EAST = 0.0;
    private static final double MISSES = 0.95;
    private static final double SEES = 0.5;

    private final Agent drone = TestDrones.droneAt(TestDrones.scoringHoveringDrone(),
            new Vector3D(500, -100, 500));

    private static Target wreckAt(double east) {
        return new Target(new Vector3D(east, -115, 500), new SimulationClock());
    }

    /** A random generator that gives these values, then fails the test. */
    private static Random drawing(double... values) {
        return new Random() {
            private int next;

            @Override
            public double nextDouble() {
                if (next == values.length) {
                    throw new AssertionError("more draws than expected: " + next);
                }
                return values[next++];
            }
        };
    }

    private SensorMeasure measure(SimulatedSensors sensors, Target wreck) {
        sensors.startStep(wreck, List.of(drone));
        return sensors.measure(drone, drone.position(), new DronePose(drone.position(), EAST));
    }

    @Test
    void measure_wreckOutOfSight_givesNoEchoWithoutAnyDraw() {
        SimulatedSensors sensors = new SimulatedSensors(drawing());

        assertThat(measure(sensors, wreckAt(400))).isEqualTo(SensorMeasure.NO_ECHO);
    }

    @Test
    void measure_wreckInSightAndLuckyDraw_givesAnEcho() {
        SimulatedSensors sensors = new SimulatedSensors(drawing(SEES));

        assertThat(measure(sensors, wreckAt(530))).isEqualTo(SensorMeasure.ECHO);
    }

    @Test
    void measure_sameLookAfterAMiss_givesNoSecondChance() {
        SimulatedSensors sensors = new SimulatedSensors(drawing(MISSES));
        Target wreck = wreckAt(530);

        assertThat(measure(sensors, wreck)).isEqualTo(SensorMeasure.NO_ECHO);
        assertThat(measure(sensors, wreck)).isEqualTo(SensorMeasure.NO_ECHO);
    }

    @Test
    void measure_newWreckAfterAMiss_startsANewLook() {
        // The operator of the live demo can place the wreck again.
        SimulatedSensors sensors = new SimulatedSensors(drawing(MISSES, SEES));

        assertThat(measure(sensors, wreckAt(530))).isEqualTo(SensorMeasure.NO_ECHO);
        assertThat(measure(sensors, wreckAt(530))).isEqualTo(SensorMeasure.ECHO);
    }

    @Test
    void measure_droneThatStoppedSearchingAfterAMiss_startsANewLook() {
        SimulatedSensors sensors = new SimulatedSensors(drawing(MISSES, SEES));
        Target wreck = wreckAt(530);
        measure(sensors, wreck);

        sensors.startStep(wreck, List.of());

        assertThat(measure(sensors, wreck)).isEqualTo(SensorMeasure.ECHO);
    }
}
