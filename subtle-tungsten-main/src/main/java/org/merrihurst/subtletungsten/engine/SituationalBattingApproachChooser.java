package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import static org.merrihurst.subtletungsten.model.players.BattingAggression.*;

/**
 * Plays the way a captain would tell batters to from the dressing room, by a few rules of thumb.
 * <ul>
 *     <li>Chasing, a side attacks when the rate it needs is well above a normal scoring rate for the format (further
 *     above it in limited-overs cricket), and
 *     takes no risks when it's well below and only the tail is left.</li>
 *     <li>In a Test a draw is worth saving, so a side chasing a target it can't reach, or can only reach by risking
 *     its last few wickets, bats the time out instead. A target that's well within reach, though, is worth chasing
 *     normally even with only the tail left, as defending would throw away a likely win.</li>
 *     <li>Before that, a side in a multi-day match that no longer has the time to win bats it out too: one with too
 *     few overs left to make up what it's behind by at a normal rate and then bowl the other side out. It's judged by
 *     the overs left as well as the runs, as {@link DeclarationRule} is, so a side well behind starts blocking early,
 *     and even a side ahead does once there's no time left to bowl the other side out.</li>
 *     <li>In limited-overs cricket a side attacks in the death overs, the last fifth of the innings, as wickets lost
 *     then cost few runs. Before that, with only the tail left, it defends so as to last the overs.</li>
 *     <li>In a T20, the openers attack the powerplay while they're still together, to make the most of the field
 *     being up; once one is out, the side plays normally. A 50-over innings is long enough that losing early wickets
 *     costs more than the powerplay gives, so it plays normally.</li>
 * </ul>
 * Otherwise it plays normally. The rates are judged from the overs left in the innings, which in the last innings of a
 * Test is the time left in the match. Like {@link BasedOnPreviousSpellBowlerChooser}, it only sees what both captains
 * can see.
 */
public final class SituationalBattingApproachChooser {

    /**
     * A Test chase needing more than this many times the normal rate is falling behind, so the side attacks, or,
     * without the wickets to risk it, gives up the chase.
     */
    static final double BEHIND = 1.2;

    /**
     * A limited-overs chase needing more than this many times the format's normal rate attacks. It's later than a
     * Test side gives up, as a one-day side has the wickets to catch up with: when sides attacked from
     * {@link #BEHIND}, chases fell away and runs per wicket batting second were well under batting first's.
     */
    static final double LIMITED_OVERS_BEHIND = 1.6;

    /**
     * A Test chase needing more than this many times the normal rate is out of reach, so the side plays for a draw.
     */
    static final double OUT_OF_REACH = 1.5;

    /**
     * A chase needing less than this many times the normal rate is comfortably ahead: no need to hurry.
     */
    static final double AHEAD = 0.75;

    /**
     * The wickets a Test side wants in hand before it goes for a target at more than the normal rate.
     */
    static final int WICKETS_TO_CHASE = 5;

    /**
     * With this many wickets in hand or fewer, only the tail is left to bat.
     */
    static final int TAIL = 3;

    /**
     * The overs it takes to bowl a side out on a last-day pitch, which a side that wants to win must leave itself
     * after it has got ahead. A side bowled at for fewer than this usually survives, so with fewer left there's
     * nothing to be won and only the match to be saved.
     */
    static final int OVERS_TO_BOWL_A_SIDE_OUT = 50;

    /**
     * A format whose innings has at most this many balls, such as a T10, is attacked from the first ball. It's the
     * format's length, so rain cutting a T20 short changes nothing.
     */
    static final int SHORT_INNINGS_BALLS = 72;

    /**
     * Chooses as {@link #choose(Innings, int)} does for an innings that's the first of its match, or played on its
     * own, where the side is ahead by what it has scored.
     */
    public BattingAggression choose(Innings innings) {
        return choose(innings, innings.getRuns());
    }

