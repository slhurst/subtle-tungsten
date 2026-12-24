package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableMap;
import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * How much bowling the fielding side's bowlers have done, and so how tired they are. Tiredness has two parts:
 * <ul>
 *     <li>the spell, which builds with each over a bowler bowls and wears off with each over they rest, including the
 *     over bowled from the other end in the middle of a spell, and faster still over lunch or tea. It's gone by the
 *     next morning</li>
 *     <li>the day's workload, which only builds, and which is halved overnight, so a bowler who bowled a lot
 *     yesterday starts today a little tired</li>
 * </ul>
 * Quicker bowlers put more effort into each over, so tire sooner, and a seamer running into the wind puts in more
 * than one with it behind them (see {@link Breeze#effort}). Breaks only fall in a match split into days, where
 * time lost to the weather rests everyone too.
 * <p>
 * This is what a captain sees of their bowlers, not anything hidden: everyone can count the overs. It holds what the
 * bowlers carry into the innings and when the breaks fall, and works out the rest from the innings' overs, so it
 * stays the same for the whole innings.
 *
 * @param carried         each bowler's tiredness at the start of the innings; those not listed start fresh
 * @param startElapsed    how many overs of the match's time had gone when the innings started
 * @param oversPerSession how many overs each session lasts, or 0 if there are no breaks
 * @param stoppages       when the weather stops a match split into days; empty otherwise
 * @param weather         the match's, for the wind on each day
 */
public record Workload(ImmutableMap<Player, Tiredness> carried, int startElapsed, int oversPerSession,
                       List<Stoppage> stoppages, MatchWeather weather) {

    /**
     * A workload in an innings played in a calm.
     */
    public Workload(ImmutableMap<Player, Tiredness> carried, int startElapsed, int oversPerSession,
                    List<Stoppage> stoppages) {
        this(carried, startElapsed, oversPerSession, stoppages, MatchWeather.NEUTRAL);
    }

    /**
     * A workload in an innings the weather never stops.
     */
    public Workload(ImmutableMap<Player, Tiredness> carried, int startElapsed, int oversPerSession) {
        this(carried, startElapsed, oversPerSession, List.of());
    }

    /**
     * The spell tiredness a bowler sheds for each over they don't bowl. A spell adds an over's effort, at most 1, for
     * each over bowled and takes this off for the over at the other end, so a fast bowler's spell tiredness builds
     * by a little over half an over each over, and a spinner's builds more slowly.
     */
    static final double RECOVERY_PER_OVER = 0.4;

    /**
     * Lunch or tea rests a bowler as much as this many overs of play do, which clears a normal spell.
     */
    static final int OVERS_RESTED_PER_BREAK = 10;

    /**
     * How much of a day's workload counts towards tiredness: a fast bowler who has bowled 25 overs today is as tired,
     * once rested, as one who has just come to the end of their first few.
     */
    static final double WORKLOAD_WEIGHT = 0.06;

    /**
     * The share of a day's workload still felt the next morning.
     */
    static final double OVERNIGHT_CARRY = 0.6;

    /**
     * Tiredness up to this costs a bowler nothing, so a fresh fast bowler only starts to feel a spell in its
     * fourth over.
     */
    static final double FRESH = 1.8;

    /**
     * Bowling rating points lost per unit of tiredness beyond {@link #FRESH}. A fresh fast bowler loses about a point in
     * the fourth over of a spell, 5 in the fifth and 9 in the sixth, so keeping a quick on for long costs the
     * bowling side dearly.
     */
    static final double RATING_PER_TIREDNESS = 6;

    /**
     * How far a bowler's stamina must be above their overall rating for them to tire half as fast, or below it to tire
     * half as fast again (see {@link #staminaFactor}).
     */
    static final double STAMINA_POINTS = 32;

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
     * The workload of the side fielding in the match's latest innings, from every over of the match before it and the
     * tiredness its players brought into the match ({@link Match#fitness()}).
     */
    public static Workload of(Match match) {
        Map<String, Double> carried = match.fitness().carried();
        if (carried.isEmpty()) {
            return of(match, Map.of());
        }
        Map<Player, Tiredness> atStart = new HashMap<>();
        Stream.concat(match.playerTeam().players().stream(), match.opposingTeam().players().stream())
                .filter(p -> carried.getOrDefault(p.name(), 0.0) > 0)
                .forEach(p -> atStart.put(p, new Tiredness(0, carried.get(p.name()))));
        return of(match, atStart);
    }

    /**
     * As {@link #of(Match)}, for a match whose bowlers didn't all start it fresh, as in a league, where tiredness
     * carries from one match to the next.
     *
     * @param atStart the tiredness each bowler brought to the match; those not listed started fresh
     */
    public static Workload of(Match match, Map<Player, Tiredness> atStart) {
        Innings latest = match.getLatestInnings();
        if (latest == null) {
            Workload fresh = freshAtStartOf(match.type());
            return new Workload(ImmutableMap.copyOf(atStart), 0, fresh.oversPerSession(), List.of(), match.weather());
        }
        Team fielding = latest.getBowlingTeam();
        Map<Player, Tiredness> state = new HashMap<>();
        fielding.players().forEach(p -> state.put(p, atStart.getOrDefault(p, Tiredness.FRESH)));
        int oversPerSession = match.oversPerSession();
        // A limited-overs match's stoppage comes before it starts, so rests nobody
        List<Stoppage> stoppages = match.type().isMultiDay() ? match.weather().stoppages() : List.of();
        int elapsed = 0;
        int last = match.inningses().size() - 1;
        for (int i = 0; i < last; i++) {
            elapsed = restUntil(state, elapsed, match.oversElapsedBefore(i), oversPerSession);
            Innings innings = match.inningses().get(i);
            boolean bowling = innings.getBowlingTeam().equals(fielding);
            int bowled = 0;
            for (Over over : innings.getOvers()) {
                Breeze breeze = breeze(match.weather(), oversPerSession, elapsed, bowled++);
                int after = ++elapsed;
                Player bowler = bowling ? over.bowler() : null;
                state.replaceAll((p, t) -> after(t, p.equals(bowler) ? inTheBreeze(p, effort(p), breeze) : 0, after,
                        oversPerSession));
                elapsed = restUntil(state, elapsed, Stoppage.playResumes(stoppages, elapsed), oversPerSession);
            }
        }
        int start = match.oversElapsedBefore(last);
        restUntil(state, elapsed, start, oversPerSession);
        // Fresh bowlers are left out, so that a side that hasn't bowled carries nothing
        state.values().removeIf(Tiredness.FRESH::equals);
        return new Workload(ImmutableMap.copyOf(state), start, oversPerSession, stoppages, match.weather());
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
     * How much an over takes out of a bowler of this style, relative to a fast bowler's. The league's carried
     * tiredness (in {@code league.squad}) counts overs by it too.
     */
    public static double effort(BowlingStyle style) {
        return switch (style) {
            case FAST -> 1;
            case FAST_MEDIUM -> 0.95;
            case MEDIUM_FAST -> 0.9;
            case MEDIUM -> 0.85;
            case FINGER_SPIN, WRIST_SPIN -> 0.6;
        };
    }

    /**
     * @return how much an over takes out of this bowler: their style's effort (see {@link #effort(BowlingStyle)}),
     * times their {@link #staminaFactor}
     */
    private static double effort(Player bowler) {
        BowlingAttributes bowling = bowler.bowlingAttributes();
        return effort(bowling.style()) * staminaFactor(bowling);
    }

    /**
     * @param effort what an over takes out of the bowler in a calm
     */
    private static double inTheBreeze(Player bowler, double effort, Breeze breeze) {
        return breeze.none() ? effort : effort * breeze.effort(bowler.bowlingAttributes().style());
    }

    /**
     * @param elapsed how much of the match's time had gone when the over began, in overs, which says the day
     * @param over    the over's place in its innings, counting from 0, which says the end
     * @return the wind as its bowler felt it
     */
    private static Breeze breeze(MatchWeather weather, int oversPerSession, int elapsed, int over) {
        return Breeze.of(weather.windAfter(elapsed, oversPerSession * sessionsPerDay()), End.of(over).opposite());
    }

    /**
     * @return how much faster than usual the bowler tires: 1 when their stamina equals their overall rating, which
     * multiplies exactly and so leaves their tiredness as it was, down to a half {@link #STAMINA_POINTS} above it and
     * up to one and a half as far below
     */
    static double staminaFactor(BowlingAttributes bowling) {
        return Math.clamp(1 - (bowling.stamina() - bowling.overallRating()) / STAMINA_POINTS, 0.5, 1.5);
    }

    /**
     * @param overs the innings' overs so far, all of them from its first, as an over's place says which end it was from
     * @return how tired the bowler is before the next over of the innings
     */
    public Tiredness tiredness(Player bowler, List<Over> overs) {
        Tiredness tiredness = carried.getOrDefault(bowler, Tiredness.FRESH);
        double effort = effort(bowler);
        int elapsed = startElapsed;
        int bowled = 0;
        for (Over over : overs) {
            Breeze breeze = breeze(weather, oversPerSession, elapsed, bowled++);
            tiredness = after(tiredness, over.bowler().equals(bowler) ? inTheBreeze(bowler, effort, breeze) : 0, ++elapsed,
                    oversPerSession);
            int resumes = Stoppage.playResumes(stoppages, elapsed);
            while (elapsed < resumes) {
                tiredness = after(tiredness, 0, ++elapsed, oversPerSession);
            }
        }
        return tiredness;
    }

    /**
     * As {@link #tiredness(Player, List)} for several bowlers at once, reading the innings' overs once rather than
     * once a bowler: a captain asks this of the whole side before every over.
     *
     * @return how tired each of the bowlers is before the next over of the innings
     */
    public Map<Player, Tiredness> tiredness(Collection<Player> bowlers, List<Over> overs) {
        return tiredness(bowlers, overs, new Following());
    }

    /**
     * As {@link #tiredness(Collection, List)}, for a caller playing a whole innings, which has followed its overs so
     * far, so that only the ones bowled since are read.
     *
     * @param following what has followed this innings' overs for these bowlers, kept by the caller from one over to
     *                  the next
     */
    public Map<Player, Tiredness> tiredness(Collection<Player> bowlers, List<Over> overs, Following following) {
        following.catchUp(this, bowlers, overs);
        Map<Player, Tiredness> byBowler = new HashMap<>();
        for (int i = 0; i < following.players.length; i++) {
            byBowler.put(following.players[i], following.tiredness[i]);
        }
        return byBowler;
    }

    /**
     * How tired a side's bowlers were after the overs of an innings bowled so far, which more overs can be added to.
     * It isn't safe to share between threads. If it's shown another workload or side, or overs that don't carry on
     * from the ones it has counted, it starts again from the first over.
     */
    public static final class Following {
        private Workload workload;
        private Collection<Player> bowlers;
        private Player[] players = new Player[0];
        private Tiredness[] tiredness = new Tiredness[0];
        private double[] effort = new double[0];
        /** Each player's place in the arrays, or {@code null} if two share a name, when each is asked in turn. */
        private Map<Player, Integer> places;
        private int counted;
        private Over lastCounted;
        private int elapsed;

        private void catchUp(Workload workload, Collection<Player> bowlers, List<Over> overs) {
            // The very workload and side, and the same overs with more added: the last one counted is still in place.
            // A caller that makes its workload or its list of players afresh each time is still answered rightly, but
            // from the first over every time, so a simulator keeps one workload an innings and a Team its one list
            boolean carriesOn = workload == this.workload && bowlers == this.bowlers && overs.size() >= counted
                    && (counted == 0 || overs.get(counted - 1) == lastCounted);
            if (!carriesOn) {
                start(workload, bowlers);
            }
            for (int n = counted; n < overs.size(); n++) {
                Over over = overs.get(n);
                Breeze breeze = breeze(workload.weather, workload.oversPerSession, elapsed, n);
                int after = ++elapsed;
                int resumes = Stoppage.playResumes(workload.stoppages, after);
                Integer bowling = places == null ? null : places.get(over.bowler());
                for (int i = 0; i < players.length; i++) {
                    boolean bowled = places == null ? over.bowler().equals(players[i])
                            : bowling != null && bowling == i;
                    Tiredness now = after(tiredness[i], bowled ? inTheBreeze(players[i], effort[i], breeze) : 0, after,
                            workload.oversPerSession);
                    for (int rested = after; rested < resumes; ) {
                        now = after(now, 0, ++rested, workload.oversPerSession);
                    }
                    tiredness[i] = now;
                }
                elapsed = Math.max(after, resumes);
                lastCounted = over;
            }
            counted = overs.size();
        }

        private void start(Workload workload, Collection<Player> bowlers) {
            this.workload = workload;
            this.bowlers = bowlers;
            players = bowlers.toArray(Player[]::new);
            tiredness = new Tiredness[players.length];
            effort = new double[players.length];
            Map<Player, Integer> places = new HashMap<>();
            for (int i = 0; i < players.length; i++) {
                tiredness[i] = workload.carried.getOrDefault(players[i], Tiredness.FRESH);
                effort[i] = effort(players[i]);
                places.put(players[i], i);
            }
            this.places = places.size() == players.length ? places : null;
            counted = 0;
            lastCounted = null;
            elapsed = workload.startElapsed;
        }
    }

    /**
     * @param oversBowled the innings' overs so far
     * @return how much of the match's time has gone, in overs, counting any the weather has cost during the innings
     */
    int elapsedAfter(int oversBowled) {
        return Stoppage.elapsedAfter(stoppages, startElapsed, oversBowled);
    }

    /**
     * Batters feel the breaks too: one unsettles a set batter (see {@code BallOdds}), so they need to know when the
     * latest fell. A stoppage for the weather in a multi-day match is a break as much as lunch is.
     *
     * @param oversBowled the innings' overs so far
     * @return how many of the innings' overs had been bowled when the latest break in it fell, or 0 if none has
     */
    public int oversBeforeLatestBreak(int oversBowled) {
        if (oversPerSession == 0) {
            return 0;
        }
        int elapsed = startElapsed;
        int latest = 0;
        int over = 0;
        while (over < oversBowled) {
            // Overs no stoppage could touch are taken together, as this is asked before every over of an innings: the
            // only breaks among them are the ends of sessions, of which the last is the one that counts
            int quiet = Math.min(oversBowled - over, Stoppage.quietOvers(stoppages, elapsed));
            if (quiet > 0) {
                int lastSessionEnd = (elapsed + quiet) / oversPerSession * oversPerSession;
                if (lastSessionEnd > elapsed) {
                    latest = over + lastSessionEnd - elapsed;
                }
                elapsed += quiet;
                over += quiet;
            } else {
                int resumes = Stoppage.playResumes(stoppages, elapsed + 1);
                over++;
                if (resumes > elapsed + 1 || resumes / oversPerSession > elapsed / oversPerSession) {
                    latest = over;
                }
                elapsed = resumes;
            }
        }
        return latest;
    }

    /**
     * @return the bowling rating points the bowler would lose to tiredness in the next over of the innings
     */
    public double ratingCost(Player bowler, List<Over> overs) {
        return ratingCost(tiredness(bowler, overs).total());
    }

    /**
     * Public for whoever has a whole side's tiredness already (see {@link #tiredness(Collection, List)}), so that the
     * overs needn't be read again for each bowler.
     *
     * @param tiredness a bowler's {@linkplain Tiredness#total() total} tiredness
     * @return the bowling rating points it costs them
     */
    public static double ratingCost(double tiredness) {
        return Math.max(0, tiredness - FRESH) * RATING_PER_TIREDNESS;
    }
}
