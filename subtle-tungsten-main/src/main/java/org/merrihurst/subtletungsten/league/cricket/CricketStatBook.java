package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * Cricket's {@link StatBook}: a player's batting and bowling, each their overall rating, and a wicketkeeper's keeping,
 * as the career's pages showed them before they took them from the sport. It holds nothing, so one serves every
 * career.
 */
public final class CricketStatBook implements StatBook {

    public static final CricketStatBook INSTANCE = new CricketStatBook();

    static final Rating BATTING = new Rating("BATTING", "Bat", "Batting rating", "batting");
    static final Rating BOWLING = new Rating("BOWLING", "Bowl", "Bowling rating", "bowling");

    static final Rating KEEPING = new Rating("KEEPING", "Keep", "Wicketkeeping rating", "keeping");
    static final Rating COMPOSURE = new Rating("COMPOSURE", "Comp", "Composure", "composure");
    static final Rating STAMINA = new Rating("STAMINA", "Stam", "Stamina", "stamina");
    static final Rating DEATH = new Rating("DEATH", "Death", "Bowling at the death", "at the death");
    static final Rating CLOSE_CATCHING = new Rating("CLOSE_CATCHING", "Close", "Close catching", "close catching");
    static final Rating THROWING = new Rating("THROWING", "Throw", "Throwing", "throwing");

    private static final List<Rating> RATINGS = List.of(BATTING, BOWLING);

    /**
     * The finer ratings (docs/player-attributes.md), for a club after a batter who keeps their head, a bowler for long
     * spells or the death, a slip, an arm in the deep.
     */
    private static final List<Rating> FINER = List.of(COMPOSURE, STAMINA, DEATH, CLOSE_CATCHING, THROWING);

    private static final List<Column> COLUMNS = List.of(new Column("Bat", "BATTING", "Batting", true),
            new Column("Bowl", "BOWLING", "Bowling", true), new Column("Bowls", null, null, false),
            new Column("Keep", "KEEPING", "Wicketkeeping", true));

    private CricketStatBook() {
    }

    @Override
    public List<Rating> ratings() {
        return RATINGS;
    }

    @Override
    public List<Rated> rate(LeaguePlayer player) {
        Player cricketer = Cricketer.player(player);
        return List.of(new Rated(BATTING, cricketer.battingAttributes().overallRating()),
                new Rated(BOWLING, cricketer.bowlingAttributes().overallRating()));
    }

    @Override
    public String speciality(LeaguePlayer player) {
        return Cricketer.player(player).wicketkeeper() ? "wicketkeeper" : null;
    }

    /**
     * @return their batting and bowling, how they bowl, and a wicketkeeper's keeping, since everyone has a keeping
     * rating but only a keeper's means anything to a club
     */
    @Override
    public List<String> summary(LeaguePlayer player) {
        Player cricketer = Cricketer.player(player);
        List<String> said = new ArrayList<>();
        rate(player).forEach(rated -> said.add(rated.rating().noun() + " " + rated.value()));
        said.add(cricketer.bowlingAttributes().bowlingType());
        if (cricketer.wicketkeeper()) {
            said.add("keeping " + cricketer.fielding().keeping());
        }
        return List.copyOf(said);
    }

    @Override
    public List<Rating> searched() {
        return List.of(BATTING, BOWLING, KEEPING);
    }

    @Override
    public List<Rating> finer() {
        return FINER;
    }

    @Override
    public OptionalInt scout(LeaguePlayer player, Rating rating) {
        Player p = Cricketer.player(player);
        return switch (rating.key()) {
            case "BATTING" -> OptionalInt.of(p.battingAttributes().overallRating());
            case "BOWLING" -> OptionalInt.of(p.bowlingAttributes().overallRating());
            // Everyone has a keeping rating, but only a wicketkeeper's means anything to a club
            case "KEEPING" -> p.wicketkeeper() ? OptionalInt.of(p.fielding().keeping()) : OptionalInt.empty();
            case "COMPOSURE" -> OptionalInt.of(p.battingAttributes().composure());
            case "STAMINA" -> OptionalInt.of(p.bowlingAttributes().stamina());
            case "DEATH" -> OptionalInt.of(p.bowlingAttributes().death());
            case "CLOSE_CATCHING" -> OptionalInt.of(p.fielding().closeCatching());
            case "THROWING" -> OptionalInt.of(p.fielding().throwing());
            default -> throw new IllegalArgumentException("Cricket has no rating " + rating.key());
        };
    }

    @Override
    public List<Column> scoutColumns() {
        return COLUMNS;
    }

    @Override
    public List<Cell> scoutCells(LeaguePlayer player) {
        Player p = Cricketer.player(player);
        OptionalInt keeping = scout(player, KEEPING);
        return List.of(new Cell(String.valueOf(p.battingAttributes().overallRating()), true),
                new Cell(String.valueOf(p.bowlingAttributes().overallRating()), true),
                new Cell(p.bowlingAttributes().bowlingType(), false),
                new Cell(keeping.isPresent() ? String.valueOf(keeping.getAsInt()) : "", true));
    }
}
