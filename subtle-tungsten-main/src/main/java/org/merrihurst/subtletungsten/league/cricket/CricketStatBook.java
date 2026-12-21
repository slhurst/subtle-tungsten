package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.CareerLine;
import org.merrihurst.subtletungsten.league.cricket.records.PlayerOfTheMatch;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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

    private static final List<Part> PARTS = Arrays.stream(Role.values()).map(Role::part).toList();

    private static final List<Column> COLUMNS = List.of(new Column("Bat", "BATTING", "Batting", true),
            new Column("Bowl", "BOWLING", "Bowling", true), new Column("Bowls", null, null, false),
            new Column("Keep", "KEEPING", "Wicketkeeping", true));

    private static final List<Column> BRIEF = List.of(new Column("Runs", null, null, true),
            new Column("Wkts", null, "Wickets", true));

    private static final List<Column> FIGURES = List.of(column("Inns"), column("NO"), column("Runs"), column("HS"),
            column("Avg"), column("SR"), column("Overs"), column("Runs"), column("Wkts"), column("Avg"), column("Best"),
            column("Econ"), column("Ct"), column("St"));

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
    public List<Part> parts() {
        return PARTS;
    }

    @Override
    public Part part(LeaguePlayer player) {
        return Role.of(Cricketer.player(player)).part();
    }

    @Override
    public String speciality(LeaguePlayer player) {
        return Cricketer.player(player).wicketkeeper() ? "wicketkeeper" : null;
    }

    /**
     * @return the hand they bat with and how they bowl, as a scorecard's notes write them: "RHB RFM", "LHB SLA". A
     * left-arm wrist spinner is "LWS", the name the game now gives what was called the chinaman
     */
    @Override
    public Style style(LeaguePlayer player) {
        Player cricketer = Cricketer.player(player);
        BattingHand hand = cricketer.battingAttributes().hand();
        BowlingAttributes bowling = cricketer.bowlingAttributes();
        return new Style((hand == BattingHand.LEFT ? "LHB" : "RHB") + " " + bowling(bowling.arm(), bowling.style()),
                hand.description() + " batter, " + bowling.bowlingType().toLowerCase(Locale.ROOT));
    }

    private static String bowling(BowlingArm arm, BowlingStyle style) {
        String side = arm == BowlingArm.LEFT ? "L" : "R";
        return switch (style) {
            case FAST -> side + "F";
            case FAST_MEDIUM -> side + "FM";
            case MEDIUM_FAST -> side + "MF";
            case MEDIUM -> side + "M";
            case FINGER_SPIN -> arm == BowlingArm.LEFT ? "SLA" : "OB";
            case WRIST_SPIN -> arm == BowlingArm.LEFT ? "LWS" : "LB";
        };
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

    @Override
    public List<Column> briefColumns() {
        return BRIEF;
    }

    @Override
    public CricketLine line(PlayerPerformance performance) {
        return CricketLine.of(performance);
    }

    @Override
    public Optional<PlayerPerformance> standout(Fixture fixture, FixtureResult result) {
        return PlayerOfTheMatch.of(fixture, result);
    }

    @Override
    public List<Cell> brief(CareerLine figures) {
        CricketLine line = CricketLine.of(figures);
        return List.of(figure(line.runs()), figure(line.wickets()));
    }

    /**
     * @return a batter's innings, not-outs, runs, highest score, average and strike rate, then a bowler's overs,
     * runs, wickets, average, best figures and economy, then catches and stumpings
     */
    @Override
    public List<Column> figureColumns() {
        return FIGURES;
    }

    @Override
    public List<Cell> figures(CareerLine figures) {
        CricketLine l = CricketLine.of(figures);
        return List.of(figure(l.innings()), figure(l.innings() - l.dismissals()), figure(l.runs()),
                figure(l.highScore()), figure(l.battingAverage()), figure(l.strikeRate()),
                // Overs of six, as the page counted them before: a career plays no format with five-ball overs
                new Cell(l.ballsBowled() / 6 + "." + l.ballsBowled() % 6, true), figure(l.runsConceded()),
                figure(l.wickets()), figure(l.bowlingAverage()), new Cell(l.bestFigures(), true),
                figure(l.economy()), figure(l.catches()), figure(l.stumpings()));
    }

    /**
     * @return a figure to two places, or a dash where there's none, as an average without a dismissal
     */
    public static String number(Double value) {
        return value == null ? "-" : String.format("%.2f", value);
    }

    private static Cell figure(int value) {
        return new Cell(String.valueOf(value), true);
    }

    private static Cell figure(Double value) {
        return new Cell(number(value), true);
    }

    private static Column column(String heading) {
        return new Column(heading, null, null, true);
    }
}
