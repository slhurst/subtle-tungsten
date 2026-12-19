package org.merrihurst.subtletungsten.model.players;

import org.merrihurst.subtletungsten.model.league.Category;

/**
 * How a bowler bowls, with how fast a bowler of each style typically bowls in each category. Women's seamers bowl about
 * 15 to 20 mph slower than men's and spinners about 6 slower ({@code docs/womens-cricket.md}), so a 73 mph woman is as
 * quick among women as a 90 mph man is among men.
 */
public enum BowlingStyle {
    FAST("fast", 90, 73),
    FAST_MEDIUM("fast-medium", 85, 69),
    MEDIUM_FAST("medium-fast", 80, 65),
    MEDIUM("medium", 75, 61),
    FINGER_SPIN("finger spin", 52, 46),
    WRIST_SPIN("wrist spin", 50, 44);

    private final String description;
    private final int typicalSpeedInMph;
    private final int womensTypicalSpeedInMph;

    BowlingStyle(String description, int typicalSpeedInMph, int womensTypicalSpeedInMph) {
        this.description = description;
        this.typicalSpeedInMph = typicalSpeedInMph;
        this.womensTypicalSpeedInMph = womensTypicalSpeedInMph;
    }

    public String description() {
        return description;
    }

    /**
     * @return a man's typical speed, as every bowler's was before women's cricket was played
     */
    public int typicalSpeedInMph() {
        return typicalSpeedInMph;
    }

    public int typicalSpeedInMph(Category category) {
        return switch (category) {
            case MEN -> typicalSpeedInMph;
            case WOMEN -> womensTypicalSpeedInMph;
        };
    }

    public boolean isSpin() {
        return this == FINGER_SPIN || this == WRIST_SPIN;
    }
}
