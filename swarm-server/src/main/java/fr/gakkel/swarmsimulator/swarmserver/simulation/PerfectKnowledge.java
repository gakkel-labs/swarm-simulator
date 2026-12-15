package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.Predator;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneIdentity;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneKnowledge;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Gives each drone what it knows, from the true world (ADR-0016). For now a drone knows the
 * truth: its estimated position is its true position, it knows exactly where the other drones
 * are, and it hears every message of the others at once (#233). The navigation error (#209) and
 * the acoustic modem (#180) change only this place.
 */
final class PerfectKnowledge {

    private PerfectKnowledge() {
    }

    /**
     * What each of {@code drones} knows now, in the same order. They know each other, and no
     * other drone of {@code world}. {@code identities} says which drone of the fleet each one is.
     * Each drone hears the {@code messagesSent} of the others, never its own, and reads
     * {@code clockSeconds} on its clock.
     */
    static List<DroneKnowledge> ofEach(List<Agent> drones, World world,
                                       Function<Agent, DroneIdentity> identities,
                                       double clockSeconds, List<DroneMessage> messagesSent) {
        Motion[] motions = drones.stream().map(Agent::motion).toArray(Motion[]::new);
        List<Obstacle> obstacles = List.copyOf(world.obstacles());
        Optional<Vector3D> threatPosition =
                Optional.ofNullable(world.predator()).map(Predator::position);
        List<DroneKnowledge> knowledge = new ArrayList<>(drones.size());
        for (int index = 0; index < drones.size(); index++) {
            DroneIdentity identity = identities.apply(drones.get(index));
            knowledge.add(new DroneKnowledge(identity, motions[index], allBut(index, motions),
                    world.searchArea(), world.height(), obstacles, threatPosition, clockSeconds,
                    heardBy(identity, messagesSent)));
        }
        return knowledge;
    }

    private static List<DroneMessage> heardBy(DroneIdentity identity,
                                              List<DroneMessage> messagesSent) {
        if (messagesSent.isEmpty()) {
            return List.of();
        }
        return messagesSent.stream()
                .filter(message -> message.senderLaunchIndex() != identity.launchIndex())
                .toList();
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
