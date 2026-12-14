package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;


import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.Random;

/** Free flocking: each drone follows the Boids rules with the neighbors it can perceive. */
public final class BoidsSearchPattern implements SearchPattern {

    private final BoidsRules rules;

    /** {@code wanderRandom} drives the wander force: give it a generator built from the seed. */
    public BoidsSearchPattern(BoidsConfig config, Random wanderRandom) {
        this.rules = new BoidsRules(config, wanderRandom);
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        return rules.steer(knowledge);
    }
}
