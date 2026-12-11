package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Figures from many simulated matches, by each innings' place in its match, set against how real matches change as they
 * go on. {@link CalibrationReport} plays every innings halfway through a match, so this is what checks the pitch's
 * wear and the rough late in one.
 * <p>
 * Later places only have the matches that reached them, so they leave out innings wins and lean towards closer
 * matches, and a fourth innings that wins stops at the target with wickets in hand, which lifts its runs per wicket.
 * Real figures by innings are skewed in the same ways, so they're still fair to compare.
 * <p>
 * Runs per wicket are compared with the first innings', not with fixed ranges, so that they check how a match changes
 * rather than the level it starts at, which {@link CalibrationReport} already checks.
 *
 * @param matches how many matches were played
 * @param byPlace the innings at each place in a match, first innings first. A match that ends early has none at the
 *                later places
 */
public record MatchCalibration(MatchType matchType, int matches, List<Place> byPlace) {

    /**
     * What came of the innings played at one place in their matches. Runs per wicket count every wicket, run-outs
     * included, as a batting average does, while the spinners' share is of the wickets the bowlers were credited with.
     *
     * @param number      the place, counting from 1
     * @param innings     how many there were
     * @param runs        every run, extras included
     * @param balls       legal balls
     * @param dismissals  every wicket, by type
     * @param spinWickets wickets credited to spinners
     * @param wickets     wickets credited to any bowler
     */
    public record Place(int number, int innings, int runs, int balls, Map<WicketType, Integer> dismissals,
                        int spinWickets, int wickets) {

        public Place {
            dismissals = Map.copyOf(dismissals);
        }

        public int allWickets() {
            return dismissals.values().stream().mapToInt(Integer::intValue).sum();
        }

        public double runsPerWicket() {
            return ratio(runs, allWickets());
        }

        public double ballsPerWicket() {
            return ratio(balls, allWickets());
        }

        /**
         * @return the percentage of the bowlers' wickets that spinners took
         */
        public double spinShare() {
            return ratio(100.0 * spinWickets, wickets);
        }

        public double dismissalShare(WicketType type) {
            return ratio(100.0 * dismissals.getOrDefault(type, 0), allWickets());
        }
    }

    private record Range(double low, double high) {
    }

    /**
     * Rough guides from men's Tests, for tuning rather than exact statistics. Batting gets harder as a Test goes on:
     * runs per wicket fall to about three quarters of the first innings' by the fourth. In a one-day match the pitch
     * barely wears and the rough hardly forms, so the second innings should be much like the first.
     *
     * @return the range for runs per wicket as a share of the first innings', for each place in a match after the
     * first
     */
    private static List<Range> runsPerWicketTargets(MatchType matchType) {
        if (matchType.getMaxInningsesPerTeam() > 1) {
            return List.of(new Range(0.88, 1.03), new Range(0.76, 0.93), new Range(0.65, 0.85));
        }
        return List.of(new Range(0.88, 1.08));
    }

    /**
     * Spinners take a little under a third of the bowlers' wickets in Tests these days, and around a quarter in
     * England and South Africa, where the default sides play. They bowl less in limited-overs matches, but take their
     * wickets at much the same rate.
     */
    private static final Range SPIN_SHARE = new Range(20, 35);

    /**
     * @param matches each match's innings, in the order they were played
     */
    public static MatchCalibration of(MatchType matchType, List<List<Innings>> matches) {
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("There are no matches to report on");
        }
        int places = matches.stream().mapToInt(List::size).max().orElseThrow();
        List<Place> byPlace = new ArrayList<>(places);
        for (int n = 0; n < places; n++) {
            int innings = 0;
            int runs = 0;
            int balls = 0;
            int spinWickets = 0;
            int wickets = 0;
            Map<WicketType, Integer> dismissals = new EnumMap<>(WicketType.class);
            for (List<Innings> match : matches) {
                if (match.size() <= n) {
                    continue;
                }
                innings++;
                for (Over over : match.get(n).getOvers()) {
                    boolean spin = over.bowler().bowlingAttributes().style().isSpin();
                    for (BallResult ball : over.ballResults()) {
                        runs += ball.runs();
                        if (ball.isLegal()) {
                            balls++;
                        }
                        if (ball.wicket()) {
                            dismissals.merge(ball.wicketType(), 1, Integer::sum);
                            if (ball.wicketType().bowlerCredit) {
                                wickets++;
                                if (spin) {
                                    spinWickets++;
                                }
                            }
                        }
                    }
                }
            }
            byPlace.add(new Place(n + 1, innings, runs, balls, dismissals, spinWickets, wickets));
        }
        return new MatchCalibration(matchType, matches.size(), List.copyOf(byPlace));
    }

    /**
     * @return runs per wicket at each later place in a match, against the first innings', then the spinners' share of
     * the wickets over whole matches. A figure that can't be worked out, for want of wickets, is off target
     */
    public List<CalibrationReport.Measure> measures() {
        List<Range> targets = runsPerWicketTargets(matchType);
        double firstRunsPerWicket = byPlace.getFirst().runsPerWicket();
        List<CalibrationReport.Measure> measures = new ArrayList<>();
        // A place is only there if some match reached it, so each has innings to compare
        for (Place place : byPlace.subList(1, Math.min(byPlace.size(), targets.size() + 1))) {
            measures.add(measure("Innings " + place.number() + " runs/wkt vs 1st",
                    place.runsPerWicket() / firstRunsPerWicket, targets.get(place.number() - 2)));
        }
        int spinWickets = byPlace.stream().mapToInt(Place::spinWickets).sum();
        int wickets = byPlace.stream().mapToInt(Place::wickets).sum();
        measures.add(measure("Spin wkts %", ratio(100.0 * spinWickets, wickets), SPIN_SHARE));
        return measures;
    }

    public String format() {
        StringBuilder out = new StringBuilder();
        line(out, "=== %s: %d matches, by innings ===", matchType.getLabel(), matches);
        line(out, "%-8s%8s%9s%9s%10s%8s%8s%8s%8s", "Innings", "Played", "Runs/wkt", "Balls/wkt", "Spin wkt%",
                "Caught%", "Bowled%", "LBW%", "St%");
        for (Place place : byPlace) {
            line(out, "%-8d%8d%9s%9s%10s%8s%8s%8s%8s", place.number(), place.innings(),
                    figure(place.runsPerWicket()), figure(place.ballsPerWicket()), figure(place.spinShare()),
                    figure(place.dismissalShare(WicketType.CAUGHT)), figure(place.dismissalShare(WicketType.BOWLED)),
                    figure(place.dismissalShare(WicketType.LBW)), figure(place.dismissalShare(WicketType.STUMPED)));
        }
        line(out, "%n%-30s%9s  %-12s", "Measure", "Value", "Target");
        for (CalibrationReport.Measure m : measures()) {
            line(out, "%-30s%9.2f  %-12s%s", m.name(), m.value(),
                    String.format(Locale.ROOT, "%.2f-%.2f", m.low(), m.high()), m.onTarget() ? "ok" : "OFF");
        }
        return out.toString();
    }

    private static CalibrationReport.Measure measure(String name, double value, Range range) {
        return new CalibrationReport.Measure(name, value, range.low(), range.high());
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