    /**
     * @param innings the innings the computer's side is batting in, which the chooser only reads
     * @param lead    the runs the side is ahead in the match, counting this innings; negative if it's behind
     * @return how every batter on the side should play the next over
     */
    public BattingAggression choose(Innings innings, int lead) {
        MatchType type = innings.getMatchType();
        int wicketsInHand = innings.getBattingTeam().players().size() - 1 - innings.getWickets();
        // A Test innings outside a match has no limit, Integer.MAX_VALUE overs, so count the balls in a long
        long oversLeft = (long) innings.getMaxOvers() - innings.getOvers().size();
        Integer runsToWin = innings.getRunsToWin();
        if (runsToWin != null) {
            // The required rate as a share of the normal rate. Overs left is never 0 while the innings is in play, but
            // the floor keeps the rate finite if the chooser is ever asked about a finished innings
            double share = (double) (runsToWin - innings.getRuns()) / Math.max(1, oversLeft) / parRate(type);
            if (type.isMultiDay()) {
                boolean tooFewWickets = (share > BEHIND && wicketsInHand < WICKETS_TO_CHASE)
                        || (share > AHEAD && wicketsInHand <= TAIL);
                if (share > OUT_OF_REACH || tooFewWickets) {
                    return DEFEND;
                }
                return share > BEHIND ? ATTACK : NEUTRAL;
            }
            if (share > LIMITED_OVERS_BEHIND) {
                return ATTACK;
            }
            if (share < AHEAD) {
                return wicketsInHand <= TAIL ? DEFEND : NEUTRAL;
            }
        }
        if (type.isMultiDay()) {
            return isOutOfTime(type, lead, oversLeft) ? DEFEND : NEUTRAL;
        }
        // There are too few balls in a very short innings to keep wickets for later
        if (type.maxBalls() <= SHORT_INNINGS_BALLS && wicketsInHand > TAIL) {
            return ATTACK;
        }
        InningsPhase phase = InningsPhase.of(type, innings.getMaxOvers(), innings.getOvers().size());
        if (phase == InningsPhase.DEATH_OVERS) {
            return ATTACK;
        }
        // Attacking on after the first wicket cost too many wickets for a T20's balls per wicket to stay in range
        if (phase == InningsPhase.POWERPLAY && type.tempo() == MatchType.Tempo.TWENTY20 && innings.getWickets() == 0) {
            return ATTACK;
        }
        return wicketsInHand <= TAIL ? DEFEND : NEUTRAL;
    }

    /**
     * Whether a side that isn't chasing has too little time left to win: to make up what it's behind by at a normal
     * rate and still bowl the other side out. An innings outside a match has no limit, so always has the time.
     */
    static boolean isOutOfTime(MatchType type, int lead, long oversLeft) {
        return oversLeft < OVERS_TO_BOWL_A_SIDE_OUT + Math.max(0, -lead) / parRate(type);
    }

    /**
     * As {@link #applyTo(Innings, int)}, for an innings that's the first of its match, or played on its own.
     */
    public void applyTo(Innings innings) {
        applyTo(innings, innings.getRuns());
    }

    /**
     * Tells every batter on the side, not just the two at the crease, so that a batter who comes in part way through
     * the over plays the same way.
     *
     * @param lead the runs the side is ahead in the match, counting this innings; negative if it's behind
     */
    public void applyTo(Innings innings, int lead) {
        BattingAggression approach = choose(innings, lead);
        innings.getBattingTeam().players().forEach(batter -> innings.setAggression(batter, approach));
    }

    /**
     * @return a normal scoring rate in the format, in runs per over, against which a chase's required rate is judged
     */
    static double parRate(MatchType type) {
        return switch (type.tempo()) {
            case LONG -> 3.0;
            case ONE_DAY -> 5.5;
            case TWENTY20 -> 7.5;
        } * type.ballsPerOver() / 6;
    }
}
