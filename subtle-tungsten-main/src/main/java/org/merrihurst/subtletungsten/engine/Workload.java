package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableMap;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How much bowling the fielding side's bowlers have done, and so how tired they are. Tiredness has two parts:
 * <ul>
 *     <li>the spell, which builds with each over a bowler bowls and wears off with each over they rest, including the
 *     over bowled from the other end in the middle of a spell, and faster still over lunch or tea. It's gone by the
 *     next morning</li>
 *     <li>the day's workload, which only builds, and which is halved overnight, so a bowler who bowled a lot
 *     yesterday starts today a little tired</li>
 * </ul>
 * Quicker bowlers put more effort into each over, so tire sooner. Breaks only fall in a match split into days.
 * <p>
 * This is what a captain sees of their bowlers, not anything hidden: everyone can count the overs. It holds what the
 * bowlers carry into the innings and when the breaks fall, and works out the rest from the innings' overs, so it
 * stays the same for the whole innings.
 *
 * @param carried         each bowler's tiredness at the start of the innings; those not listed start fresh
 * @param startElapsed    how many overs of the match's time had gone when the innings started
 * @param oversPerSession how many overs each session lasts, or 0 if there are no breaks
 */
public record Workload(ImmutableMap<Player, Tiredness> carried, int startElapsed, int oversPerSession) {

    /**
     * The spell tiredness a bowler sheds for each over they don't bowl. A spell adds an over's effort, at most 1, for
     * each over bowled and takes this off for the over at the other end, so a fast bowler's spell tiredness builds
     * by half an over each over, and a spinner's builds slowly.
     */
    static final double RECOVERY_PER_OVER = 0.5;

    /**
     * Lunch or tea rests a bowler as much as this many overs of play do, which clears a normal spell.
     */
    static final int OVERS_RESTED_PER_BREAK = 10;

    /**
     * How much of a day's workload counts towards tiredness: a fast bowler who has bowled 20 overs today is as tired,
     * once rested, as one an over into a spell.
     */
    static final double WORKLOAD_WEIGHT = 0.05;

    /**
     * The share of a day's workload still felt the next morning.
     */
    static final double OVERNIGHT_CARRY = 0.5;

    /**
     * Tiredness up to this costs a bowler nothing, so a fast bowler only starts to feel a spell in its
     * fourth over.
     */
    static final double FRESH = 1.5;

    /**
     * Bowling rating points lost per unit of tiredness beyond {@link #FRESH}. A fresh fast bowler loses about 3 points in
     * the fifth over of a spell, 5 in the sixth and 7 in the seventh, so keeping a quick on for long costs the
     * bowling side.
     */
    static final double RATING_PER_TIREDNESS = 4;

    /**
     * Everyone fresh, with no breaks: an innings outside a match.
     */
    public static final Workload NONE = new Workload(ImmutableMap.of(), 0, 0);

    /**
     * @param spell    how far into a spell the bowler is, in overs of effort less the rest since
     * @param workload the overs of effort bowled today, plus what's left of earlier days'
     */
    public record Tiredness(double spell, double workload) {
        static final Tiredness FRESH = new Tiredness(0, 0);

        /**
         * @return how tired the bowler is overall
         */
        public double total() {
            return spell + WORKLOAD_WEIGHT * workload;
        }

        private Tiredness bowled(double effort) {
            return new Tiredness(spell + effort, workload + effort);
        }

        private Tiredness rested(double overs) {
            return new Tiredness(Math.max(0, spell - overs * RECOVERY_PER_OVER), workload);
        }

        private Tiredness overnight() {
            return new Tiredness(0, workload * OVERNIGHT_CARRY);
        }
    }

    /**
     * Everyone fresh at the start of the first day of a match of this type, with its breaks. The batch simulator plays
     * its inningses like this.
     */
    public static Workload freshAtStartOf(MatchType type) {
        return new Workload(ImmutableMap.of(), 0, type.isMultiDay() ? type.getOversPerDay() / sessionsPerDay() : 0);
    }

