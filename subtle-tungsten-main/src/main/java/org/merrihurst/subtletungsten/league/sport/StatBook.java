package org.merrihurst.subtletungsten.league.sport;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;
import java.util.Objects;

/**
 * The figures a sport shows of its players on the career's pages that aren't its own, where those pages would
 * otherwise name the sport's ratings themselves. It says which ratings there are, in the order a page shows them, and
 * a player's in each, so that a squad's or an academy's table has a column for each without knowing what they are.
 * Motorsport's would be a driver's racecraft and qualifying pace, say, where cricket's are batting and bowling.
 */
public interface StatBook {

    /**
     * A rating a page shows of every player.
     *
     * @param key     how a page names it, as in a link that orders a table by it, in capitals. It mustn't be one of
     *                the orders a page has whatever the sport, such as NAME, AGE, ABILITY, FORM or CONTRACT, or the
     *                page's own order would be found first
     * @param heading a column's short heading, such as "Bat"
     * @param title   what the heading stands for, such as "Batting rating", which a page may add to
     * @param noun    the rating in a sentence, in lower case, such as "batting" in "batting 61"
     */
    record Rating(String key, String heading, String title, String noun) {
        public Rating {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(heading, "heading");
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(noun, "noun");
        }
    }

    /**
     * A player's figure in one {@link Rating}.
     */
    record Rated(Rating rating, int value) {
    }

    /**
     * @return the ratings a page shows, in the order it shows them
     */
    List<Rating> ratings();

    /**
     * @return the player's figure in each of {@link #ratings()}, in the same order, each naming its rating so that
     * a page can find one by its key
     */
    List<Rated> rate(LeaguePlayer player);

    /**
     * @return the place on a side the player fills that only some players do, as a page says it after where they're
     * from, such as "wicketkeeper"; or {@code null} if they fill none. Motorsport's might be "reserve driver"
     */
    String speciality(LeaguePlayer player);

    /**
     * @return what a page says of the player's ratings after their ability, each a few words: their figure in each of
     * {@link #ratings()}, with whatever else the sport says of their game among them, such as "batting 61",
     * "bowling 40", "medium pace", "keeping 70"
     */
    List<String> summary(LeaguePlayer player);
}
