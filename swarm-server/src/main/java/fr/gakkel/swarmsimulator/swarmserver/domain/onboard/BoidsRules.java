package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.List;
import java.util.Objects;
import java.util.Random;

public final class BoidsRules {

    private static final double MIN_SEPARATION_DISTANCE = 1e-10;
    private static final double OBSTACLE_FALLOFF = 5.0;

    private final BoidsConfig config;
    private final PerDroneRandom wanderRandom;

    /** {@code wanderRandom} drives the wander force: build it from the simulation's seed. */
    public BoidsRules(BoidsConfig config, PerDroneRandom wanderRandom) {
        this.config = Objects.requireNonNull(config, "config");
        this.wanderRandom = Objects.requireNonNull(wanderRandom, "wanderRandom");
    }

    /**
     * Each neighbour pushes away with a strength from 1, when it touches the drone, down to 0 at
     * the edge of the separation radius of the pair: (radius - distance) / radius. The pushes add
     * up, and the result is never longer than 1, like the other rules (#246).
     */
    public Vector3D separation(Vector3D position, List<TooCloseNeighbor> neighbors) {
        if (neighbors.isEmpty()) return Vector3D.ZERO;

        Vector3D sum = Vector3D.ZERO;
        for (TooCloseNeighbor neighbor : neighbors) {
            Vector3D away = position.subtract(neighbor.position());
            double distance = away.magnitude();
            double radius = neighbor.separationRadiusMeters();
            if (distance > MIN_SEPARATION_DISTANCE && distance < radius) {
                double strength = (radius - distance) / radius;
                sum = sum.add(away.scale(strength / distance));
            }
        }
        return sum.magnitude() > 1.0 ? sum.normalize() : sum;
    }

    public Vector3D alignment(List<Motion> neighbors) {
        if (neighbors.isEmpty()) return Vector3D.ZERO;

        Vector3D sum = Vector3D.ZERO;
        for (Motion neighbor : neighbors) {
            sum = sum.add(neighbor.velocity());
        }
        return sum.normalize();
    }

    public Vector3D cohesion(Vector3D position, List<Motion> neighbors) {
        if (neighbors.isEmpty()) return Vector3D.ZERO;

        Vector3D sum = Vector3D.ZERO;
        for (Motion neighbor : neighbors) {
            sum = sum.add(neighbor.position());
        }
        Vector3D centroid = sum.scale(1.0 / neighbors.size());
        return centroid.subtract(position).normalize();
    }

    /** The limits are the sides of the search area, the surface and the flat seabed. */
    public Vector3D boundaryRepulsion(Vector3D position, SearchArea searchArea,
                                      double seabedDepthMeters) {
        double radius = config.boundaryRepulsionRadius();
        Vector3D force = Vector3D.ZERO;

        force = force.add(wallForce(position.x(), 1, 0, 0, radius));
        force = force.add(wallForce(searchArea.widthEastMeters() - position.x(), -1, 0, 0, radius));
        // Y goes from the seabed (negative) to 0 at the surface (ADR-0007).
        force = force.add(wallForce(position.y() + seabedDepthMeters, 0, 1, 0, radius));
        force = force.add(wallForce(-position.y(), 0, -1, 0, radius));
        force = force.add(wallForce(position.z(), 0, 0, 1, radius));
        force = force.add(wallForce(searchArea.lengthNorthMeters() - position.z(),
                0, 0, -1, radius));

        // normalize() returns ZERO when forces cancel (e.g. agent equidistant from two opposing
        // walls in a very small world) — no repulsion is the correct silent behaviour in that case
        return force.normalize();
    }

    // (nx, ny, nz) is already a unit vector — passed literally as (±1, 0, 0) etc. by boundaryRepulsion.
    // Scaling by 1/dist (instead of normalizing) is intentional: an inverse-distance force grows as the
    // agent approaches the wall, producing a smooth turn rather than a constant push.
    private static Vector3D wallForce(double dist, double nx, double ny, double nz, double radius) {
        if (dist >= radius || dist < MIN_SEPARATION_DISTANCE) return Vector3D.ZERO;
        double inverseDistanceMagnitude = 1.0 / dist;
        return new Vector3D(nx * inverseDistanceMagnitude, ny * inverseDistanceMagnitude, nz * inverseDistanceMagnitude);
    }

