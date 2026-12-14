package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.DronePose;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchSensor;
import fr.gakkel.swarmsimulator.swarmserver.domain.SensorDetection;
import fr.gakkel.swarmsimulator.swarmserver.domain.SensorLook;
import fr.gakkel.swarmsimulator.swarmserver.domain.Target;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SensorMeasure;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The search sensors of the drones, played by the engine because they depend on the sea (#216,
 * ADR-0016): they need the true position of the wreck, which no drone knows. They give each drone
 * a {@link SensorMeasure}, and the drone says what it means.
 *
 * <p>The sensor of each drone has a chance to see the wreck in a step ({@link SensorDetection}),
 * and each look of a sensor gives one chance in all ({@link SensorLook}). Every positive chance
 * is drawn from the detection stream, one draw per drone: ask the drones in the sorted order of
 * the world (ADR-0010), and the same seed sees or misses the wreck at the same time.
 */
final class SimulatedSensors {

    private final Random detectionRandom;
    // The drones whose search sensor is looking at the wreck now, by drone id.
    private final Map<UUID, SensorLook> looks = new HashMap<>();
    // The wreck these looks are about: a new wreck placed in the live demo starts new looks.
    private Target wreck;

    SimulatedSensors(Random detectionRandom) {
        this.detectionRandom = Objects.requireNonNull(detectionRandom, "detectionRandom");
    }

    /**
     * To call at each step before {@link #measure}: the wreck to look for, and the drones whose
     * sensor works. A drone that stopped searching (lost, coming up) ends its look.
     */
    void startStep(Target wreckToFind, List<Agent> searchingDrones) {
        if (wreckToFind != wreck) {
            looks.clear();
            wreck = wreckToFind;
        }
        looks.keySet().retainAll(
                searchingDrones.stream().map(Agent::id).collect(Collectors.toSet()));
    }

    /**
     * What the sensor of {@code drone} gives after its move from {@code startPosition} to
     * {@code end} in this step.
     */
    SensorMeasure measure(Agent drone, Vector3D startPosition, DronePose end) {
        SearchSensor sensor = drone.specification().searchSensor();
        double chanceNow = SensorDetection.chance(sensor, startPosition, end, wreck.position());
        boolean keepsLooking = SensorDetection.keepsLooking(sensor, end, wreck.position());
        SensorLook look = looks.getOrDefault(drone.id(), SensorLook.NONE);
        // A side-scan pass ends with its draw: the next pass is a look of its own.
        if (!keepsLooking) {
            looks.remove(drone.id());
        } else if (chanceNow > 0) {
            looks.put(drone.id(), look.seeing(chanceNow));
        }
        double chanceToDraw = look.chanceToDrawNow(chanceNow);
        boolean seen = chanceToDraw > 0 && detectionRandom.nextDouble() < chanceToDraw;
        return seen ? SensorMeasure.ECHO : SensorMeasure.NO_ECHO;
    }
}
