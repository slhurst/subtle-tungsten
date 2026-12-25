package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.ball.WindOdds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * The rulebook for which field to set. It draws no random numbers and works only from what it's given, so it answers
 * the same way when asked again. It only picks presets that {@linkplain FieldPreset#suits suit}, so its fields are
 * always legal.
 */
public final class FieldChooser {

    /** How far a batter's short-ball ability must be below their overall rating before they get a short-ball trap. */
    static final int SHORT_BALL_WEAKNESS = 10;

    /** A batter who has faced fewer balls than this is new, and worth attacking. */
    static final int NEW_BATTER_BALLS = 12;

    /** The balls after which a batter is set in a multi-day match. */
    static final int SET_IN_MULTI_DAY = 60;

    /** The balls after which a batter is set in a limited-overs match. */
    static final int SET_IN_LIMITED_OVERS = 20;

    /** The pitch holds its moisture on a first morning, so seamers keep their catchers for a ball this young. */
    static final int MORNING_BALL_OVERS = 30;

    /** A chase in a multi-day match with this few runs left makes every run count. */
    static final int RUNS_TO_DEFEND = 50;

    /**
     * Late in a multi-day match, a side still needing this many isn't going to get them, so only wickets matter, unless
     * its batters are still going for them.
     */
    static final int OUT_OF_REACH = 150;

    /** How far through a multi-day match, from 0 to 1, a chase is late. */
    static final double LATE_IN_MATCH = 0.8;

    /** How much shorter the rope must be on the other side before a deep fielder is moved across to it. */
    static final double SHORT_SIDE_MARGIN_M = 2;

    /**
     * As {@link #SHORT_SIDE_MARGIN_M}, on a day with a wind, whose carry counts as the rope being nearer or further. It
     * takes more than a breath to move a fielder: about 6 mph straight across on a round ground.
     */
    static final double WINDY_MARGIN_M = 4;

    /** Each deep position's {@link #mirror}, worked out once, as a captain asks for each before every over. */
    private static final Map<Position, Position> MIRRORS = mirrors();

    private FieldChooser() {
    }

    /**
     * In this order of preference: everyone saves the single when a few runs would settle a chase; a side blocking on
     * the last day of a multi-day match is attacked, as it's batting out a draw; a hopeless late chase in a multi-day
     * match is attacked, and a nearly finished one defended; the death and powerplay have their
     * own fields; a new batter is attacked, except in a T20; so is any batter facing a seamer with a new ball in a
     * multi-day match; a batter weak to the short ball gets a trap from a quick bowler; a batter who isn't yet set is
     * attacked by a spinner into the rough; a set batter is defended against. Failing all of those, or if the choice
     * doesn't suit, the field is the standard one. Whichever it is, a fielder may be moved to guard against a ramp or a
     * reverse sweep a batter has been playing.
     * <p>
     * The traps and catchers come after the new batter and the new ball, and the rough is only attacked before the
     * batter is set, so that the computer's fields take wickets about as fast as standard fields do: each catcher is
     * worth a wicket now and then, and the batters a captain attacks are the likeliest to get out anyway.
     *
     * @param current the over about to be bowled or in progress, with the batter on strike
     * @param stage   what the captain can see of the match
     * @param ballAge how many overs old the ball is
     */
    public static FieldSetting choose(Innings innings, PartOver current, MatchStage stage, int ballAge) {
        return set(preference(innings, current, stage, ballAge), innings, current, stage, true);
    }

    /**
     * @return the standard field, set as {@link #choose} would set it but guarding against nobody in particular: what a
     * captain who misses the call sets, as they don't see what the situation asks for
     */
    public static FieldSetting standard(Innings innings, PartOver current, MatchStage stage) {
        return set(FieldPreset.STANDARD, innings, current, stage, false);
    }

    private static FieldSetting set(FieldPreset preferred, Innings innings, PartOver current, MatchStage stage,
                                    boolean guarding) {
        InningsPhase phase = innings.phase();
        BowlingAttributes bowling = current.bowler().bowlingAttributes();
        FieldPreset preset = preferred;
        if (!preset.suits(innings.getMatchType(), phase, bowling.style())) {
            preset = FieldPreset.STANDARD;
        }
        // Overs alternate ends, and balls are hit from the end they're bowled towards
        GroundEffect ground = new GroundEffect(stage.boundary(), End.of(innings.getOvers().size()).opposite());
        // A side saving the single has everybody where they're wanted already
        UnorthodoxThreat threat = guarding && preferred != FieldPreset.SAVE_THE_SINGLE ? threat(innings, current) : null;
        Field field = preset.field(phase, bowling.style()).thinnedTo(innings.getBowlingTeam().fielders());
        if (threat != null) {
            field = threat.guard(field, innings.getMatchType(), phase);
        }
        field = towardsTheShortSide(field, ground, stage.weather().wind(),
                current.striker().battingAttributes().hand(), innings.getMatchType(), phase,
                threat == null ? null : threat.zone());
        return new FieldSetting(field, preset);
    }

    /**
     * @return the place a batter at the crease has been sending unorthodox shots to in a limited-overs match, or
     * {@code null} if neither has: the striker first, as they face the next ball. In a multi-day match the catchers are
     * worth more than a fielder there
     */
    private static UnorthodoxThreat threat(Innings innings, PartOver current) {
        if (innings.getMatchType().isMultiDay()) {
            return null;
        }
        for (Player batter : Arrays.asList(current.striker(), current.nonStriker())) {
            Optional<UnorthodoxThreat> threat = batter == null ? Optional.empty()
                    : UnorthodoxThreat.of(innings, current, batter);
            if (threat.isPresent()) {
                return threat.get();
            }
        }
        return null;
    }

    /**
     * Moves the one deep fielder who gains the most by it to the mirror of their position on the other side of the
     * wicket, if nobody is in the deep there and the rope is at least {@link #SHORT_SIDE_MARGIN_M} shorter there, as
     * more shots reach a short boundary. It's a tie-break within a preset, so the move must keep the field legal, and
     * on a round ground nobody moves.
     *
     * @param ground the ground, turned to the end the over is bowled towards
     */
    static Field towardsTheShortSide(Field field, GroundEffect ground, BattingHand hand, MatchType type,
                                     InningsPhase phase) {
        return towardsTheShortSide(field, ground, Wind.CALM, hand, type, phase, null);
    }

    /**
     * As {@link #towardsTheShortSide(Field, GroundEffect, BattingHand, MatchType, InningsPhase)}, in a wind, which makes
     * the side it blows towards the short one, as shots carry further that way (see {@link WindOdds#carryM}).
     *
     * @param guarded a zone whose deep fielder stays, as a batter has been sending unorthodox shots there, or
     *                {@code null} if there's none
     */
    static Field towardsTheShortSide(Field field, GroundEffect ground, Wind wind, BattingHand hand, MatchType type,
                                     InningsPhase phase, Zone guarded) {
        if (ground.boundary().circular() && wind.calm()) {
            return field;
        }
        Position from = null;
        Position to = null;
        double most = wind.calm() ? SHORT_SIDE_MARGIN_M : WINDY_MARGIN_M;
        for (Position deep : field.positions()) {
            if (deep.depth() != Depth.DEEP || deep.zone() == guarded) {
                continue;
            }
            Position mirror = MIRRORS.get(deep);
            if (field.count(mirror.zone(), Depth.DEEP) > 0) {
                continue;
            }
            double gain = distanceM(ground, wind, deep, hand) - distanceM(ground, wind, mirror, hand);
            if (gain > most
                    && FieldRestrictions.check(field.move(deep, mirror), type, phase).isEmpty()) {
                from = deep;
                to = mirror;
                most = gain;
            }
        }
        return from == null ? field : field.move(from, to);
    }

    private static Map<Position, Position> mirrors() {
        Map<Position, Position> mirrors = new EnumMap<>(Position.class);
        for (Position position : Position.values()) {
            if (position.depth() == Depth.DEEP) {
                mirrors.put(position, mirror(position));
            }
        }
        return Collections.unmodifiableMap(mirrors);
    }

    /**
     * @return the deep position nearest the mirror of this one on the other side of the wicket
     */
    private static Position mirror(Position deep) {
        return Arrays.stream(Position.values())
                .filter(p -> p.depth() == Depth.DEEP && p.isLegSide() != deep.isLegSide())
                .min(Comparator.comparingInt(p -> Math.abs(p.angle() + deep.angle())))
                .orElseThrow();
    }

    /**
     * @return how far a hit that way has to be to clear the rope, in the metres it would take in a calm
     */
    private static double distanceM(GroundEffect ground, Wind wind, Position position, BattingHand hand) {
        return ground.boundary().distanceTowards(ground.bearing(position.angle(), hand))
                - WindOdds.carryM(wind, ground, position.angle(), hand);
    }

    private static FieldPreset preference(Innings innings, PartOver current, MatchStage stage, int ballAge) {
        boolean multiDay = innings.getMatchType().isMultiDay();
        BowlingAttributes bowling = current.bowler().bowlingAttributes();
        boolean spin = bowling.style().isSpin();
        Player striker = current.striker();
        BattingAttributes batting = striker.battingAttributes();
        FieldPreset attack = spin ? FieldPreset.SPIN_ATTACKING : FieldPreset.ATTACKING;
        FieldPreset defend = spin ? FieldPreset.SPIN_DEFENSIVE : FieldPreset.DEFENSIVE;

        // A long, because an innings outside a match may have no limit on its overs
        long oversLeft = (long) innings.getMaxOvers() - innings.getOvers().size();
        Integer needed = innings.getRunsToWin() == null ? null : innings.getRunsToWin() - runs(innings, current);
        if (needed != null) {
            long ballsLeft = (long) innings.getMatchType().ballsPerOver() * oversLeft - Over.legalBalls(current.balls());
            if (needed <= 2 || (!multiDay && ballsLeft <= 6 && needed <= ballsLeft)) {
                return FieldPreset.SAVE_THE_SINGLE;
            }
        }
        // In a multi-day match an innings' limit is the time left in the match, so a side blocking with no more than a
        // day's overs left is batting out a draw on the last day. Unless a run or two would win it, it's crowded however
        // many runs it needs, as only wickets can win the match now
        if (multiDay && oversLeft <= innings.getMatchType().getOversPerDay()
                && innings.getAggression(striker) == BattingAggression.DEFEND) {
            return attack;
        }
        if (needed != null) {
            // A side still going for the runs hasn't given up on them, however many it needs, so the field isn't
            // given up on them either
            if (multiDay && needed >= OUT_OF_REACH && stage.progress() >= LATE_IN_MATCH
                    && innings.getAggression(striker) != BattingAggression.ATTACK) {
                return attack;
            }
            if (multiDay && needed <= RUNS_TO_DEFEND) {
                return defend;
            }
        }

        int faced = innings.ballsFaced(striker, current);
        boolean set = faced >= (multiDay ? SET_IN_MULTI_DAY : SET_IN_LIMITED_OVERS);
        boolean attacking = innings.getAggression(striker) == BattingAggression.ATTACK;
        InningsPhase phase = innings.phase();
        if (phase == InningsPhase.DEATH_OVERS) {
            return FieldPreset.DEATH;
        }
        if (phase == InningsPhase.POWERPLAY) {
            // The standard field has the more catchers, so it stays until the batter looks like hurting
            return set || attacking ? FieldPreset.POWERPLAY : FieldPreset.STANDARD;
        }
        if (faced < NEW_BATTER_BALLS) {
            // A T20 side can't afford the runs a ring of catchers gives away once the powerplay is over
            return innings.getMatchType().tempo() == MatchType.Tempo.TWENTY20 ? FieldPreset.STANDARD : attack;
        }
        if (multiDay && !spin && (ballAge < AttributeBasedBallCalculator.NEW_BALL_OVERS
                || ((stage.firstSession() || stage.weather().light().underLights())
                && ballAge < MORNING_BALL_OVERS))) {
            return FieldPreset.ATTACKING;
        }
        if (!spin && bowling.speedAsMensInMph(stage.category()) >= TargetChooser.SHORT_BALL_MPH
                && batting.overallRating() - batting.shortBallAbility() >= SHORT_BALL_WEAKNESS) {
            return FieldPreset.SHORT_BALL_TRAP;
        }
        // Overs alternate ends, and balls land at the end they're bowled towards
        End landing = End.of(innings.getOvers().size()).opposite();
        if (spin && !set && stage.footmarks().patches().stream()
                .anyMatch(rough -> rough.end() == landing && TargetChooser.worthAimingAt(rough, batting.hand(),
                        WideLines.of(stage.matchType())))) {
            return FieldPreset.SPIN_ATTACKING;
        }
        return set ? defend : FieldPreset.STANDARD;
    }

    private static int runs(Innings innings, PartOver current) {
        // The innings keeps what its finished overs come to, where adding up every ball of a long chase before each
        // over was one of the larger costs of setting a field
        int runs = innings.getRunsInFinishedOvers();
        for (BallResult ball : current.balls()) {
            runs += ball.runs();
        }
        return runs;
    }
}
