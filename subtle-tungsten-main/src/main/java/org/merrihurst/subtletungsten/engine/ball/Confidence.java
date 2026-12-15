package org.merrihurst.subtletungsten.engine.ball;

/**
 * How sure of themselves the batter and the bowler of a ball are, from how they've done in the matches before this
 * one: a run of scores, or of wickets, lifts it, and a run of failures lowers it. Each is from -1, as low as it goes,
 * through 0, which changes nothing, to 1. It's what they bring into the match and keep through it, so the balls don't
 * change it. Only the attribute-based calculator models it (see {@link BallOdds#withConfidence}).
 *
 * @param batter the batter's confidence, which counts while they're getting set: a batter in form starts more surely,
 *               and one out of it is scratchy until they've got their eye in
 * @param bowler the bowler's confidence, which counts all the time: a bowler among the wickets finds a few more
 */
public record Confidence(double batter, double bowler) {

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
}
