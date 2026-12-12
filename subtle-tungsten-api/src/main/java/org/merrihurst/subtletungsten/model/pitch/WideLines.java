package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * How far either side of the middle stump a ball may pass the batter before the umpire calls it wide, so a wide follows
 * from where the ball went rather than being drawn apart from it.
 * <p>
 * Limited-overs umpires call wides far more strictly than Test ones: a ball that misses the leg stump and the pads is a
 * wide there, and one beyond the guideline on the off side, while in a Test it must be out of the batter's reach. The
 * distances are on the scale of where the qualitative {@code Delivering} model lands balls, which is narrower than real
 * bowling, so they're set so that each format's wides come at about the rate its odds give when nothing is landed,
 * rather than measured from a real pitch's markings. That's why 50 overs and T20 differ, though their playing
 * conditions don't: a 50-over bowler bowls longer spells and tires, so strays further, and every wide is another ball
 * to bowl, so its lines are further out to keep wides from feeding on themselves.
 *
 * @param offsideCm how far towards the batter's off side the ball must pass, beyond which it's a wide
 * @param legsideCm how far towards the batter's leg side, as a positive distance
 */
public record WideLines(double offsideCm, double legsideCm) {

    /**
     * A Test's lines: a ball must be well out of the batter's reach. The rough turns the ball further late in an
     * innings, so these move with it: a centimetre either way is about a sixth of a Test's wides. They're set so
     * that a balanced pitch's wides come at about the rate drawn without landings. They were 78 and 49 when the rough
     * turned twice as much as it does now.
     */
    public static final WideLines TEST = new WideLines(76, 48);

    /**
     * Further out than a T20's, for the reason above. They were further out still while spinners aimed at the rough
     * outside the off stump in one-day matches, which gave away wides of its own.
     */
    public static final WideLines FIFTY_OVER = new WideLines(47, 30);

    /** The strictest: a ball only a little down the leg side or well outside off is a wide. */
    public static final WideLines TWENTY_OVER = new WideLines(44, 27);

    public WideLines {
        if (!(offsideCm > PitchSpot.HALF_STUMPS_CM) || !(legsideCm > PitchSpot.HALF_STUMPS_CM)) {
            throw new IllegalArgumentException("A wide line must be outside the stumps: " + offsideCm + ", " + legsideCm);
        }
    }

    public static WideLines of(MatchType matchType) {
        return switch (matchType) {
            case TEST, FOUR_DAY -> TEST;
            case FIFTY_OVER -> FIFTY_OVER;
            case TWENTY_OVER -> TWENTY_OVER;
        };
    }

    /**
     * @param passing where the ball passed the batter, on the line it reached them
     * @return whether a ball passing there is a wide to a batter of this hand. A ball exactly on a line isn't
     */
    public boolean isWide(PitchSpot passing, BattingHand hand) {
        double offside = passing.offsideCm(hand);
        return offside > offsideCm || offside < -legsideCm;
    }
}
