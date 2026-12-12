package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.PitchAttributes;

/**
 * The sort of pitch a match is played on: where its attributes start and end, and how many features of each kind it
 * has. {@link #BALANCED} follows the curve every pitch did before there were types. Each type's spin rises half as
 * steeply over a match as it once did, about the same midpoint (see {@link PitchAttributes#FRESH}).
 */
public enum PitchType {
    BALANCED("Balanced pitch", PitchAttributes.FRESH, PitchAttributes.WORN, 1, 1, 1),
    GREEN_SEAMER("Green seamer", new PitchAttributes(90, 10, 16), new PitchAttributes(45, 50, 39), 0, 1, 1),
    DUSTBOWL("Dustbowl", new PitchAttributes(50, 20, 54), new PitchAttributes(10, 70, 81), 3, 2, 1),
    ROAD("Road", new PitchAttributes(45, 5, 19), new PitchAttributes(20, 35, 36), 1, 0, 0);

    private final String label;
    private final PitchAttributes fresh;
    private final PitchAttributes worn;
    private final int cracks;
    private final int lowPatches;
    private final int highSpots;

    PitchType(String label, PitchAttributes fresh, PitchAttributes worn, int cracks, int lowPatches, int highSpots) {
        this.label = label;
        this.fresh = fresh;
        this.worn = worn;
        this.cracks = cracks;
        this.lowPatches = lowPatches;
        this.highSpots = highSpots;
    }

    /**
     * @return the pitch as a whole at that point of a match, as for {@link PitchAttributes#at(double, int)}
     */
    public PitchAttributes at(double progress, int days) {
        return PitchAttributes.between(fresh, worn, progress, days);
    }

    public String label() {
        return label;
    }

    public int cracks() {
        return cracks;
    }

    public int lowPatches() {
        return lowPatches;
    }

    public int highSpots() {
        return highSpots;
    }
}
