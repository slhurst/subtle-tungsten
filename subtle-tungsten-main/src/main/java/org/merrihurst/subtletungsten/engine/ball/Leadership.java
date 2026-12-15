package org.merrihurst.subtletungsten.engine.ball;

/**
 * What the batter and the bowler of a ball make of playing under their captains: the rating points each plays above
 * themselves, or below if negative. A captain's management lifts the rest of their side, and the captain plays above
 * or below themselves by how well they carry the job (see {@code Captaincy.lift}). It's the same all match, so the
 * balls don't change it. Only the attribute-based calculator models it, adding it to the player's rating as form is.
 *
 * @param batter the batter's rating points
 * @param bowler the bowler's rating points
 */
public record Leadership(double batter, double bowler) {

    /**
     * Neither side has a captain, or neither captain makes any difference, as in any match outside a career.
     */
    public static final Leadership NONE = new Leadership(0, 0);

    public Leadership {
        if (!Double.isFinite(batter) || !Double.isFinite(bowler)) {
            throw new IllegalArgumentException("Leadership must be a finite number of rating points");
        }
    }

    /**
     * @return whether neither player's captain changes anything
     */
    public boolean none() {
        return batter == 0 && bowler == 0;
    }
}
