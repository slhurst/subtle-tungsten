package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.BowlingPlan;
import org.merrihurst.subtletungsten.engine.BowlingSituation;
import org.merrihurst.subtletungsten.engine.FieldReader;
import org.merrihurst.subtletungsten.engine.SetUpReader;
import org.merrihurst.subtletungsten.engine.StrikeFarming;
import org.merrihurst.subtletungsten.engine.TargetChooser;
import org.merrihurst.subtletungsten.engine.UnorthodoxShots;
import org.merrihurst.subtletungsten.engine.VariationReader;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.BowlerCraft;
import org.merrihurst.subtletungsten.engine.ball.Confidence;
import org.merrihurst.subtletungsten.engine.ball.Farming;
import org.merrihurst.subtletungsten.engine.ball.Leadership;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * One player's mind: what they perceive of the innings and the decisions that are theirs to make. It holds what the
 * engine counts from the scorecard, and decides where to bowl and how to read the field from that.
 * <p>
 * A mind lasts no longer than a request, as {@link MatchMinds#of} builds it afresh from the scorecard each time. A
 * simulator playing a whole innings keeps its minds instead ({@link MatchMinds.Following}), and before each over
 * {@link #settle} leaves them as a mind built afresh would be. So everything a mind holds beyond who it is and where
 * it's playing is set there, and a new thing for a mind to hold is a new parameter to it. It never draws a random
 * number, so it can't change which numbers decide the balls.
 */
public final class PlayerMind {

    /**
     * The bowling rating points a bowler loses for each whole of nerves, so that the most a derby weighs on anyone
     * (a fifth) costs two points, about twice what a home bowler gains from knowing the ground.
     */
    static final double NERVOUS_BOWLING = 10;

    private final Player player;
    private BattingAggression instruction;
    private double fatigue;
    private final double groundEdge;
    private final double nerves;
    private final double confidence;
    private final double lift;
    private final Map<String, Dismissals> victims;
    private BatterState batterState;
    private Pressure pressure;
    private double roleFit;
    private RecentBalls bowledLately;

    /**
     * A mind that has seen nothing of the innings yet: it learns where the innings has got to from {@link #observe}
     * and {@link #observeBreak}.
     *
     * @param instruction how the captain has told the player to bat
     * @param fatigue     the bowling rating points the player would lose to tiredness if they bowled the next over
     */
    public PlayerMind(Player player, BattingAggression instruction, double fatigue) {
        this(player, instruction, fatigue, 0, BatterState.NEW, Pressure.NONE);
    }

    /**
     * A mind that has already caught up with the innings, as {@link MatchMinds#of} works it out.
     *
     * @param groundEdge  the bowling rating points the player gains from bowling at their own ground, or, if
     *                    negative, loses from bowling at the other side's; 0 at a ground that's neither side's
     * @param batterState where the player's own innings has got to
     * @param pressure    the pressure on the batting side before the next ball
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge,
               BatterState batterState, Pressure pressure) {
        this(player, instruction, fatigue, groundEdge, 0, batterState, pressure);
    }

    /**
     * As {@link #PlayerMind(Player, BattingAggression, double, double, BatterState, Pressure)}, on an occasion the
     * player feels.
     *
     * @param nerves   how much the occasion weighs on the player, which they bring into the match and keep through it
     *                 (see {@code MatchFitness.nerves}): as a batter, the share more likely they are to get out; as a
     *                 bowler, {@value #NERVOUS_BOWLING} rating points for each whole of it. 0 changes nothing
     * @param pressure the pressure on the batting side before the next ball, which the player's nerves are added to
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge, double nerves,
               BatterState batterState, Pressure pressure) {
        this(player, instruction, fatigue, groundEdge, nerves, 0, batterState, pressure);
    }

    /**
     * As {@link #PlayerMind(Player, BattingAggression, double, double, double, BatterState, Pressure)}, for a player
     * who brings their form from the matches before into this one.
     *
     * @param confidence how sure of themselves the player is from those matches, from -1 to 1 (see
     *                   {@link Confidence}), which they keep through the match. 0 changes nothing
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge, double nerves,
               double confidence, BatterState batterState, Pressure pressure) {
        this(player, instruction, fatigue, groundEdge, nerves, confidence, 0, batterState, pressure);
    }

    /**
     * As {@link #PlayerMind(Player, BattingAggression, double, double, double, double, BatterState, Pressure)}, for a
     * player in a side with a captain.
     *
     * @param lift the rating points the player plays above themselves for their captain, or below if negative (see
     *             {@link Captaincy#lift}), which they keep through the match. 0 changes nothing
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge, double nerves,
               double confidence, double lift, BatterState batterState, Pressure pressure) {
        this(player, instruction, fatigue, groundEdge, nerves, confidence, lift, batterState, pressure, Map.of());
    }

    /**
     * As {@link #PlayerMind(Player, BattingAggression, double, double, double, double, double, BatterState, Pressure)},
     * for a bowler who remembers whom they've got out before.
     *
     * @param victims by batter's name, how often the player has got each out in matches before this one
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge, double nerves,
               double confidence, double lift, BatterState batterState, Pressure pressure,
               Map<String, Dismissals> victims) {
        this(player, instruction, fatigue, groundEdge, nerves, confidence, lift, batterState, pressure, victims, 0);
    }

    /**
     * As {@link #PlayerMind(Player, BattingAggression, double, double, double, double, double, BatterState, Pressure,
     * Map)}, for a batter who minds where they bat.
     *
     * @param roleFit the rating points the player plays above themselves for batting where they do in the order, or
     *                below if negative (see {@code BattingPreference.ratingPoints}). 0 changes nothing
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge, double nerves,
               double confidence, double lift, BatterState batterState, Pressure pressure,
               Map<String, Dismissals> victims, double roleFit) {
        this(player, instruction, fatigue, groundEdge, nerves, confidence, lift, batterState, pressure, victims,
                roleFit, RecentBalls.NONE);
    }

    /**
     * As {@link #PlayerMind(Player, BattingAggression, double, double, double, double, double, BatterState, Pressure,
     * Map, double)}, for a bowler who has bowled in the innings.
     *
     * @param bowledLately the kinds of ball the player last bowled, which they and the batters go by
     */
    PlayerMind(Player player, BattingAggression instruction, double fatigue, double groundEdge, double nerves,
               double confidence, double lift, BatterState batterState, Pressure pressure,
               Map<String, Dismissals> victims, double roleFit, RecentBalls bowledLately) {
        this.victims = victims;
        this.player = Objects.requireNonNull(player, "player");
        this.groundEdge = groundEdge;
        if (nerves < 0) {
            throw new IllegalArgumentException("Nerves can't be negative");
        }
        if (!(Math.abs(confidence) <= 1)) {
            throw new IllegalArgumentException("Confidence is from -1 to 1");
        }
        this.nerves = nerves;
        this.confidence = confidence;
        this.lift = lift;
        settle(instruction, fatigue, batterState, pressure, roleFit, bowledLately);
    }

    /**
     * Leaves the mind as one built afresh with these would be, whatever it has observed. The constructor sets
     * everything that can change through here, so that a mind kept from over to over can't differ from a new one.
     */
    void settle(BattingAggression instruction, double fatigue, BatterState batterState, Pressure pressure) {
        settle(instruction, fatigue, batterState, pressure, 0, RecentBalls.NONE);
    }

    /**
     * As {@link #settle(BattingAggression, double, BatterState, Pressure)}, for a batter whose place in the order
     * counts. Where a batter yet to come in would bat moves as others come in, so it's settled before every over.
     */
    void settle(BattingAggression instruction, double fatigue, BatterState batterState, Pressure pressure,
                double roleFit) {
        settle(instruction, fatigue, batterState, pressure, roleFit, RecentBalls.NONE);
    }

    /**
     * As {@link #settle(BattingAggression, double, BatterState, Pressure, double)}, for a player who may have bowled in
     * the innings.
     */
    void settle(BattingAggression instruction, double fatigue, BatterState batterState, Pressure pressure,
                double roleFit, RecentBalls bowledLately) {
        Objects.requireNonNull(bowledLately, "bowledLately");
        Objects.requireNonNull(instruction, "instruction");
        Objects.requireNonNull(batterState, "batterState");
        Objects.requireNonNull(pressure, "pressure");
        if (fatigue < 0) {
            throw new IllegalArgumentException("Fatigue can't be negative");
        }
        this.instruction = instruction;
        this.fatigue = fatigue;
        this.batterState = batterState;
        this.roleFit = roleFit;
        this.bowledLately = bowledLately;
        // The side's pressure, which the player feels with their own nerves
        this.pressure = pressure.feeling(nerves);
    }

    public Player player() {
        return player;
    }

    /**
     * @return how the player means to bat the next ball, which is always what the captain told them. How they play the
     * field within that is {@link #read}
     */
    public BattingAggression intent() {
        return instruction;
    }

    /**
     * What the player makes of the field as a batter, which is their own decision rather than their captain's: how to
     * play it within what they've been told (see {@link FieldReader}).
     *
     * @param standard  the standard field for the phase and bowler, which a batter takes as the usual
     * @param bowlerMph how fast the bowler is, which says whether a field set for the short ball will get it
     */
    public FieldReading read(Field field, Field standard, MatchType matchType, int bowlerMph) {
        return FieldReader.read(field, standard, matchType, instruction, batterState.ballsFaced(),
                player.battingAttributes(), bowlerMph);
    }

    /**
     * Whether the player, as the batter, fancies a ramp, a reverse sweep or a switch hit at this ball, which is their
     * own decision within what they've been told (see {@link UnorthodoxShots}).
     *
     * @return the shots they may play, with how likely each is, or none to play an orthodox one
     */
    public List<UnorthodoxShots.Option> improvise(UnorthodoxShots.Ball ball) {
        return UnorthodoxShots.options(ball, player.battingAttributes(), instruction, batterState.ballsFaced());
    }

    /**
     * What the player makes, as a batter, of the ball a bowler has been setting them up for: how likely they are to
     * read it, which is their own perception (see {@link SetUpReader}), against how well the bowler disguises it.
     */
    public SetUp readSetUp(SetUp.Kind kind, BowlingAttributes bowling) {
        return SetUpReader.read(kind, player.battingAttributes(), batterState.ballsFaced(), bowling);
    }

    /**
     * How likely the player, as the batter, is to pick a variation of {@code bowler}'s before playing it, which is their
     * own perception (see {@link VariationReader}).
     */
    public double chanceOfPicking(Variation.Kind kind, PlayerMind bowler) {
        return VariationReader.chance(kind, player.battingAttributes(), batterState.ballsFaced(),
                bowler.player.bowlingAttributes(), bowler.bowledLately);
    }

    /**
     * Whether the player, as the striker, farms the strike from a partner at the other end who is a tailender: their
     * own decision, as {@link StrikeFarming} makes it.
     *
     * @param partner    the batter at the other end, or {@code null} if there's none to count
     * @param legalBalls the legal balls already bowled in the over
     * @param runsNeeded the runs the batting side still needs to win, if it's chasing
     */
    public Farming farm(Player partner, int legalBalls, OptionalInt runsNeeded) {
        return StrikeFarming.decide(player.battingAttributes(), batterState.ballsFaced(),
                partner == null ? null : partner.battingAttributes(), legalBalls, runsNeeded);
    }

    /**
     * @return the bowling rating points the player would lose to tiredness in the next over, as a captain counts it
     * with {@code Workload}. It's the same for the whole over, so balls don't change it
     */
    public double fatigue() {
        return fatigue;
    }

    /**
     * The rating points the player's bowling is down on what it would be, fresh, at a ground that's neither side's:
     * their {@link #fatigue()}, less what they know of the ground they're bowling at, and more for their nerves. A
     * home bowler knows how it plays, and a visitor has to find out, so it can be negative for a home bowler who isn't
     * tired. A composed bowler feels the nerves less, and a nervy one more (see {@link BowlerCraft#calm}), which
     * multiplies them by exactly 1 for a bowler with no composure of their own. It's taken off the bowler only, which
     * shifts each ball between bat and ball the same way whichever side the home side is on: a home side's bowlers are
     * a little better than they would be, and a visiting side's a little worse, which helps the home batters as much.
     */
    public double bowlingRatingLost() {
        // Left alone in an ordinary match, so that it's decided exactly as before nerves counted
        return nerves == 0 ? fatigue - groundEdge
                : fatigue - groundEdge + nervousBowling(player, nerves);
    }

    /**
     * @return the bowling rating points a player loses to nerves that weigh on them that much
     */
    public static double nervousBowling(Player player, double nerves) {
        return nerves * NERVOUS_BOWLING * BowlerCraft.calm(player.bowlingAttributes());
    }

    /**
     * @return how much the occasion weighs on the player (see
     * {@link #PlayerMind(Player, BattingAggression, double, double, double, BatterState, Pressure)})
     */
    public double nerves() {
        return nerves;
    }

    /**
     * @return how sure of themselves the player is from the matches before this one (see
     * {@link #PlayerMind(Player, BattingAggression, double, double, double, double, BatterState, Pressure)})
     */
    public double confidence() {
        return confidence;
    }

    /**
     * @return how sure of themselves this player, as the batter, and {@code bowler} are as they face each other
     */
    public Confidence facing(PlayerMind bowler) {
        // Left as the constant in an ordinary match, which the calculator knows to leave alone
        return confidence == 0 && bowler.confidence == 0 ? Confidence.NONE
                : new Confidence(confidence, bowler.confidence);
    }

    /**
     * @return the rating points the player plays above themselves for their captain, or below if negative (see
     * {@link Captaincy#lift})
     */
    public double lift() {
        return lift;
    }

    /**
     * @return what this player, as the batter, and {@code bowler} make of playing under their captains
     */
    public Leadership facingUnder(PlayerMind bowler) {
        // Left as the constant without captains, which the calculator knows to leave alone
        return lift == 0 && bowler.lift == 0 ? Leadership.NONE : new Leadership(lift, bowler.lift);
    }

    /**
     * @return the rating points the player plays above themselves as a batter for where they bat in the order, or
     * below if negative: where they came in, or for one yet to, where the next in would bat. So it's only theirs for
     * a batter at the crease or the next in: every batter still waiting is judged at the same place, which only one of
     * them will take
     */
    public double roleFit() {
        return roleFit;
    }

    /**
     * @return how set, tired and nervous the player is as a batter, before the next ball
     */
    public BatterState batterState() {
        return batterState;
    }

    /**
     * @return the pressure on the batting side before the next ball, as the player sees it
     */
    public Pressure pressure() {
        return pressure;
    }

    /**
     * What the player means to bowl next and where, which is their own decision rather than their captain's.
     *
     * @throws IllegalArgumentException if the situation is another bowler's
     */
    public BowlingPlan plan(BowlingSituation situation) {
        if (!player.equals(situation.bowler())) {
            throw new IllegalArgumentException(player.name() + " can't plan another bowler's ball");
        }
        Dismissals before = victims.get(situation.batter().name());
        BowlingSituation remembered = before == null ? situation : situation.withHistory(before);
        // Most have bowled nothing but stock balls lately, which the situation starts from
        return TargetChooser.choose(bowledLately.equals(RecentBalls.NONE) ? remembered
                : remembered.withVariety(remembered.variety().withRecent(bowledLately)));
    }

    /**
     * Takes in a ball once it's been fielded and umpired, so a dropped catch counts as the dot ball it is. Every mind
     * sees every ball, but only the batter who faced it counts it towards their own innings.
     */
    public void observe(BallResult ball) {
        observe(ball, pressure.after(ball), player.equals(ball.batter()));
    }

    /**
     * As {@link #observe(BallResult)}, for a side whose players all feel the same pressure, which works out what it
     * becomes once and not once a player.
     *
     * @param pressureAfter this player's pressure after the ball
     * @param faced         whether this player is the batter who faced it, which the side knows without asking each
     */
    void observe(BallResult ball, Pressure pressureAfter, boolean faced) {
        if (faced) {
            batterState = batterState.after(ball);
        }
        pressure = pressureAfter;
    }

    /**
     * @return the kinds of ball the player last bowled in the innings
     */
    public RecentBalls bowledLately() {
        return bowledLately;
    }

    /**
     * Takes in a ball the player bowled, once it's settled, on top of what every mind does with it.
     */
    public void observeBowled(BallResult ball) {
        bowledLately = bowledLately.after(ball);
    }

    /**
     * Takes in a break in play, which unsettles a set batter.
     */
    public void observeBreak() {
        batterState = batterState.afterBreak();
    }
}
