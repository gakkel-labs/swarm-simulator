package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * Which way the lines of the lawnmower go (#225): from south to north, or from west to east.
 *
 * <p>The lawnmower always draws south-north lines, in its own "line frame". For west-east lines,
 * the line frame swaps east and north: a search area of 7 x 2 km becomes 2 x 7 km, the lines are
 * drawn as usual, and the direction of the drone is swapped back. Swapping twice gives the
 * starting point again, so the same method goes in and out of the line frame.
 */
public enum LineDirection {
    SOUTH_NORTH("south-north"),
    WEST_EAST("west-east");

    private final String label;

    LineDirection(String label) {
        this.label = label;
    }

    /** For example "west-east", in the results of the scoring and the optimizer. */
    public String label() {
        return label;
    }

    /** A point or a direction, from the search area to the line frame, or back. */
    public Vector3D swapIfWestEast(Vector3D vector) {
        return this == WEST_EAST ? new Vector3D(vector.z(), vector.y(), vector.x()) : vector;
    }

    /** The search area as the line frame sees it. */
    public SearchArea swapIfWestEast(SearchArea searchArea) {
        return this == WEST_EAST
                ? new SearchArea(searchArea.lengthNorthMeters(), searchArea.widthEastMeters())
                : searchArea;
    }
}
