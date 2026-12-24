package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.mind.RecentBalls;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

/**
 * The rulebook for how likely a batter is to pick a bowler's variation (see {@link VariationChooser}), as
 * {@link SetUpReader} is for the ball they've been set up for. A better player of that kind of bowling than the bowler
 * is at hiding it picks it more often, as does one who has been in a while, or who has seen a lot of it lately. It draws
 * no random numbers: {@link Variations} draws whether they do.
 */
public final class VariationReader {

    /** The chance that a batter new to the crease picks the variation of a bowler as good as they are. */
    static final double BASE_CHANCE = 0.45;

    /** What each point the batter's ability is above the bowler's skill at the ball adds to the chance. */
    static final double PER_POINT = 0.01;

    /** What a set batter adds to the chance, from having watched the bowler's hand for a while. */
    static final double SET = 0.12;

    /** How many balls a batter takes to get the full {@link #SET}. */
    static final int SET_BALLS = 30;

    /**
     * What each of the same variation among the bowler's recent balls adds to the chance: one bowled four times in two
     * overs has given away about as much again as a batter's being set.
     */
    static final double PER_RECENT = 0.05;

    /** The chance is kept between this and 1 less it, as nobody always picks a bowler, or never does. */
    static final double LEAST_CHANCE = 0.1;

    private VariationReader() {
    }

    /**
     * @param ballsFaced how many balls the batter has faced this innings
     * @param recent     what the bowler has bowled lately, before this ball
     * @return the chance that the batter picks the ball, from 0 to 1
     */
    public static double chance(Variation.Kind kind, BattingAttributes batting, int ballsFaced,
                                BowlingAttributes bowling, RecentBalls recent) {
        int ability = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
        double chance = BASE_CHANCE + (ability - VariationChooser.skill(kind, bowling)) * PER_POINT
                + SET * Math.min(1.0, (double) ballsFaced / SET_BALLS) + PER_RECENT * recent.count(kind);
        return Math.clamp(chance, LEAST_CHANCE, 1 - LEAST_CHANCE);
    }
}
