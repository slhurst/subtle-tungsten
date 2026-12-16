package org.merrihurst.subtletungsten.engine.ball;

/**
 * How sure of themselves the batter and the bowler of a ball are, from how they've done in the matches before this
 * one: a run of scores, or of wickets, lifts it, and a run of failures lowers it. Each is from -1, as low as it goes,
 * through 0, which changes nothing, to 1. It's what they bring into the match and keep through it, so the balls don't
 * change it. Only the attribute-based calculator models it (see {@link #apply}).
 *
 * @param batter the batter's confidence, which counts while they're getting set: a batter in form starts more surely,
 *               and one out of it is scratchy until they've got their eye in
 * @param bowler the bowler's confidence, which counts all the time: a bowler among the wickets finds a few more
 */
public record Confidence(double batter, double bowler) {

    /**
     * How much less likely a batter in the best of form is to get out on the first ball they face, as a share of the
     * usual chance, and how much more likely one in the worst of it is. It fades as {@link Temperament#unsettled} does,
     * as form shows most before a batter has got their eye in: once in, they're in. Getting set makes a new batter
     * about twice as likely to get out as a set one 
     * ({@link Temperament#NEW_BATTER_WICKET_RISK}), so this takes back up to a quarter of that.
     */
    static final double CONFIDENT_START = 0.25;

    /**
     * How much more often a batter in the best of form scores off a ball while getting set, as a share of the usual
     * chance, and how much less often one in the worst of it does. It fades as {@link #CONFIDENT_START} does.
     */
    static final double CONFIDENT_SCORING = 0.1;

    /**
     * How much more likely a bowler in the best of form is to take a wicket with any ball, as a share of the usual
     * chance, and how much less likely one in the worst of it is. It's small, as the bowler's form already adds to
     * their rating for the match: this is the part that comes from believing in it.
     */
    static final double CONFIDENT_BOWLING = 0.05;

    /**
     * Neither player has anything to be sure or unsure of, as in any match outside a career.
     */
    public static final Confidence NONE = new Confidence(0, 0);

    public Confidence {
        if (!(Math.abs(batter) <= 1) || !(Math.abs(bowler) <= 1)) {
            throw new IllegalArgumentException("Confidence is from -1 to 1");
        }
    }

    /**
     * @return whether neither player's confidence changes anything
     */
    public boolean none() {
        return batter == 0 && bowler == 0;
    }

    /**
     * Adjusts an approach for how sure of themselves the batter and the bowler are from the matches before this one:
     * the batter's counts while they're getting set, and the bowler's on every ball. With no
     * confidence either way the approach is given back as it was, without a sum, so a match outside a career plays
     * exactly as before confidence counted.
     */
    Approach apply(Approach approach, BatterState batter) {
        if (none()) {
            return approach;
        }
        double start = this.batter * Temperament.unsettled(Temperament.settled(batter));
        double wicketFactor = (1 - CONFIDENT_START * start) * (1 + CONFIDENT_BOWLING * bowler);
        double scoringFactor = 1 + CONFIDENT_SCORING * start;
        return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor() * scoringFactor,
                approach.boundaryFactor(), approach.sixFactor());
    }
}
