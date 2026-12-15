package org.merrihurst.subtletungsten.model.players;

import org.merrihurst.subtletungsten.model.Category;

import java.util.Objects;

/**
 * How a player bowls. Accuracy and movement let two bowlers of the same overall rating succeed in different ways: an
 * accurate one is hard to score off, so builds pressure and bowls few wides, while one who moves the ball a lot takes
 * more wickets and makes more of helpful conditions, but leaks more runs if they aren't also accurate. Each is rated on
 * the same scale as the overall rating, and a bowler whose accuracy and movement both equal it bowls exactly as before
 * they counted.
 *
 * @param overallRating general bowling ability
 * @param speedInMph    the bowler's usual speed
 * @param accuracy      how consistently the bowler hits their line and length, from 0 to 100
 * @param movement      how much the bowler moves the ball, from 0 to 100: swing and seam for a seamer, turn for a
 *                      spinner
 */
public record BowlingAttributes(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph, int accuracy,
                                int movement) {

    /** Slower than the slowest spinners */
    public static final int MIN_SPEED_IN_MPH = 30;
    /** Quicker than the fastest recorded delivery (about 100mph) */
    public static final int MAX_SPEED_IN_MPH = 105;

    public BowlingAttributes {
        Objects.requireNonNull(arm, "arm");
        Objects.requireNonNull(style, "style");
        if (speedInMph < MIN_SPEED_IN_MPH || speedInMph > MAX_SPEED_IN_MPH) {
            throw new IllegalArgumentException("speedInMph must be between " + MIN_SPEED_IN_MPH + " and "
                    + MAX_SPEED_IN_MPH + ": " + speedInMph);
        }
        if (accuracy < 0 || accuracy > 100 || movement < 0 || movement > 100) {
            throw new IllegalArgumentException("accuracy and movement must be between 0 and 100: " + accuracy + ", "
                    + movement);
        }
    }

    /**
     * A bowler whose accuracy and movement both equal their overall rating, as for anyone nobody has rated them for.
     */
    public BowlingAttributes(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph) {
        this(overallRating, arm, style, speedInMph, overallRating, overallRating);
    }

    /**
     * A bowler of the given type who bowls at that type's typical speed.
     */
    public BowlingAttributes(int overallRating, BowlingArm arm, BowlingStyle style) {
        this(overallRating, arm, style, style.typicalSpeedInMph());
    }

    /**
     * @return how fast this bowler would be among men, for a rule written in men's speeds: as far from a man's typical
     * speed for the style as they are from their own category's. A man's is his own speed
     */
    public int speedAsMensInMph(Category category) {
        return speedInMph + style.typicalSpeedInMph() - style.typicalSpeedInMph(category);
    }

    /**
     * @return a man's attributes as a woman's: as far from a woman's typical speed for the style as he is from a
     * man's, and otherwise the same, since ratings are measured against the player's own game
     */
    public BowlingAttributes atWomensSpeed() {
        int gap = style.typicalSpeedInMph() - style.typicalSpeedInMph(Category.WOMEN);
        return new BowlingAttributes(overallRating, arm, style, Math.max(MIN_SPEED_IN_MPH, speedInMph - gap), accuracy,
                movement);
    }

    /**
     * A right-arm medium-fast bowler.
     */
    public BowlingAttributes(int overallRating) {
        this(overallRating, BowlingArm.RIGHT, BowlingStyle.MEDIUM_FAST);
    }

    /**
     * Whether this bowler's stock ball turns away from a batter of the given hand, towards the slips. That's harder to
     * play than one turning in, as it finds the edge more often and is harder to score off. Finger spin turns away
     * from batters who bat with the other hand to the bowling arm (an off-spinner to a left-hander, a slow left-armer
     * to a right-hander), and wrist spin from those who bat with the same hand. Seamers don't turn the ball.
     */
    public boolean turnsAwayFrom(BattingHand hand) {
        boolean sameSide = (arm == BowlingArm.LEFT) == (hand == BattingHand.LEFT);
        return switch (style) {
            case FINGER_SPIN -> !sameSide;
            case WRIST_SPIN -> sameSide;
            case FAST, FAST_MEDIUM, MEDIUM_FAST, MEDIUM -> false;
        };
    }

    /**
     * @return e.g. "Right-arm fast-medium"
     */
    public String bowlingType() {
        return arm.description() + " " + style.description();
    }
}
