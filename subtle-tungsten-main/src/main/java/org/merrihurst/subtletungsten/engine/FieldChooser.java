package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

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

    /** Late in a multi-day match, a side still needing this many isn't going to get them, so only wickets matter. */
    static final int OUT_OF_REACH = 150;

    /** How far through a multi-day match, from 0 to 1, a chase is late. */
    static final double LATE_IN_MATCH = 0.8;

    private FieldChooser() {
    }

    /**
     * In this order of preference: everyone saves the single when a few runs would settle a chase; a hopeless late
     * chase in a multi-day match is attacked, and a nearly finished one defended; the death and powerplay have their
     * own fields; a new batter is attacked, except in a T20; so is any batter facing a seamer with a new ball in a
     * multi-day match; a batter weak to the short ball gets a trap from a quick bowler; a batter who isn't yet set is
     * attacked by a spinner into the rough; a set batter is defended against. Failing all of those, or if the choice
     * doesn't suit, the field is the standard one.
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
        InningsPhase phase = innings.phase();
        BowlingAttributes bowling = current.bowler().bowlingAttributes();
        FieldPreset preset = preference(innings, current, stage, ballAge);
        if (!preset.suits(innings.getMatchType(), phase, bowling.style())) {
            preset = FieldPreset.STANDARD;
        }
        return new FieldSetting(preset.field(phase, bowling.style()), preset);
    }

    private static FieldPreset preference(Innings innings, PartOver current, MatchStage stage, int ballAge) {
        boolean multiDay = innings.getMatchType().isMultiDay();
        BowlingAttributes bowling = current.bowler().bowlingAttributes();
        boolean spin = bowling.style().isSpin();
        Player striker = current.striker();
        BattingAttributes batting = striker.battingAttributes();
        FieldPreset attack = spin ? FieldPreset.SPIN_ATTACKING : FieldPreset.ATTACKING;
        FieldPreset defend = spin ? FieldPreset.SPIN_DEFENSIVE : FieldPreset.DEFENSIVE;

        if (innings.getRunsToWin() != null) {
            int needed = innings.getRunsToWin() - runs(innings, current);
            // A long, because an innings outside a match may have no limit on its overs
            long ballsLeft = 6L * (innings.getMaxOvers() - innings.getOvers().size())
                    - Over.legalBalls(current.balls());
            if (needed <= 2 || (!multiDay && ballsLeft <= 6 && needed <= ballsLeft)) {
                return FieldPreset.SAVE_THE_SINGLE;
            }
            if (multiDay && needed >= OUT_OF_REACH && stage.progress() >= LATE_IN_MATCH) {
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
            return innings.getMatchType() == MatchType.TWENTY_OVER ? FieldPreset.STANDARD : attack;
        }
        if (multiDay && !spin && (ballAge < AttributeBasedBallCalculator.NEW_BALL_OVERS
                || (stage.firstSession() && ballAge < MORNING_BALL_OVERS))) {
            return FieldPreset.ATTACKING;
        }
        if (!spin && bowling.speedInMph() >= TargetChooser.SHORT_BALL_MPH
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
        return innings.getOvers().stream().flatMap(o -> o.ballResults().stream()).mapToInt(BallResult::runs).sum()
                + current.balls().stream().mapToInt(BallResult::runs).sum();
    }
}
