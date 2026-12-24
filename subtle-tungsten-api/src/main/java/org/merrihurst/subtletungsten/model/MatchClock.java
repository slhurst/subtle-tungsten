package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A {@link Match}'s time, measured in overs: how much has gone, the days and sessions it's split into, and the breaks
 * in play. {@link Match}'s own methods say what each of these means.
 */
final class MatchClock {

    private MatchClock() {
    }

    static int oversElapsedBefore(Match match, int inningsIndex) {
        if (!match.type().isMultiDay()) {
            int overs = 0;
            for (int i = 0; i < inningsIndex; i++) {
                overs += match.inningses().get(i).getOvers().size();
            }
            return overs;
        }
        return clockBefore(match, inningsIndex).elapsed();
    }

    static int oversElapsed(Match match) {
        return oversElapsedBefore(match, match.inningses().size());
    }

    /**
     * @return all the overs the weather has cost a multi-day match so far
     */
    static int oversLost(Match match) {
        return clockBefore(match, match.inningses().size()).lost();
    }

    static int scheduledOvers(Match match) {
        MatchType type = match.type();
        return type.isMultiDay() ? type.getDays() * type.getOversPerDay() : match.totalInningses() * type.getMaxOvers();
    }

    static int oversLeft(Match match) {
        return Math.max(0, scheduledOvers(match) - oversElapsed(match));
    }

    static int day(Match match) {
        MatchType type = match.type();
        if (!type.isMultiDay()) {
            return 0;
        }
        return Math.min(oversElapsed(match) / type.getOversPerDay() + 1, type.getDays());
    }

    static Interval currentInterval(Match match) {
        if (!match.type().isMultiDay() || match.isComplete()) {
            return null;
        }
        return intervalAt(match, clockBefore(match, match.inningses().size()));
    }

    static boolean isFirstSessionOfDay(Match match) {
        MatchType type = match.type();
        return type.isMultiDay() && oversElapsed(match) % type.getOversPerDay() < oversPerSession(type);
    }

    /**
     * @return whether the next over is the first of a day but the match's first, once some of the latest innings has
     * been bowled
     */
    static boolean isDayStarting(Match match) {
        if (!match.type().isMultiDay() || match.getLatestInnings().getOvers().isEmpty()) {
            return false;
        }
        Clock clock = clockBefore(match, match.inningses().size());
        int perDay = match.type().getOversPerDay();
        // The last over bowled ran up to the time due, and the weather may have taken play into a later day since
        return clock.elapsed() < scheduledOvers(match) && clock.elapsed() / perDay > (clock.due() - 1) / perDay;
    }

    static int oversUntilBreak(Match match) {
        if (!match.type().isMultiDay() || match.isComplete()) {
            return 0;
        }
        int oversPerSession = oversPerSession(match.type());
        int overs = oversElapsed(match);
        return (overs / oversPerSession + 1) * oversPerSession - overs;
    }

    static String nextBreakSummary(Match match) {
        if (!match.type().isMultiDay() || match.isComplete()) {
            return "";
        }
        Interval.Kind[] kinds = Interval.Kind.values();
        // The next break ends the session after the one now being played, so its index is the overs elapsed per session
        Interval.Kind kind = kinds[(oversElapsed(match) / oversPerSession(match.type())) % kinds.length];
        return kind.label(match.dayNight()) + " in " + Match.plural(oversUntilBreak(match), "over");
    }

    static int oversPerSession(MatchType type) {
        if (!type.isMultiDay()) {
            return 0;
        }
        return type.getOversPerDay() / Interval.Kind.values().length;
    }

    /**
     * Where a multi-day match's clock stands.
     *
     * @param due     the time the latest over, or change of innings, took the match to
     * @param elapsed the time once any stoppage then has passed, so the same as {@code due} unless the weather struck
     * @param lost    all the overs the weather has cost so far
     */
    private record Clock(int due, int elapsed, int lost) {
        /**
         * @return the clock after play, or a change of innings, has taken it to {@code time}
         */
        Clock to(int time, List<Stoppage> stoppages) {
            // A stoppage already under way carries on past anything that happens during it
            int resumes = Math.max(elapsed, Stoppage.playResumes(stoppages, time));
            return new Clock(time, resumes, lost + resumes - Math.max(elapsed, time));
        }
    }

