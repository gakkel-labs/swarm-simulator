package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.Predator;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneIdentity;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneKnowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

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
     * other drone of {@code world}. {@code identities} says which drone of the fleet each one is.
     */
    static List<DroneKnowledge> ofEach(List<Agent> drones, World world,
                                       Function<Agent, DroneIdentity> identities) {
        Motion[] motions = drones.stream().map(Agent::motion).toArray(Motion[]::new);
        List<Obstacle> obstacles = List.copyOf(world.obstacles());
        Optional<Vector3D> threatPosition =
                Optional.ofNullable(world.predator()).map(Predator::position);
        List<DroneKnowledge> knowledge = new ArrayList<>(drones.size());
        for (int index = 0; index < drones.size(); index++) {
            knowledge.add(new DroneKnowledge(identities.apply(drones.get(index)),
                    motions[index], allBut(index, motions),
                    world.searchArea(), world.height(), obstacles, threatPosition));
        }
        return knowledge;
    }

    // An array, then one immutable list that DroneKnowledge keeps as it is: this runs for each
    // drone at each step.
    private static List<Motion> allBut(int index, Motion[] motions) {
        Motion[] others = new Motion[motions.length - 1];
        System.arraycopy(motions, 0, others, 0, index);
        System.arraycopy(motions, index + 1, others, index, others.length - index);
        return List.of(others);
    }
}
