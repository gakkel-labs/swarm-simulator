package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * One drone lost on purpose in a resilience run (#234). A value object: two forced losses with
 * the same values are the same loss.
 *
 * @param atSeconds     when the drone is lost, in simulation time
 * @param latestSeconds the end of the time window of the loss: if no drone is in the water from
 *                      {@code atSeconds} to it, the loss does not happen
 * @param droneDraw     from 0 (included) to 1 (excluded): which of the drones in the water at
 *                      that time is lost, the same draw for every fleet of a scenario
 */
public record ForcedLoss(double atSeconds, double latestSeconds, double droneDraw) {

    public ForcedLoss {
        // Written as !(x >= 0) so that NaN is refused too.
        if (!(atSeconds >= 0) || Double.isInfinite(atSeconds)) {
            throw new IllegalArgumentException(
                    "a forced loss needs a time of 0 s or more, got " + atSeconds);
        }
        if (!(latestSeconds >= atSeconds) || Double.isInfinite(latestSeconds)) {
            throw new IllegalArgumentException("the window of a forced loss must end at or after "
                    + atSeconds + " s, got " + latestSeconds);
        }
        if (!(droneDraw >= 0) || droneDraw >= 1) {
            throw new IllegalArgumentException(
                    "the drone draw must be from 0 to below 1, got " + droneDraw);
        }
    }
}
