package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;


import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

/** Free flocking: each drone follows the Boids rules with the neighbors it can perceive. */
public final class BoidsSearchPattern implements SearchPattern {

    private final BoidsRules rules;

    /** {@code wanderRandom} drives the wander force: build it from the seed. */
    public BoidsSearchPattern(BoidsConfig config, PerDroneRandom wanderRandom) {
        this.rules = new BoidsRules(config, wanderRandom);
    }

    @Override
    public Vector3D steer(DroneKnowledge knowledge) {
        return rules.steer(knowledge);
    }
}
