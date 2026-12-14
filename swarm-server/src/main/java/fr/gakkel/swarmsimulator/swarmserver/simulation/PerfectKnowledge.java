package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.Predator;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneKnowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Gives each drone what it knows, from the true world (ADR-0016). For now a drone knows the
 * truth: its estimated position is its true position, and it knows exactly where the other
 * drones are. The navigation error (#209) and the acoustic modem (#180) change only this place.
 */
final class PerfectKnowledge {

    private PerfectKnowledge() {
    }

    /**
     * What each of {@code drones} knows now, in the same order. They know each other, and no
     * other drone of {@code world}.
     */
    static List<DroneKnowledge> ofEach(List<Agent> drones, World world) {
        List<Motion> motions = drones.stream().map(Agent::motion).toList();
        List<Obstacle> obstacles = List.copyOf(world.obstacles());
        Optional<Vector3D> threatPosition =
                Optional.ofNullable(world.predator()).map(Predator::position);
        List<DroneKnowledge> knowledge = new ArrayList<>(drones.size());
        for (int index = 0; index < drones.size(); index++) {
            List<Motion> otherDrones = new ArrayList<>(motions);
            otherDrones.remove(index);
            knowledge.add(new DroneKnowledge(motions.get(index), otherDrones,
                    world.searchArea(), world.height(), obstacles, threatPosition));
        }
        return knowledge;
    }
}
