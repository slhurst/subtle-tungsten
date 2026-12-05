package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Figures from many simulated innings, set against what real cricket looks like, so that tuning the odds can be measured
 * rather than guessed.
 *
 * @param runs         every run, extras included
 * @param balls        legal balls, so not counting wides and no-balls
 * @param boundaryRuns runs off the bat in 4s and 6s
 * @param extras       runs that weren't off the bat
 */
public record CalibrationReport(MatchType matchType, int innings, List<Batting> batting, List<Bowling> bowling,
                                Map<WicketType, Integer> dismissals, int runs, int balls, int boundaryRuns,
                                int extras) {

    public record Batting(String name, int innings, int runs, int balls, int outs) {
        /**
         * @return runs per dismissal, or {@code NaN} if never out
         */
        public double average() {
            return ratio(runs, outs);
        }

        public double strikeRate() {
            return ratio(100.0 * runs, balls);
        }
    }

    public record Bowling(String name, int balls, int runs, int wickets) {
        /**
         * @return runs conceded per wicket, or {@code NaN} without a wicket
         */
        public double average() {
            return ratio(runs, wickets);
        }

        public double economy() {
            return ratio(6.0 * runs, balls);
        }
    }

    /**
     * A figure and the range it should fall in.
     */
    public record Measure(String name, double value, double low, double high) {
        public boolean onTarget() {
            return value >= low && value <= high;
        }
    }

    private record Range(double low, double high) {
    }

    /**
     * Rough ranges from international men's cricket. They're a guide for tuning, not exact statistics. The limited-overs
     * run ranges and the Test run range come from the tuning backlog; the rest are estimates. Extras are about one run
     * in twenty in every format: limited-overs cricket has more wides, but Tests have more byes and leg-byes.
     */
    private record Targets(Range inningsRuns, Range ballsPerWicket, Range boundaryShare, Range extrasShare,
                           Range caught, Range bowled, Range lbw) {
        static Targets of(MatchType matchType) {
            return switch (matchType) {
                case TEST -> new Targets(new Range(280, 380), new Range(55, 70), new Range(45, 60), new Range(4, 7),
                        new Range(55, 65), new Range(15, 22), new Range(12, 20));
                case FIFTY_OVER -> new Targets(new Range(270, 300), new Range(33, 45), new Range(42, 55),
                        new Range(4, 7), new Range(55, 68), new Range(15, 22), new Range(7, 14));
                case TWENTY_OVER -> new Targets(new Range(140, 165), new Range(17, 24), new Range(50, 65),
                        new Range(4, 8), new Range(60, 72), new Range(15, 23), new Range(4, 10));
            };
        }
    }

    private static final class Tally {
        private int innings;
        private int runs;
        private int balls;
        /** Times out for a batter, or wickets taken for a bowler. */
        private int wickets;
    }

    /**
     * @param completed finished innings, all of the same match type
     */
    public static CalibrationReport of(List<Innings> completed) {
        if (completed.isEmpty()) {
            throw new IllegalArgumentException("There are no innings to report on");
        }
        Map<String, Tally> batting = new LinkedHashMap<>();
        Map<String, Tally> bowling = new LinkedHashMap<>();
        Map<WicketType, Integer> dismissals = new EnumMap<>(WicketType.class);
        int runs = 0;
        int balls = 0;
        int boundaryRuns = 0;
        int extras = 0;
        for (Innings innings : completed) {
            Map<String, Tally> thisInnings = new LinkedHashMap<>();
            // Listed in batting order, whoever happens to face the first ball
            for (Player player : innings.getBattingTeam().players()) {
                batting.computeIfAbsent(player.name(), _ -> new Tally());
            }
            for (Over over : innings.getOvers()) {
                Tally bowler = bowling.computeIfAbsent(over.bowler().name(), _ -> new Tally());
                for (BallResult ball : over.ballResults()) {
                    Tally batter = thisInnings.computeIfAbsent(ball.batter().name(), _ -> new Tally());
                    if (ball.faced()) {
                        batter.balls++;
                    }
                    batter.runs += ball.batterRuns();
                    if (ball.isLegal()) {
                        bowler.balls++;
                        balls++;
                    }
                    bowler.runs += ball.bowlerRuns();
                    runs += ball.runs();
                    extras += ball.extraRuns();
                    // Every 4 and 6 off the bat is a boundary, as the simulator has no all-run fours or overthrows
                    if (ball.batterRuns() == 4 || ball.batterRuns() == 6) {
                        boundaryRuns += ball.batterRuns();
                    }
                    if (ball.wicket()) {
                        // A run out can be the non-striker's, who may not have faced a ball but has still batted
                        thisInnings.computeIfAbsent(ball.dismissed().name(), _ -> new Tally()).wickets++;
                        // The mix would be wrong if any wicket were left out of it, so every one needs a type
                        Objects.requireNonNull(ball.wicketType(), "wicketType");
                        dismissals.merge(ball.wicketType(), 1, Integer::sum);
                        if (ball.wicketType().bowlerCredit) {
                            bowler.wickets++;
                        }
                    }
                }
            }
            // A batter who is left not out without facing a ball has still had an innings
            // An innings declared before a ball is bowled has no overs, and nobody has batted in it
            if (!innings.getOvers().isEmpty()) {
                Over last = innings.getOvers().getLast();
                for (Player player : new Player[]{last.nextOverStriker(), last.nextOverNonStriker()}) {
                    if (player != null) {
                        thisInnings.computeIfAbsent(player.name(), _ -> new Tally());
                    }
                }
            }
            thisInnings.forEach((name, tally) -> {
                Tally total = batting.get(name);
                total.innings++;
                total.runs += tally.runs;
                total.balls += tally.balls;
                total.wickets += tally.wickets;
            });
        }
        List<Batting> batters = new ArrayList<>();
        batting.forEach((name, t) -> batters.add(new Batting(name, t.innings, t.runs, t.balls, t.wickets)));
        List<Bowling> bowlers = new ArrayList<>();
        bowling.forEach((name, t) -> bowlers.add(new Bowling(name, t.balls, t.runs, t.wickets)));
        return new CalibrationReport(completed.getFirst().getMatchType(), completed.size(), List.copyOf(batters),
                List.copyOf(bowlers), dismissals, runs, balls, boundaryRuns, extras);
    }

    public int wickets() {
        return dismissals.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * @return the percentage of all dismissals that were of this type
     */
    public double dismissalShare(WicketType type) {
        return ratio(100.0 * dismissals.getOrDefault(type, 0), wickets());
    }

    /**
     * @return the figures that have a target range
     */
    public List<Measure> measures() {
        Targets targets = Targets.of(matchType);
        return List.of(
                measure("Runs per innings", ratio(runs, innings), targets.inningsRuns()),
                measure("Balls per wicket", ratio(balls, wickets()), targets.ballsPerWicket()),
                measure("Runs in boundaries %", ratio(100.0 * boundaryRuns, runs), targets.boundaryShare()),
                measure("Extras %", ratio(100.0 * extras, runs), targets.extrasShare()),
                measure("Caught %", dismissalShare(WicketType.CAUGHT), targets.caught()),
                measure("Bowled %", dismissalShare(WicketType.BOWLED), targets.bowled()),
                measure("LBW %", dismissalShare(WicketType.LBW), targets.lbw()));
    }

    public String format() {
        StringBuilder out = new StringBuilder();
        line(out, "=== %s: %d innings ===", matchType.getLabel(), innings);
        line(out, "%-24s%9s  %-12s", "Measure", "Value", "Target");
        for (Measure m : measures()) {
            line(out, "%-24s%9.1f  %-12s%s", m.name(), m.value(),
                    String.format(Locale.ROOT, "%.0f-%.0f", m.low(), m.high()), m.onTarget() ? "ok" : "OFF");
        }
        line(out, "%nDismissals");
        dismissals.keySet().forEach(type -> line(out, "%-24s%8.1f%%", type, dismissalShare(type)));
        line(out, "%n%-20s%8s%8s%8s", "Batter", "Innings", "Average", "SR");
        batting.forEach(b -> line(out, "%-20s%8d%8s%8s", b.name(), b.innings(), figure(b.average()),
                figure(b.strikeRate())));
        line(out, "%n%-20s%8s%8s%8s%8s", "Bowler", "Overs", "Wickets", "Average", "Econ");
        bowling.forEach(b -> line(out, "%-20s%8s%8d%8s%8s", b.name(), Scorecard.formatOvers(b.balls()), b.wickets(),
                figure(b.average()), figure(b.economy())));
        return out.toString();
    }

    private static Measure measure(String name, double value, Range range) {
        return new Measure(name, value, range.low(), range.high());
    }

    private static double ratio(double numerator, int denominator) {
        return denominator == 0 ? Double.NaN : numerator / denominator;
    }

    private static String figure(double value) {
        return Double.isNaN(value) ? "-" : String.format(Locale.ROOT, "%.2f", value);
    }

    private static void line(StringBuilder out, String format, Object... args) {
        out.append(String.format(Locale.ROOT, format, args)).append('\n');
    }
}
