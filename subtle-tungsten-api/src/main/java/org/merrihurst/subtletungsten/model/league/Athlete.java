package org.merrihurst.subtletungsten.model.league;

/**
 * A sport's own view of a player in a career: their attributes, as the sport rates them, which the career carries
 * without knowing what they are. A {@link LeaguePlayer} holds one, and only the sport looks inside it; what the career
 * itself must know of a player it asks of this, so a sport answers in its own terms.
 * <p>
 * An athlete is saved with the career by the sport's own codec, which the save is given rather than knowing the type
 * (see {@code docs/sports-framework.md}).
 */
public interface Athlete {

    /**
     * @return the player's name, which is unique within a career
     */
    String name();

    /**
     * @return how good the player is, out of 100, as the market judges every player against every other: what wages,
     * fees and a club's wish to sign them go by
     */
    int ability();

    /**
     * @return whether the player fills a place in a side that nobody else can, so that a squad must always hold one
     */
    boolean essential();

    /**
     * @return the place in a squad that a club shopping for players counts the player as filling
     */
    SquadPlace place();

    /**
     * @return whether anybody has rated how well the player would captain; one nobody has rated is worth only their
     * ability, and no club misjudges their captaincy
     */
    boolean captaincyRated();

    /**
     * @param misjudged how many points of the sport's measure of captaincy a club has the player's wrong by, 0 for a
     *                  club that sees it as it is
     * @return the points of {@link #ability} the player's captaincy adds to what they're worth to a side, as such a
     * club sees it: none for an average captain or a worse one
     */
    double captaincyWorth(int misjudged);

    /**
     * @param misjudged as for {@link #captaincyWorth}
     * @return whether a club that sees the player's captaincy so would be content with them as its captain
     */
    boolean goodCaptain(int misjudged);

    /**
     * @return what the player is worth to a side, in points of {@link #ability}: their ability and their captaincy.
     * A player who's no better than an average captain is worth their ability, exactly
     */
    default double worth() {
        return ability() + captaincyWorth(0);
    }
}
