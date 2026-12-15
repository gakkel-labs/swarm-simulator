package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import java.util.Locale;

/**
 * Two fleets compared scenario by scenario, on the same scenario set (#83): is the difference of
 * their success probabilities real, or only luck?
 *
 * <p>Only the scenarios that one fleet succeeds and the other fails say something: the ones both
 * succeed, or both fail, are the same for the two fleets. If the two fleets were as good, each of
 * these scenarios would go to one or the other like a coin toss. The difference is called real
 * when a fair coin would give such an uneven count less than 5 times in 100 (a sign test, also
 * called the McNemar test).
 *
 * <p>A value object: no id, never changes.
 *
 * @param onlyFirstSucceeds  the scenarios that the first fleet succeeds and the second fails
 * @param onlySecondSucceeds the scenarios that the second fleet succeeds and the first fails
 */
public record FleetComparison(int onlyFirstSucceeds, int onlySecondSucceeds) {

    // Less than 5 chances in 100 of being luck: the usual limit, also used by the margin of error.
    private static final double LUCK_LIMIT = 0.05;

    public FleetComparison {
        if (onlyFirstSucceeds < 0 || onlySecondSucceeds < 0) {
            throw new IllegalArgumentException("scenario counts must be >= 0, got "
                    + onlyFirstSucceeds + " and " + onlySecondSucceeds);
        }
    }

    /**
     * Compares {@code first} and {@code second} scenario by scenario.
     *
     * @throws IllegalArgumentException when they were not scored on the same scenarios
     */
    public static FleetComparison of(ScenarioSuccesses first, ScenarioSuccesses second) {
        if (first.scenarioCount() != second.scenarioCount()) {
            throw new IllegalArgumentException("two fleets are compared on the same scenarios: "
                    + first.scenarioCount() + " and " + second.scenarioCount() + " scenarios");
        }
        int onlyFirst = 0;
        int onlySecond = 0;
        for (int scenario = 0; scenario < first.scenarioCount(); scenario++) {
            boolean firstSucceeded = first.succeeded().get(scenario);
            boolean secondSucceeded = second.succeeded().get(scenario);
            if (firstSucceeded && !secondSucceeded) {
                onlyFirst++;
            } else if (secondSucceeded && !firstSucceeded) {
                onlySecond++;
            }
        }
        return new FleetComparison(onlyFirst, onlySecond);
    }

    /** True when a difference this uneven comes from luck less than 5 times in 100. */
    public boolean isRealDifference() {
        return chanceOfLuck() < LUCK_LIMIT;
    }

    /** For example "better on 12 scenarios, worse on 2: a real difference". */
    public String describe() {
        return String.format(Locale.ROOT, "better on %d scenarios, worse on %d: %s",
                onlyFirstSucceeds, onlySecondSucceeds,
                isRealDifference() ? "a real difference" : "may be luck");
    }

    // The chance that a fair coin, tossed once per differing scenario, gives a count at least as
    // uneven, on one side or the other. Added in logarithms: 2 to the power 1,100 does not fit in
    // a double.
    private double chanceOfLuck() {
        int tosses = onlyFirstSucceeds + onlySecondSucceeds;
        if (tosses == 0) {
            return 1;
        }
        int fewer = Math.min(onlyFirstSucceeds, onlySecondSucceeds);
        double logTerm = -tosses * StrictMath.log(2);
        double oneSide = StrictMath.exp(logTerm);
        for (int heads = 0; heads < fewer; heads++) {
            logTerm += StrictMath.log((double) (tosses - heads) / (heads + 1));
            oneSide += StrictMath.exp(logTerm);
        }
        return Math.min(1, 2 * oneSide);
    }
}
