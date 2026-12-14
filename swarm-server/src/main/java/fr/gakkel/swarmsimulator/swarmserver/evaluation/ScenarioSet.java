package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * The common set of scenarios of a mission (#82): the wreck somewhere else in each one, and some
 * scenarios with no wreck. It is drawn from the mission and a master seed, never from a fleet, so
 * every fleet configuration passes the same test.
 *
 * <p>A value object: the same mission and master seed always give the same set.
 *
 * @param scenarios the scenarios, in order, at least one
 */
public record ScenarioSet(List<Scenario> scenarios) {

    // SplitMix64 constants: they spread consecutive indexes over the whole range of seeds, so
    // two scenarios of a set never start from close seeds.
    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;
    private static final long MIX_MULTIPLIER_1 = 0xBF58476D1CE4E5B9L;
    private static final long MIX_MULTIPLIER_2 = 0x94D049BB133111EBL;

    // Keeps the draw of the wreck position apart from the random streams of the simulation,
    // which start from the same scenario seed.
    private static final long WRECK_POSITION_SEED_SALT = 0xD6E8FEB86659FD93L;

    public ScenarioSet {
        scenarios = List.copyOf(Objects.requireNonNull(scenarios, "scenarios"));
        if (scenarios.isEmpty()) {
            throw new IllegalArgumentException("a scenario set needs at least one scenario");
        }
    }

    /**
     * Draws {@code scenarioCount} scenarios for {@code mission}. Scenario number {@code i} does
     * not depend on how many there are: 300 scenarios start with the same 50 as a set of 50. The
     * no-wreck scenarios are spread evenly: with a share of 20 %, the third of every five.
     */
    public static ScenarioSet draw(Mission mission, int scenarioCount, long masterSeed) {
        Objects.requireNonNull(mission, "mission");
        if (scenarioCount < 1) {
            throw new IllegalArgumentException(
                    "scenario count must be >= 1, got " + scenarioCount);
        }
        List<Scenario> scenarios = new ArrayList<>(scenarioCount);
        for (int index = 0; index < scenarioCount; index++) {
            long seed = seedOf(index, masterSeed);
            scenarios.add(hasNoWreck(index, mission.noWreckSharePercent())
                    ? Scenario.withoutWreck(seed)
                    : Scenario.withWreckAt(drawWreckPosition(mission, seed), seed));
        }
        return new ScenarioSet(scenarios);
    }

    public int size() {
        return scenarios.size();
    }

    /** How many scenarios have no wreck in the search area. */
    public int noWreckCount() {
        return (int) scenarios.stream()
                .filter(scenario -> scenario.wreckPosition().isEmpty())
                .count();
    }

    // The scenario where the number of no-wreck scenarios due so far goes up by one. Rounded to
    // the nearest, so a small set still gets one, and a share like 32.3 % is not cut by a double.
    private static boolean hasNoWreck(int index, double sharePercent) {
        return Math.round((index + 1.0) * sharePercent / 100)
                > Math.round(index * sharePercent / 100);
    }

    // Every place of the search area has the same chance. The wreck lies on the flat seabed.
    // Backend frame (ADR-0007): X = East, Y = Up (underwater Y < 0), Z = North.
    private static Vector3D drawWreckPosition(Mission mission, long seed) {
        Random positionRandom = new Random(seed ^ WRECK_POSITION_SEED_SALT);
        double eastMeters =
                positionRandom.nextDouble() * mission.searchArea().widthEastMeters();
        double northMeters =
                positionRandom.nextDouble() * mission.searchArea().lengthNorthMeters();
        return new Vector3D(eastMeters, -mission.seabedDepthMeters(), northMeters);
    }

    private static long seedOf(int index, long masterSeed) {
        long mixed = masterSeed + GOLDEN_GAMMA * (index + 1L);
        mixed = (mixed ^ (mixed >>> 30)) * MIX_MULTIPLIER_1;
        mixed = (mixed ^ (mixed >>> 27)) * MIX_MULTIPLIER_2;
        return mixed ^ (mixed >>> 31);
    }
}