    /**
     * The workload of the side fielding in the match's latest innings, from every over of the match before it.
     */
    public static Workload of(Match match) {
        Innings latest = match.getLatestInnings();
        if (latest == null) {
            return freshAtStartOf(match.type());
        }
        Team fielding = latest.getBowlingTeam();
        Map<Player, Tiredness> state = new HashMap<>();
        fielding.players().forEach(p -> state.put(p, Tiredness.FRESH));
        int oversPerSession = match.oversPerSession();
        int elapsed = 0;
        int last = match.inningses().size() - 1;
        for (int i = 0; i < last; i++) {
            elapsed = restUntil(state, elapsed, match.oversElapsedBefore(i), oversPerSession);
            Innings innings = match.inningses().get(i);
            boolean bowling = innings.getBowlingTeam().equals(fielding);
            for (Over over : innings.getOvers()) {
                int after = ++elapsed;
                Player bowler = bowling ? over.bowler() : null;
                state.replaceAll((p, t) -> after(t, p.equals(bowler) ? effort(p) : 0, after, oversPerSession));
            }
        }
        int start = match.oversElapsedBefore(last);
        restUntil(state, elapsed, start, oversPerSession);
        // Fresh bowlers are left out, so that a side that hasn't bowled carries nothing
        state.values().removeIf(Tiredness.FRESH::equals);
        return new Workload(ImmutableMap.copyOf(state), start, oversPerSession);
    }

    private static int restUntil(Map<Player, Tiredness> state, int from, int to, int oversPerSession) {
        for (int elapsed = from + 1; elapsed <= to; elapsed++) {
            int after = elapsed;
            state.replaceAll((_, t) -> after(t, 0, after, oversPerSession));
        }
        return Math.max(from, to);
    }

    /**
     * @param effort the effort the bowler put into this over, or 0 if they didn't bowl it
     * @param elapsed the overs of the match's time gone once this over is done, to tell whether a break follows
     */
    private static Tiredness after(Tiredness before, double effort, int elapsed, int oversPerSession) {
        Tiredness after = effort > 0 ? before.bowled(effort) : before.rested(1);
        if (oversPerSession == 0 || elapsed % oversPerSession != 0) {
            return after;
        }
        return elapsed % (oversPerSession * sessionsPerDay()) == 0 ? after.overnight()
                : after.rested(OVERS_RESTED_PER_BREAK);
    }

    private static int sessionsPerDay() {
        return Interval.Kind.values().length;
    }

    /**
     * How much an over takes out of a bowler of this style, relative to a fast bowler's.
     */
    static double effort(BowlingStyle style) {
        return switch (style) {
            case FAST -> 1;
            case FAST_MEDIUM -> 0.95;
            case MEDIUM_FAST -> 0.9;
            case MEDIUM -> 0.85;
            case FINGER_SPIN, WRIST_SPIN -> 0.7;
        };
    }

    private static double effort(Player bowler) {
        return effort(bowler.bowlingAttributes().style());
    }

    /**
     * @param overs the innings' overs so far
     * @return how tired the bowler is before the next over of the innings
     */
    public Tiredness tiredness(Player bowler, List<Over> overs) {
        Tiredness tiredness = carried.getOrDefault(bowler, Tiredness.FRESH);
        double effort = effort(bowler);
        for (int i = 0; i < overs.size(); i++) {
            tiredness = after(tiredness, overs.get(i).bowler().equals(bowler) ? effort : 0, startElapsed + i + 1,
                    oversPerSession);
        }
        return tiredness;
    }

    /**
     * Batters feel the breaks too: one unsettles a set batter (see {@code BallOdds}), so they need to know when the
     * latest fell.
     *
     * @param oversBowled the innings' overs so far
     * @return how many of the innings' overs had been bowled when the latest break in it fell, or 0 if none has
     */
    public int oversBeforeLatestBreak(int oversBowled) {
        if (oversPerSession == 0) {
            return 0;
        }
        int elapsed = startElapsed + oversBowled;
        return Math.max(0, elapsed / oversPerSession * oversPerSession - startElapsed);
    }

    /**
     * @return the bowling rating points the bowler would lose to tiredness in the next over of the innings
     */
    public double ratingCost(Player bowler, List<Over> overs) {
        return ratingCost(tiredness(bowler, overs).total());
    }

    static double ratingCost(double tiredness) {
        return Math.max(0, tiredness - FRESH) * RATING_PER_TIREDNESS;
    }
}
