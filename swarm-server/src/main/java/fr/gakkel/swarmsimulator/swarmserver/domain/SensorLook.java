package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * One look of a drone's search sensor at the wreck: the steps in a row where the sensor has a
 * chance to see it (#179). Over a whole look, the chance of detection is the best chance of the
 * look, whatever the length of a step: a drone that comes closer to the wreck in its fan is not
 * stuck with the small chance it had at the far edge, and a drone that stays on the wreck does not
 * get a new chance at every step.
 *
 * <p>Each step draws only what the look has not drawn yet: if the best chance so far was
 * {@code b} and is now {@code c > b}, the step draws {@code (c - b) / (1 - b)}, the chance to
 * detect now knowing that the earlier draws missed.
 *
 * @param bestChance the best chance of the look so far, 0 before the look starts
 */
public record SensorLook(double bestChance) {

    /** No look yet: the sensor has not seen the wreck since its last look ended. */
    public static final SensorLook NONE = new SensorLook(0.0);

    public SensorLook {
        if (!(bestChance >= 0 && bestChance <= 1)) {
            throw new IllegalArgumentException("bestChance must be in [0, 1], got " + bestChance);
        }
    }

    /** The chance to draw in this step, when the sensor now has {@code chanceNow}. */
    public double chanceToDrawNow(double chanceNow) {
        if (chanceNow <= bestChance) {
            return 0.0;
        }
        return (chanceNow - bestChance) / (1.0 - bestChance);
    }

    /** The look after a step where the sensor had {@code chanceNow}. */
    public SensorLook seeing(double chanceNow) {
        return new SensorLook(Math.max(bestChance, chanceNow));
    }
}
