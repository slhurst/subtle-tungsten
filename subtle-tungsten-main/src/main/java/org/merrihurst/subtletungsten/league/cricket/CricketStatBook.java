package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.CareerLine;
import org.merrihurst.subtletungsten.league.cricket.records.PlayerOfTheMatch;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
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

    /** How a player bats and bowls isn't a column here: a market's row shows it as their {@link #style}, in brief. */
    private static final List<Column> COLUMNS = List.of(new Column("Bat", "BATTING", "Batting", true),
            new Column("Bowl", "BOWLING", "Bowling", true), new Column("Keep", "KEEPING", "Wicketkeeping", true));

    /**
     * How a player bowls: the market finds a bowler of a kind of pace or spin, or a left-armer of either. Only a player
     * whose role has them bowl (a bowler or an all-rounder) is found, since a batter who'd rarely be given an over is
     * no answer to a search for a left-arm seamer.
     */
    static final Trait BOWLS = new Trait("BOWLS", "Bowls", List.of(new Kind("PACE", "Pace"),
            new Kind("FAST", "Fast or fast-medium"), new Kind("MEDIUM", "Medium-fast or medium"),
            new Kind("LEFT_ARM_PACE", "Left-arm pace"), new Kind("SPIN", "Spin"), new Kind("FINGER_SPIN", "Finger spin"),
            new Kind("WRIST_SPIN", "Wrist spin"), new Kind("LEFT_ARM_SPIN", "Left-arm spin")));

    /** The hand a player bats with. */
    static final Trait BATS = new Trait("BATS", "Bats", List.of(new Kind("LEFT", "Left-handed"),
            new Kind("RIGHT", "Right-handed")));

    /**
     * Whether a batter's game is to attack or to defend, by which of the two they're better at: an attacking batter
     * for the short formats' hitting, a defensive one for a four-day innings, as the selectors weigh them.
     */
    static final Trait BATTING_GAME = new Trait("BATTING", "Batting", List.of(new Kind("ATTACKING", "Attacking"),
            new Kind("DEFENSIVE", "Defensive")));

    /**
     * How much better a batter must be at attacking than at defending, or the other way round, to be thought of as
     * either: a specialist's two abilities each stray a few points from their overall batting, so a smaller gap would
     * call nearly every batter one or the other, and a player who isn't picked to bat has none at all.
     */
    static final int BATTING_GAME_GAP = 5;

    private static final List<Trait> TRAITS = List.of(BOWLS, BATS, BATTING_GAME);

    private static final List<Column> BRIEF = List.of(new Column("Runs", null, null, true),
            new Column("Wkts", null, "Wickets", true));

    private static final List<Column> FIGURES = List.of(column("Inns"), column("NO"), column("Runs"), column("HS"),
            column("Avg"), column("SR"), column("Overs"), column("Runs"), column("Wkts"), column("Avg"), column("Best"),
            column("Econ"), column("Ct"), column("St"));

    private static final List<Style> STYLE_KEY = spelledOut();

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
        return new Style(batting(hand).brief() + " " + bowling(bowling.arm(), bowling.style()),
                batting(hand).full() + ", " + bowling.bowlingType().toLowerCase(Locale.ROOT));
    }

    /**
     * @return each batting hand, then each way of bowling, right arm before left
     */
    @Override
    public List<Style> styleKey() {
        return STYLE_KEY;
    }

    private static List<Style> spelledOut() {
        List<Style> key = new ArrayList<>(List.of(batting(BattingHand.RIGHT), batting(BattingHand.LEFT)));
        for (BowlingArm arm : List.of(BowlingArm.RIGHT, BowlingArm.LEFT)) {
            for (BowlingStyle style : BowlingStyle.values()) {
                key.add(new Style(bowling(arm, style), arm.description() + " " + style.description()));
            }
        }
        return List.copyOf(key);
    }

    private static Style batting(BattingHand hand) {
        return new Style(hand == BattingHand.LEFT ? "LHB" : "RHB", hand.description() + " batter");
    }

    /**
     * @return how a bowler of the arm and style bowls, as a scorecard's notes write it, wherever a page abbreviates it
     */
    public static String bowling(BowlingArm arm, BowlingStyle style) {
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

    /**
     * @return their batting, bowling and fielding in full. A bowler's detail is their kind's (see
     * {@code BowlingDetail}): a spinner's turn, flight and variation, or a seamer's movement, swing, seam and bounce.
     * Only a wicketkeeper's keeping is listed, as nobody else's means anything
     */
    @Override
    public List<Detail> details(LeaguePlayer player) {
        Player p = Cricketer.player(player);
        BattingAttributes bat = p.battingAttributes();
        BowlingAttributes bowl = p.bowlingAttributes();
        FieldingAttributes field = p.fielding();
        List<Rated> bowling = new ArrayList<>(List.of(rated("Accuracy", bowl.accuracy())));
        if (bowl.style().isSpin()) {
            bowling.addAll(List.of(rated("Turn", bowl.movement()), rated("Flight", bowl.flight()),
                    rated("Variation", bowl.variation())));
        } else {
            bowling.addAll(List.of(rated("Movement", bowl.movement()), rated("Swing", bowl.swing()),
                    rated("Seam", bowl.seam()), rated("Bounce", bowl.bounce())));
        }
        bowling.addAll(List.of(rated("Under pressure", bowl.composure()), new Rated(STAMINA, bowl.stamina()),
                new Rated(DEATH, bowl.death())));
        List<Rated> fielding = new ArrayList<>(List.of(rated("Catching", field.fielding()),
                new Rated(CLOSE_CATCHING, field.closeCatching())));
        if (p.wicketkeeper()) {
            fielding.add(new Rated(KEEPING, field.keeping()));
        }
        fielding.addAll(List.of(rated("Speed", field.speed()), new Rated(THROWING, field.throwing())));
        return List.of(
                new Detail("Batting", List.of(rated("Against seam", bat.seamAbility()),
                        rated("Against spin", bat.spinAbility()), rated("Attacking", bat.aggressiveAbility()),
                        rated("Defending", bat.defensiveAbility()), rated("Running", bat.runningAbility()),
                        rated("Power", bat.powerAbility()), rated("Against the short ball", bat.shortBallAbility()),
                        new Rated(COMPOSURE, bat.composure()))),
                new Detail("Bowling", bowling),
                new Detail("Fielding", fielding));
    }

    /**
     * @return a rating only a player's page lists, which nothing orders by, so its key is never asked for
     */
    private static Rated rated(String title, int value) {
        return new Rated(new Rating(title.toUpperCase(Locale.ROOT).replace(' ', '_'), title, title,
                title.toLowerCase(Locale.ROOT)), value);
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
                new Cell(keeping.isPresent() ? String.valueOf(keeping.getAsInt()) : "", true));
    }

    @Override
    public List<Trait> traits() {
        return TRAITS;
    }

    @Override
    public boolean is(LeaguePlayer player, Trait trait, String kind) {
        Player p = Cricketer.player(player);
        return switch (trait.key()) {
            case "BOWLS" -> bowls(p) && bowlsAs(p.bowlingAttributes(), kind);
            case "BATS" -> p.battingAttributes().hand().name().equals(kind);
            case "BATTING" -> {
                int lead = p.battingAttributes().aggressiveAbility() - p.battingAttributes().defensiveAbility();
                yield switch (kind) {
                    case "ATTACKING" -> lead >= BATTING_GAME_GAP;
                    case "DEFENSIVE" -> -lead >= BATTING_GAME_GAP;
                    default -> false;
                };
            }
            default -> false;
        };
    }

    /**
     * @return whether a bowler is of the kind; a kind the trait doesn't have, which a search is checked for as it's
     * asked, finds nobody
     */
    private static boolean bowlsAs(BowlingAttributes bowling, String kind) {
        BowlingStyle style = bowling.style();
        boolean leftArm = bowling.arm() == BowlingArm.LEFT;
        return switch (kind) {
            case "PACE" -> !style.isSpin();
            case "FAST" -> style == BowlingStyle.FAST || style == BowlingStyle.FAST_MEDIUM;
            case "MEDIUM" -> style == BowlingStyle.MEDIUM_FAST || style == BowlingStyle.MEDIUM;
            case "LEFT_ARM_PACE" -> leftArm && !style.isSpin();
            case "SPIN" -> style.isSpin();
            case "FINGER_SPIN" -> style == BowlingStyle.FINGER_SPIN;
            case "WRIST_SPIN" -> style == BowlingStyle.WRIST_SPIN;
            case "LEFT_ARM_SPIN" -> leftArm && style.isSpin();
            default -> false;
        };
    }

    private static boolean bowls(Player player) {
        Role role = Role.of(player);
        return role != Role.BATTER && role != Role.KEEPER;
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
