package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/**
 * Players are identified by name alone, so equality ignores their attributes and form.
 *
 * @param form     rating points added to the player's batting and bowling for one match, positive when they're in
 *                 form and negative when out of it. Squads hold players with no form; each match draws its own, so a
 *                 player's form lasts the whole match but not beyond it.
 * @param fielding how well they catch and keep wicket
 */
public record Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes,
                     boolean wicketkeeper, int form, FieldingAttributes fielding) {

    public Player {
        Objects.requireNonNull(fielding, "fielding");
    }

    /**
     * A player with average fielding.
     */
    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes, boolean wicketkeeper,
                  int form) {
        this(name, battingAttributes, bowlingAttributes, wicketkeeper, form, FieldingAttributes.AVERAGE);
    }

    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes, boolean wicketkeeper) {
        this(name, battingAttributes, bowlingAttributes, wicketkeeper, 0);
    }

    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {
        this(name, battingAttributes, bowlingAttributes, false);
    }

    /**
     * @return the same player, in the given form for a match
     */
    public Player withForm(int form) {
        return new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding);
    }

    /**
     * @return the same player, fielding as given
     */
    public Player withFielding(FieldingAttributes fielding) {
        return new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Player player && Objects.equals(name, player.name);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(name);
    }

    public int speedInMph() {
        return bowlingAttributes.speedInMph();
    }
}