    // Unlike the other rules, obstacleAvoidance does NOT normalize its output: the magnitude
    // grows exponentially as the agent approaches a sphere surface, so navigation curves
    // smoothly around obstacles instead of snapping at the threshold. Walls (boundaryRepulsion)
    // form a closed box and can stay binary; obstacles must be steered around, so they need
    // distance-modulated force. the cruise speed clamp in Simulation keeps things bounded.
    public Vector3D obstacleAvoidance(Vector3D position, List<Obstacle> obstacles) {
        if (obstacles.isEmpty()) return Vector3D.ZERO;

        double avoidanceRadius = config.obstacleAvoidanceRadius();
        Vector3D total = Vector3D.ZERO;
        for (Obstacle obstacle : obstacles) {
            Vector3D delta = position.subtract(obstacle.position());
            double distance = delta.magnitude();
            double gap = distance - obstacle.radius();
            // skip degenerate case (agent at center → no direction) and obstacles beyond the threshold
            if (distance < MIN_SEPARATION_DISTANCE || gap >= avoidanceRadius) continue;

            double normalizedGap = Math.max(gap, 0) / avoidanceRadius;
            double strength = StrictMath.exp(-OBSTACLE_FALLOFF * normalizedGap);
            total = total.add(delta.scale(strength / distance));  // delta/distance is the unit direction
        }
        return total;
    }

    /** A push in a random direction, drawn from the generator of the drone. */
    static Vector3D wander(Random ownRandom) {
        double dx = ownRandom.nextDouble(-1, 1);
        double dy = ownRandom.nextDouble(-1, 1);
        double dz = ownRandom.nextDouble(-1, 1);
        // normalize() returns ZERO if all components are 0 (probability ≈ 0) — silent no-op is acceptable
        return new Vector3D(dx, dy, dz).normalize();
    }

    // Inverse-square repulsion (same pattern as obstacleAvoidance: not normalised so force grows
    // sharply as the threat closes in, giving a reactive flee rather than a constant drift).
    public Vector3D threatFlee(Vector3D position, Vector3D threatPosition) {
        Vector3D away = position.subtract(threatPosition);
        double dist = away.magnitude();
        if (dist > config.threatFleeRadius() || dist < MIN_SEPARATION_DISTANCE) return Vector3D.ZERO;
        return away.scale(1.0 / (dist * dist));
    }

    // package-private: classical Boids composition (separation + alignment + cohesion).
    // Public callers must use steer(knowledge) which adds environmental forces.
    Vector3D steer(Vector3D position, List<TooCloseNeighbor> tooClose, List<Motion> heard) {
        return separation(position, tooClose).scale(config.separationWeight())
                .add(alignment(heard).scale(config.alignmentWeight()))
                .add(cohesion(position, heard).scale(config.cohesionWeight()));
    }

    /**
     * Every rule together, from what the drone knows. It aligns with and joins the drones its
     * modem hears, and moves away from those closer than the wider of their two swaths: closer,
     * their sonars would see the same seabed (#245, the zones of Couzin et al. 2002).
     */
    public Vector3D steer(DroneKnowledge knowledge) {
        Vector3D position = knowledge.estimatedPosition();
        DroneIdentity identity = knowledge.identity();
        List<KnownDrone> heard = knowledge.neighborsWithin(identity.modemRangeMeters());
        List<TooCloseNeighbor> tooClose = heard.stream()
                .map(other -> new TooCloseNeighbor(other.position(),
                        identity.separationRadiusWith(other.launchIndex())))
                .filter(neighbor -> isCloserThan(position, neighbor))
                .toList();
        List<Motion> heardMotions = heard.stream().map(KnownDrone::motion).toList();
        Vector3D result = steer(position, tooClose, heardMotions)
                .add(boundaryRepulsion(position, knowledge.searchArea(),
                        knowledge.seabedDepthMeters()).scale(config.boundaryRepulsionWeight()))
                .add(obstacleAvoidance(position, knowledge.obstacles())
                        .scale(config.obstacleAvoidanceWeight()));
        if (knowledge.threatPosition().isPresent()) {
            result = result.add(threatFlee(position, knowledge.threatPosition().get())
                    .scale(config.threatFleeWeight()));
        }
        result = result.add(wander(wanderRandom.of(identity.launchIndex()))
                .scale(config.wanderWeight()));
        return result;
    }

    // Squared distances: no square root in the loop the Boids run the most.
    private static boolean isCloserThan(Vector3D position, TooCloseNeighbor neighbor) {
        double radius = neighbor.separationRadiusMeters();
        return position.distanceSquaredTo(neighbor.position()) < radius * radius;
    }
}
