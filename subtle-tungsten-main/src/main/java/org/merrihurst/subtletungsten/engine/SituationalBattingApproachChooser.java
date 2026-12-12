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
     * @param innings the innings the computer's side is batting in, which the chooser only reads
     * @return how every batter on the side should play the next over
     */
    public BattingAggression choose(Innings innings) {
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
            return NEUTRAL;
        }
        InningsPhase phase = InningsPhase.of(type, innings.getMaxOvers(), innings.getOvers().size());
        if (phase == InningsPhase.DEATH_OVERS) {
            return ATTACK;
        }
        // Attacking on after the first wicket cost too many wickets for a T20's balls per wicket to stay in range
        if (phase == InningsPhase.POWERPLAY && type == MatchType.TWENTY_OVER && innings.getWickets() == 0) {
            return ATTACK;
        }
        return wicketsInHand <= TAIL ? DEFEND : NEUTRAL;
    }

    /**
     * Tells every batter on the side, not just the two at the crease, so that a batter who comes in part way through
     * the over plays the same way.
     */
    public void applyTo(Innings innings) {
        BattingAggression approach = choose(innings);
        innings.getBattingTeam().players().forEach(batter -> innings.setAggression(batter, approach));
    }

    /**
     * @return a normal scoring rate in the format, in runs per over, against which a chase's required rate is judged
     */
    static double parRate(MatchType type) {
        return switch (type) {
            case TEST, FOUR_DAY -> 3.0;
            case FIFTY_OVER -> 5.5;
            case TWENTY_OVER -> 7.5;
        };
    }
}
