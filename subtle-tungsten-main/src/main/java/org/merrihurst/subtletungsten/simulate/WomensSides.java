package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

/**
 * Women's sides for calibrating the women's odds, made from men's sides of known strength. There are no women's teams
 * in the static data, and the calibrations shouldn't wait for them. A player's ratings are measured against her own
 * game (see {@code docs/womens-cricket.md}), so only the bowlers' speeds change: each is as far from a woman's typical
 * speed for the style as the man was from a man's.
 */
public final class WomensSides {

    private WomensSides() {
    }

    /**
     * @return the side with the same players, names and ratings, bowling at women's speeds
     */
    public static Team of(Team mens) {
        Player keeper = mens.wicketkeeper();
        return new Team(mens.players().stream().map(WomensSides::of).toList(), mens.name(), mens.id(),
                keeper == null ? null : of(keeper));
    }

    private static Player of(Player man) {
        BowlingAttributes bowling = man.bowlingAttributes();
        int gap = bowling.style().typicalSpeedInMph() - bowling.style().typicalSpeedInMph(Category.WOMEN);
        return new Player(man.name(), man.battingAttributes(), new BowlingAttributes(bowling.overallRating(),
                bowling.arm(), bowling.style(), Math.max(BowlingAttributes.MIN_SPEED_IN_MPH, bowling.speedInMph() - gap),
                bowling.accuracy(), bowling.movement()), man.wicketkeeper(), man.form(), man.fielding());
    }
}