    private static Clock clockBefore(Match match, int inningsIndex) {
        ImmutableList<Innings> inningses = match.inningses();
        MatchWeather weather = match.weather();
        int oversPerSession = oversPerSession(match.type());
        // The weather can delay the start
        Clock clock = new Clock(0, 0, 0).to(0, weather.stoppages());
        for (int i = 0; i < inningsIndex; i++) {
            Innings innings = inningses.get(i);
            if (innings.isForfeited()) {
                // Given up in the interval before it, which the next innings then follows
                continue;
            }
            int overs = innings.getOvers().size();
            // Only a stoppage that hasn't ended can hold the clock up, and the clock only goes forward, so a
            // match with none left can be moved on over by over without asking each time
            List<Stoppage> ahead = stoppagesAhead(weather, clock.elapsed());
            if (overs == 0) {
                // Nothing bowled, so the clock stays as it was
            } else if (ahead.isEmpty()) {
                clock = new Clock(clock.elapsed() + overs, clock.elapsed() + overs, clock.lost());
            } else {
                int over = 0;
                while (over < overs) {
                    // Until the next stoppage starts, each over only moves the clock on by one, so they're taken in
                    // one step: this is asked several times before every over of a simulated match
                    int quiet = Math.min(overs - over, Stoppage.quietOvers(ahead, clock.elapsed()));
                    if (quiet > 0) {
                        clock = new Clock(clock.elapsed() + quiet, clock.elapsed() + quiet, clock.lost());
                        over += quiet;
                    } else {
                        clock = clock.to(clock.elapsed() + 1, ahead);
                        over++;
                    }
                }
            }
            // When the last ball was bowled, which is before any stoppage that followed it
            int played = overs == 0 ? clock.elapsed() : clock.due();
            boolean anotherInningsFollows = innings.getStatus() == InningsStatus.COMPLETE
                    && (i < inningses.size() - 1 || !MatchOutcome.isDecided(match));
            if (anotherInningsFollows && played % oversPerSession != 0) {
                int nextBreak = (played / oversPerSession + 1) * oversPerSession;
                clock = clock.to(Math.min(played + Match.CHANGEOVER_OVERS, nextBreak), weather.stoppages());
            }
        }
        return clock;
    }

    /**
     * @return the stoppages that haven't ended once {@code elapsed} overs have gone, in their order
     */
    private static List<Stoppage> stoppagesAhead(MatchWeather weather, int elapsed) {
        List<Stoppage> all = weather.stoppages();
        List<Stoppage> ahead = null;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).end() > elapsed) {
                if (ahead == null) {
                    ahead = new ArrayList<>(all.size() - i);
                }
                ahead.add(all.get(i));
            }
        }
        // Most matches see no weather, and most of a match that does is played after it has cleared
        return ahead == null ? List.of() : ahead;
    }

    private static Interval intervalAt(Match match, Clock clock) {
        Interval reached = intervalAt(match, clock.due());
        return reached != null ? reached : intervalAt(match, clock.elapsed());
    }

    private static Interval intervalAt(Match match, int overs) {
        int oversPerSession = oversPerSession(match.type());
        if (overs == 0 || overs % oversPerSession != 0) {
            return null;
        }
        Interval.Kind[] kinds = Interval.Kind.values();
        int session = overs / oversPerSession - 1;
        return new Interval(kinds[session % kinds.length], session / kinds.length + 1, match.dayNight());
    }

    static BreakInPlay currentBreak(Match match) {
        MatchType type = match.type();
        if (match.isComplete()) {
            return null;
        }
        if (!type.isMultiDay()) {
            return rainBreak(match);
        }
        Clock clock = clockBefore(match, match.inningses().size());
        Interval interval = intervalAt(match, clock);
        int lost = clock.elapsed() - clock.due();
        if (interval == null && lost == 0) {
            return null;
        }
        // Time is only lost to a stoppage overlapping it, so whenever any was there's a cause to name
        String causes = match.weather().stoppages().stream()
                .filter(s -> s.from() < clock.elapsed() && s.end() > clock.due())
                .map(s -> s.cause().label())
                .distinct()
                .collect(Collectors.joining(" and "));
        String detail = lost == 0 ? null : Match.plural(lost, "over") + " lost to " + causes + ".";
        String title = interval != null ? interval.title() : capitalised(causes) + " stopped play";
        String resume = interval == null ? "Resume play"
                // The weather may have washed out the rest of the day, or more
                : day(match) > interval.day() ? "Start day " + day(match) : interval.resumeLabel();
        return new BreakInPlay(title, detail, resume);
    }

    /**
     * The rain that stopped a limited-overs match after its latest over, if any did. A delayed start isn't a break.
     */
    private static BreakInPlay rainBreak(Match match) {
        int bowled = match.oversBowled();
        Innings latest = match.getLatestInnings();
        boolean stopped = bowled > 0
                && match.weather().stoppages().stream().anyMatch(s -> s.from() == bowled);
        if (!stopped || latest.getStatus() == InningsStatus.COMPLETE) {
            return null;
        }
        String detail = "This innings is now " + Match.plural(latest.getMaxOvers(), "over") + " long.";
        if (match.inningses().size() == match.totalInningses() && latest.getRunsToWin() != null) {
            detail += " The target is " + latest.getRunsToWin() + ".";
        }
        return new BreakInPlay("Rain stopped play", detail, "Resume play");
    }

    private static String capitalised(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
