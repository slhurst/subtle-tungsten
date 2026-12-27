package org.merrihurst.career.sport;

import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.CareerLine;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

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
     * A column of a market's results.
     *
     * @param heading its short heading
     * @param key     the key of the rating it orders the results by, or {@code null} if it orders nothing
     * @param title   what the heading stands for, which a page adds "best first" to where it orders, or {@code null}
     * @param numeric whether it's a figure, set to the right, rather than words
     */
    record Column(String heading, String key, String title, boolean numeric) {
        public Column {
            Objects.requireNonNull(heading, "heading");
        }

        /**
         * @return whether the column orders the results, which a page asks rather than whether it has a key, as a
         * template can't tell a missing key from an empty one
         */
        public boolean sorts() {
            return key != null;
        }

        /**
         * @return whether the heading is short for its title, which a page that orders nothing by it shows as an
         * abbreviation; asked for the same reason as {@link #sorts()}
         */
        public boolean abbreviated() {
            return title != null;
        }
    }

    /**
     * A player's entry in one {@link Column}: what it says, and whether it's a figure.
     */
    record Cell(String text, boolean numeric) {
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
     * How a player goes about their game, short enough for a squad's table, with the words it stands for to explain
     * it: cricket's batting hand and bowling, such as "RHB RFM" for a right-handed batter who bowls right-arm
     * fast-medium.
     *
     * @param brief what the table shows
     * @param full  what it stands for, in words
     */
    record Style(String brief, String full) {
        public Style {
            Objects.requireNonNull(brief, "brief");
            Objects.requireNonNull(full, "full");
        }
    }

    /**
     * @return how the player goes about their game, or {@code null} if the sport tells its players apart by nothing
     * but their ratings
     */
    Style style(LeaguePlayer player);

    /**
     * @return what each abbreviation in a {@link #style} stands for, for the key under a table that shows them; none
     * if the sport's players have no style, or it needs no explaining
     */
    default List<Style> styleKey() {
        return List.of();
    }

    /**
     * A part a player plays in a side, worked out from their ratings, as the pages show it and the market searches by
     * it: cricket's keepers, batters, all-rounders and bowlers, or a motorsport's one kind of driver.
     *
     * @param key   what a search or a link names it by, which a saved search keeps
     * @param label what a page calls it
     */
    record Part(String key, String label) {
        public Part {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }

    /**
     * @return every part a player can play, in the order the market offers them to search by
     */
    List<Part> parts();

    /**
     * @return the part the player plays as their ratings stand, one of {@link #parts()}
     */
    Part part(LeaguePlayer player);

    /**
     * @return the part with the key, if the sport has one
     */
    default Optional<Part> part(String key) {
        return parts().stream().filter(p -> p.key().equals(key)).findFirst();
    }

    /**
     * A way of telling players apart beyond their part, which a market can be searched by: how a cricketer bowls, or
     * which hand they bat with. A player may be of several of its kinds, or none, as a left-arm seamer is both of pace
     * and of left-arm pace, and a batter who doesn't bowl is still of some kind of bowler.
     *
     * @param key   what a search names it by, which a saved search keeps
     * @param label what a page calls it
     * @param kinds the kinds a search can ask for, in the order it offers them
     */
    record Trait(String key, String label, List<Kind> kinds) {
        public Trait {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
            kinds = List.copyOf(kinds);
        }

        /**
         * @return whether the trait has a kind with the key
         */
        public boolean has(String kind) {
            return kinds.stream().anyMatch(k -> k.key().equals(kind));
        }
    }

    /**
     * One of a {@link Trait}'s kinds.
     *
     * @param key   what a search names it by, which a saved search keeps
     * @param label what a page calls it
     */
    record Kind(String key, String label) {
        public Kind {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }

    /**
     * @return the traits a market can be searched by, in the order its search offers them; none unless the sport has
     * some
     */
    default List<Trait> traits() {
        return List.of();
    }

    /**
     * @return the trait with the key, if the sport has one
     */
    default Optional<Trait> trait(String key) {
        return traits().stream().filter(t -> t.key().equals(key)).findFirst();
    }

    /**
     * @return whether the player is of the kind, by its key, of the trait, one of {@link #traits()}
     */
    default boolean is(LeaguePlayer player, Trait trait, String kind) {
        return false;
    }

    /**
     * @return what a page says of the player's ratings after their ability, each a few words: their figure in each of
     * {@link #ratings()}, with whatever else the sport says of their game among them, such as "batting 61",
     * "bowling 40", "medium pace", "keeping 70"
     */
    List<String> summary(LeaguePlayer player);

    /**
     * A group of a player's ratings under a heading, as a player's page lists them in full.
     *
     * @param heading what they are of, such as "Batting"
     * @param ratings the player's figure in each, in the order the page lists them
     */
    record Detail(String heading, List<Rated> ratings) {
        public Detail {
            Objects.requireNonNull(heading, "heading");
            ratings = List.copyOf(ratings);
        }
    }

    /**
     * @return every rating of the player's that their page lists, beyond {@link #summary}, in groups. None unless the
     * sport has finer ratings than its headline ones to show
     */
    default List<Detail> details(LeaguePlayer player) {
        return List.of();
    }

    /**
     * @return the ratings a market searches by, each with the lowest figure the user may ask for, and which it can
     * order its results by, in the order its search offers them
     */
    List<Rating> searched();

    /**
     * @return the finer ratings a market can order its results by too, which the results show only when in order of
     * one, for a club after a particular kind of player. Motorsport's might be a driver's wet-weather pace
     */
    List<Rating> finer();

    /**
     * @return the player's figure in the rating, one of {@link #searched()} or {@link #finer()}; or none if it means
     * nothing for them, as a wicketkeeping rating doesn't for a player who doesn't keep wicket
     */
    OptionalInt scout(LeaguePlayer player, Rating rating);

    /**
     * @return the columns a market's results show of each player, in order
     */
    List<Column> scoutColumns();

    /**
     * @return the player's entry in each of {@link #scoutColumns()}, in the same order
     */
    List<Cell> scoutCells(LeaguePlayer player);

    /**
     * @return the rating of {@link #searched()} or {@link #finer()} with the key, if there is one
     */
    default Optional<Rating> scouting(String key) {
        return Stream.concat(searched().stream(), finer().stream())
                .filter(r -> r.key().equals(key)).findFirst();
    }

    /**
     * @return a player's figures from one fixture, as a line their career's are added up from
     */
    CareerLine line(PlayerPerformance performance);

    /**
     * @return who stood out in a fixture, whom a player's accolades count as its player of the match, or empty if
     * nobody did or the sport names nobody; none unless a sport says otherwise
     */
    default Optional<PlayerPerformance> standout(Fixture fixture, FixtureResult result) {
        return Optional.empty();
    }

    /**
     * @return the columns of a player's figures in brief, as a squad's table shows them after the matches each has
     * played, such as cricket's runs and wickets. Motorsport's might be wins and points
     */
    List<Column> briefColumns();

    /**
     * @return the line's entry in each of {@link #briefColumns()}, in the same order
     */
    List<Cell> brief(CareerLine line);

    /**
     * @return the columns of a line of a player's figures in full, after the matches it counts, as their own page
     * shows one for each competition and each season. Motorsport's might be starts' wins, podiums, poles, fastest laps
     * and points
     */
    List<Column> figureColumns();

    /**
     * @return the line's entry in each of {@link #figureColumns()}, in the same order
     */
    List<Cell> figures(CareerLine line);
}
