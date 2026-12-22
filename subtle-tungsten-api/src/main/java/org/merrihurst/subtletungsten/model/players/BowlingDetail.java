package org.merrihurst.subtletungsten.model.players;

/**
 * The finer detail of how a player bowls, beyond their accuracy and movement, each held as a gap in rating points from
 * the rating it's measured against (its headline), so that a bowler whose detail is all zero bowls exactly as one
 * nobody has given any detail. A gap is kept rather than a rating so that it lasts a career as the headline grows and
 * declines, as {@code docs/player-attributes.md} describes. Some of it only means anything for one kind of bowler:
 * {@link BowlingAttributes} reads a seamer's swing, seam and bounce, and a spinner's flight and variation, and leaves
 * the rest at the headline.
 *
 * @param swing     how much more a seamer swings the ball than their movement says, or less if negative
 * @param seam      how much more a seamer moves the ball off the pitch than their movement says
 * @param bounce    how much more steeply a seamer gets the ball to climb than their overall rating says
 * @param flight    how much more a spinner deceives the batter in the air, with drift and dip, than their overall
 *                  rating says
 * @param variation how much more a spinner hides the one that goes straight on than their overall rating says
 * @param composure how much better any bowler keeps their control under pressure than their overall rating says
 */
public record BowlingDetail(int swing, int seam, int bounce, int flight, int variation, int composure) {

    /** No detail of their own, as every player had before there was any. */
    public static final BowlingDetail NEUTRAL = new BowlingDetail(0, 0, 0, 0, 0, 0);

    public BowlingDetail {
        check(swing);
        check(seam);
        check(bounce);
        check(flight);
        check(variation);
        check(composure);
    }

    private static void check(int gap) {
        if (gap < -100 || gap > 100) {
            throw new IllegalArgumentException("A gap from a rating must be between -100 and 100: " + gap);
        }
    }
}
