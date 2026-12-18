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
}
