package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/**
 * Players are identified by name alone, so equality ignores their attributes and form.
 *
 * @param form     rating points added to the player's batting and bowling for one match, positive when they're in
 *                 form and negative when out of it. Squads hold players with no form; each match draws its own, so a
 *                 player's form lasts the whole match but not beyond it.
 * @param fielding how well they catch and keep wicket
 * @param captaincy how well they captain, which only counts for a side's captain (see {@link Team#captain()})
 * @param preference where in the order they like to bat (see {@link BattingPreference}). {@code null}, as a career
 *                   saved before preferences reads back, is {@link BattingPreference#NONE}
 */
public record Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes,
                     boolean wicketkeeper, int form, FieldingAttributes fielding, CaptaincyAttributes captaincy,
                     BattingPreference preference) {

    public Player {
        Objects.requireNonNull(fielding, "fielding");
        Objects.requireNonNull(captaincy, "captaincy");
        preference = preference == null ? BattingPreference.NONE : preference;
    }

    /**
     * A player with no preference for where they bat, as anyone outside a career.
     */
    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes,
                  boolean wicketkeeper, int form, FieldingAttributes fielding, CaptaincyAttributes captaincy) {
        this(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding, captaincy,
                BattingPreference.NONE);
    }

    /**
     * A player whose captaincy nobody has rated, who would captain as an average captain does.
     */
    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes,
                  boolean wicketkeeper, int form, FieldingAttributes fielding) {
        this(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding, CaptaincyAttributes.AVERAGE);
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
        return new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding, captaincy,
                preference);
    }

    /**
     * @return the same player, fielding as given
     */
    public Player withFielding(FieldingAttributes fielding) {
        return new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding, captaincy,
                preference);
    }

    /**
     * The player as they are for a match in which they keep wicket, whether or not it's their job. Somebody standing in
     * keeps only as well as {@link FieldingAttributes#standInKeeping} says, and the engine makes them pay for it as it
     * would any poor keeper: in byes, dropped catches and missed stumpings.
     *
     * @return the same player if they're a wicketkeeper, or else a copy who can keep
     */
    public Player withTheGloves() {
        return wicketkeeper ? this : new Player(name, battingAttributes, bowlingAttributes, true, form,
                fielding.standingInAsKeeper(), captaincy, preference);
    }

    /**
     * @return the same player, captaining as given
     */
    public Player withCaptaincy(CaptaincyAttributes captaincy) {
        return new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding, captaincy,
                preference);
    }

    /**
     * @return the same player, preferring to bat as given
     */
    public Player withPreference(BattingPreference preference) {
        return new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, form, fielding, captaincy,
                preference);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Player player && Objects.equals(name, player.name));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(name);
    }

    public int speedInMph() {
        return bowlingAttributes.speedInMph();
    }
}
