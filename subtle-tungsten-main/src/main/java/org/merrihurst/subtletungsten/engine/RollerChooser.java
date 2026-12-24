package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;

/**
 * Which roller a side about to bat should use, from what its captain can see: the sort of pitch, its cracks, how far
 * the match has gone and who bats on it afterwards. {@code RollerEffect} is what each does.
 */
public final class RollerChooser {

    /** How far through a match there's still enough moisture under the surface for the heavy roller to bring up. */
    static final double STILL_MOIST = 0.25;

    /** How far through a match a cracked pitch is dry enough for the heavy roller to break up. */
    static final double DRY = 0.4;

    /** How many cracks make a pitch one to be careful with. */
    static final int BADLY_CRACKED = 2;

    /** The first of a match's innings whose side won't bat again: whoever bats third or fourth. */
    private static final int LAST_TIME_IN = 3;

    private RollerChooser() {
    }

    /**
     * @param match the match, with the innings about to start or go on as its latest
     */
    public static Roller choose(Match match) {
        return choose(match.surface().visible(), match.progress(), match.inningses().size());
    }

    /**
     * Early on, the light roller does the least harm, and a green pitch is best left to dry. After that the heavy one
     * makes for the easiest batting, and its harm comes later. A side batting for the last time leaves that to the
     * other side, or to nobody, but one that may have to bat again on a dry and badly cracked pitch uses the light one.
     *
     * @param pitch  the pitch as it looks, without the features nobody can see
     * @param innings which innings of the match it is, counting from 1
     */
    static Roller choose(PitchSurface pitch, double progress, int innings) {
        if (progress < STILL_MOIST) {
            return pitch.type() == PitchType.GREEN_SEAMER ? Roller.NONE : Roller.LIGHT;
        }
        // Every feature that can be seen is a crack
        boolean breakingUp = progress >= DRY && pitch.features().size() >= BADLY_CRACKED;
        return breakingUp && innings < LAST_TIME_IN ? Roller.LIGHT : Roller.HEAVY;
    }
}
