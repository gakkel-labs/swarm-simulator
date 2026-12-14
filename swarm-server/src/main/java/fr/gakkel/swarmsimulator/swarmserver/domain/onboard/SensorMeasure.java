package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

/**
 * What the search sensor of a drone gives to its software at one step (#216, ADR-0016). The
 * simulation engine plays the sea and the sensor: it knows where the wreck is, and draws if an
 * echo comes back. The drone only gets the result: neither the wreck, nor the chance to see it,
 * which would already tell that the wreck is near.
 */
public enum SensorMeasure {

    /** Nothing but the seabed. */
    NO_ECHO,

    /** Something stands out on the seabed. */
    ECHO
}
