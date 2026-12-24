package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Figures from many simulated innings, set against what real cricket looks like, so that tuning the odds can be measured
 * rather than guessed.
 *
 * @param runs         every run, extras included
 * @param balls        legal balls, so not counting wides and no-balls
 * @param boundaryRuns runs off the bat in 4s and 6s
 * @param extras       runs that weren't off the bat
 * @param wides        deliveries called wide
 * @param deliveries   every ball bowled, wides and no-balls included
 * @param landings     where the balls landed, which has no balls in it unless that was modelled
 * @param fields       what came of the balls bowled to each preset, which is empty unless fields were set. Captains pick
 *                     presets to suit the situation, so these say as much about when a field is set as what it does
 * @param byBoundary   what came of the innings at grounds of each size
 * @param category     whose game the innings were, which decides the targets
 */
public record CalibrationReport(MatchType matchType, int innings, List<Batting> batting, List<Bowling> bowling,
                                Map<WicketType, Integer> dismissals, int runs, int balls, int boundaryRuns,
                                int extras, int wides, int deliveries, Landings landings,
                                Map<FieldPreset, Bowled> fields, Map<BoundaryBand, AtGrounds> byBoundary,
                                Category category) {

    /**
     * How far away the rope was, by its average distance. The bands are about the sizes {@code docs/grounds.md} sets
     * its targets at: 62 metres, the reference ground's 68 and 75.
     */
    public enum BoundaryBand {
        /** Under 65 metres. */
        SHORT,
        /** From 65 to 71 metres, the reference ground's among them. */
        MIDDLE,
        /** Over 71 metres. */
        LONG;

        public static BoundaryBand of(Boundary boundary) {
            double metres = boundary.meanM();
            return metres < 65 ? SHORT : metres <= 71 ? MIDDLE : LONG;
        }
    }

    /**
     * What came of the innings played at grounds of one size.
     *
     * @param deepCatches catches taken by a fielder standing in the deep, which are only known for balls bowled to a
     *                    field that was set
     */
    public record AtGrounds(int innings, int runs, int wickets, int fours, int sixes, int deepCatches) {
        public double foursPerInnings() {
            return ratio(fours, innings);
        }

        public double sixesPerInnings() {
            return ratio(sixes, innings);
        }

        public double deepCatchesPerInnings() {
            return ratio(deepCatches, innings);
        }

        public double runsPerInnings() {
            return ratio(runs, innings);
        }

        public double runsPerWicket() {
            return ratio(runs, wickets);
        }

        private AtGrounds plus(AtGrounds other) {
            return new AtGrounds(innings + other.innings, runs + other.runs, wickets + other.wickets,
                    fours + other.fours, sixes + other.sixes, deepCatches + other.deepCatches);
        }
    }

    /**
     * What came of the balls bowled to a field.
     *
     * @param balls      legal balls
     * @param runs       runs against the bowlers
     * @param boundaries 4s and 6s off the bat
     * @param wickets    wickets credited to the bowlers
     */
    public record Bowled(int balls, int runs, int boundaries, int wickets) {
        public double economy() {
            return ratio(6.0 * runs, balls);
        }

        public double ballsPerWicket() {
            return ratio(balls, wickets);
        }

        public double boundaryShare() {
            return ratio(100.0 * boundaries, balls);
        }

        private Bowled plus(BallResult ball) {
            return new Bowled(balls + (ball.isLegal() ? 1 : 0), runs + ball.bowlerRuns(),
                    boundaries + (isBoundary(ball) ? 1 : 0),
                    wickets + (ball.wicket() && ball.wicketType().bowlerCredit ? 1 : 0));
        }
    }

    /**
     * Where balls landed, and who they got out. Only balls with a trajectory count, wides and no-balls among them.
     *
     * @param balls    how many there were
     * @param onTarget how many pitched in both the length and the line they were aimed at
     * @param byLength what came of each length
     * @param byGround what came of balls that pitched on each kind of ground. One on two kinds counts for both
     * @param byVariation what came of each kind of ball, stock balls among them, picked and not
     */
    public record Landings(int balls, int onTarget, Map<Length, Outcomes> byLength, Map<Ground, Outcomes> byGround,
                           Map<Variation, Bowled> byVariation) {
        public double onTargetShare() {
            return ratio(100.0 * onTarget, balls);
        }
    }

    /**
     * What a ball pitched on: a feature of the pitch, the rough, or none of those.
     */
    public enum Ground {
        CLEAR, CRACK, LOW_PATCH, HIGH_SPOT, ROUGH
    }

    /**
     * What came of some balls.
     */
    public record Outcomes(int balls, Map<WicketType, Integer> dismissals) {
        public int wickets() {
            return dismissals.values().stream().mapToInt(Integer::intValue).sum();
        }

        public double ballsPerWicket() {
            return ratio(balls, wickets());
        }

        public double dismissalShare(WicketType type) {
            return ratio(100.0 * dismissals.getOrDefault(type, 0), wickets());
        }
    }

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
     * in twenty in every format: limited-overs cricket has more wides, but Tests have more byes and leg-byes. The men's
     * sixes are set wide, to catch only a change that loses or multiplies them.
     * <p>
     * The women's come from Cricsheet's ball-by-ball records (cricsheet.org), counted for {@code docs/womens-cricket.md}
     * ("Reference figures"): women's ODIs and T20Is between full members since 2022, England's Rachael Heyhoe Flint
     * Trophy and Charlotte Edwards Cup since 2022, and the women's Tests since 2017. Each range takes in the domestic
     * and the international figure, as the plan aims at the domestic game where they differ. Caught includes caught and
     * bowled, as the engine has no separate dismissal for it. Extras go a point above the domestic figure, as a landed
     * ball's wides follow where it pitched rather than the format's rate.
     */
    private record Targets(Range inningsRuns, Range ballsPerWicket, Range boundaryShare, Range extrasShare,
                           Range caught, Range bowled, Range lbw, Range sixes) {
        static Targets of(MatchType matchType, Category category) {
            // The short formats have innings of their own lengths, so a T20's figures don't fit them
            boolean women = category == Category.WOMEN;
            if (matchType.equals(MatchType.T10)) {
                return new Targets(women ? new Range(80, 105) : new Range(95, 125), new Range(9, 16),
                        new Range(50, 72), new Range(4, 10), new Range(48, 80), new Range(12, 27), new Range(2, 12),
                        women ? new Range(0.7, 3) : new Range(3, 10));
            }
            if (matchType.equals(MatchType.HUNDRED)) {
                return new Targets(women ? new Range(105, 130) : new Range(125, 155), new Range(14, 23),
                        new Range(45, 68), new Range(4, 10), new Range(48, 75), new Range(14, 27), new Range(3, 12),
                        women ? new Range(0.8, 2.5) : new Range(2, 10));
            }
            return switch (category) {
                case MEN -> switch (matchType.tempo()) {
                    case LONG -> new Targets(new Range(280, 380), new Range(55, 70), new Range(45, 60),
                            new Range(4, 7), new Range(55, 65), new Range(15, 22), new Range(12, 20),
                            new Range(0.3, 6));
                    case ONE_DAY -> new Targets(new Range(270, 300), new Range(33, 45), new Range(42, 55),
                            new Range(4, 7), new Range(55, 68), new Range(15, 22), new Range(7, 14), new Range(2, 10));
                    case TWENTY20 -> new Targets(new Range(140, 165), new Range(17, 24), new Range(50, 65),
                            new Range(4, 8), new Range(60, 72), new Range(15, 23), new Range(4, 10), new Range(3, 12));
                };
                // Women's Tests: first innings 326, 3.19 an over, 61 balls a wicket, 53% in boundaries, 0.95 sixes
                // an innings, 4.7% extras; 51% caught, 24% bowled, 21% LBW
                case WOMEN -> switch (matchType.tempo()) {
                    case LONG -> new Targets(new Range(270, 340), new Range(52, 68), new Range(45, 58),
                            new Range(3, 7), new Range(45, 60), new Range(18, 28), new Range(14, 24),
                            new Range(0.3, 1.5));
                    // RHF Trophy: 227 first innings, 33 balls a wicket, 41% in boundaries, 0.9 sixes, 8.6% extras;
                    // 49% caught, 27% bowled, 14% LBW, 6% run out, 4% stumped. Women's ODIs: 236, 35, 44%, 1.6, 6.2%;
                    // 56%, 20%, 13%, 8%, 4%
                    case ONE_DAY -> new Targets(new Range(215, 250), new Range(31, 38), new Range(38, 48),
                            new Range(5, 10), new Range(47, 60), new Range(18, 28), new Range(10, 16),
                            new Range(0.7, 2));
                    // Charlotte Edwards Cup: 138 first innings, 17 balls a wicket, 48% in boundaries, 1.3 sixes, 6.4%
                    // extras; 50% caught, 24% bowled, 8% LBW, 10% run out, 8% stumped. Women's T20Is: 142, 19, 50%,
                    // 1.8, 5.8%; 54%, 21%, 9%, 10%, 6%
                    case TWENTY20 -> new Targets(new Range(125, 150), new Range(16, 21), new Range(45, 55),
                            new Range(5, 10), new Range(48, 60), new Range(18, 27), new Range(5, 12),
                            new Range(1, 2.5));
                };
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
     * For innings on pitches without features at the reference ground.
     */
    public static CalibrationReport of(List<Innings> completed) {
        return of(completed, Collections.nCopies(completed.size(), PitchSurface.NEUTRAL),
                Collections.nCopies(completed.size(), Boundary.REFERENCE));
    }

    /**
     * @param completed  finished innings, all of the same match type
     * @param surfaces   the pitch each was played on, in the same order
     * @param boundaries the boundary each was played within, in the same order
     */
    public static CalibrationReport of(List<Innings> completed, List<PitchSurface> surfaces,
                                       List<Boundary> boundaries) {
        return of(completed, surfaces, boundaries, Category.MEN);
    }

    /**
     * @param category whose game the innings were
     */
    public static CalibrationReport of(List<Innings> completed, List<PitchSurface> surfaces,
                                       List<Boundary> boundaries, Category category) {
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
        int wides = 0;
        int deliveries = 0;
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
                    deliveries++;
                    if (ball.extra() == Extra.WIDE) {
                        wides++;
                    }
                    if (isBoundary(ball)) {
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
                List.copyOf(bowlers), dismissals, runs, balls, boundaryRuns, extras, wides, deliveries,
                landings(completed, surfaces), fields(completed), byBoundary(completed, boundaries), category);
    }

    private static Map<BoundaryBand, AtGrounds> byBoundary(List<Innings> completed, List<Boundary> boundaries) {
        Map<BoundaryBand, AtGrounds> bands = new EnumMap<>(BoundaryBand.class);
        for (int i = 0; i < completed.size(); i++) {
            Innings innings = completed.get(i);
            int runs = 0;
            int wickets = 0;
            int fours = 0;
            int sixes = 0;
            int deepCatches = 0;
            int index = 0;
            for (Over over : innings.getOvers()) {
                for (BallResult ball : over.ballResults()) {
                    Optional<FieldSetting> field = innings.fieldAt(index++);
                    runs += ball.runs();
                    fours += ball.batterRuns() == 4 ? 1 : 0;
                    sixes += ball.batterRuns() == 6 ? 1 : 0;
                    if (ball.wicket()) {
                        wickets++;
                        if (field.isPresent() && caughtInTheDeep(ball, field.get(), innings, over)) {
                            deepCatches++;
                        }
                    }
                }
            }
            bands.merge(BoundaryBand.of(boundaries.get(i)),
                    new AtGrounds(1, runs, wickets, fours, sixes, deepCatches), AtGrounds::plus);
        }
        return bands;
    }

    /**
     * Whether a ball was caught by a fielder in the deep, by where the field had them: it places its fielders as
     * {@code Fielding} does, so this is where the catcher stood.
     */
    private static boolean caughtInTheDeep(BallResult ball, FieldSetting field, Innings innings, Over over) {
        return ball.wicketType() == WicketType.CAUGHT && ball.fielder() != null
                && FieldPlacement.of(field.field(), innings.getBowlingTeam(), over.bowler()).positionOf(ball.fielder())
                .map(at -> at.depth() == Depth.DEEP).orElse(false);
    }

    /**
     * Every 4 and 6 off the bat is a boundary, as the simulator has no all-run fours or overthrows.
     */
    private static boolean isBoundary(BallResult ball) {
        return ball.batterRuns() == 4 || ball.batterRuns() == 6;
    }

    private static Map<FieldPreset, Bowled> fields(List<Innings> completed) {
        Map<FieldPreset, Bowled> fields = new EnumMap<>(FieldPreset.class);
        for (Innings innings : completed) {
            int index = 0;
            for (Over over : innings.getOvers()) {
                for (BallResult ball : over.ballResults()) {
                    // A field that came from no preset has no row to go in
                    FieldPreset preset = innings.fieldAt(index++).map(FieldSetting::preset).orElse(null);
                    if (preset != null) {
                        fields.put(preset, fields.getOrDefault(preset, new Bowled(0, 0, 0, 0)).plus(ball));
                    }
                }
            }
        }
        return fields;
    }

    private static Landings landings(List<Innings> completed, List<PitchSurface> surfaces) {
        int balls = 0;
        int onTarget = 0;
        Map<Length, Outcomes> byLength = new EnumMap<>(Length.class);
        Map<Ground, Outcomes> byGround = new EnumMap<>(Ground.class);
        Map<Variation, Bowled> byVariation = new TreeMap<>(
                Comparator.comparing(Variation::kind).thenComparing(Variation::picked));
        for (int i = 0; i < completed.size(); i++) {
            PitchSurface surface = surfaces.get(i);
            List<Footmarks.FollowThrough> followThroughs = new ArrayList<>();
            // Gathered an over at a time, so that each ball is judged against the rough there was when it was bowled
            int overNumber = 0;
            for (Over over : completed.get(i).getOvers()) {
                // The rough there was when the over was bowled, and the end its balls were bowled towards
                Footmarks footmarks = Footmarks.of(followThroughs);
                End end = End.of(overNumber).opposite();
                int speed = over.bowler().bowlingAttributes().speedInMph();
                for (BallResult ball : over.ballResults()) {
                    Trajectory trajectory = ball.trajectory();
                    if (trajectory == null) {
                        continue;
                    }
                    BattingHand hand = ball.batter().battingAttributes().hand();
                    Length length = Length.of(trajectory.landed(), speed);
                    balls++;
                    if (length == Length.of(trajectory.target(), speed)
                            && Line.of(trajectory.landed(), hand) == Line.of(trajectory.target(), hand)) {
                        onTarget++;
                    }
                    add(byLength, length, ball);
                    byVariation.put(trajectory.variation(), byVariation.getOrDefault(trajectory.variation(),
                            new Bowled(0, 0, 0, 0)).plus(ball));
                    // A full toss doesn't pitch on anything
                    if (length != Length.FULL_TOSS) {
                        for (Ground ground : ground(surface, footmarks, end, trajectory.landed())) {
                            add(byGround, ground, ball);
                        }
                    }
                }
                for (BallResult ball : over.ballResults()) {
                    if (ball.trajectory() != null) {
                        followThroughs.add(new Footmarks.FollowThrough(End.of(overNumber),
                                over.bowler().bowlingAttributes().arm(), ball.trajectory().angle(), speed));
                    }
                }
                overNumber++;
            }
        }
        return new Landings(balls, onTarget, byLength, byGround, byVariation);
    }

    private static Set<Ground> ground(PitchSurface surface, Footmarks footmarks, End end, PitchSpot spot) {
        Set<Ground> ground = EnumSet.noneOf(Ground.class);
        for (PitchFeature feature : surface.featuresAt(end, spot)) {
            ground.add(switch (feature) {
                case PitchFeature.Crack _ -> Ground.CRACK;
                case PitchFeature.LowPatch _ -> Ground.LOW_PATCH;
                case PitchFeature.HighSpot _ -> Ground.HIGH_SPOT;
            });
        }
        if (footmarks.patches().stream().anyMatch(rough -> rough.covers(end, spot))) {
            ground.add(Ground.ROUGH);
        }
        return ground.isEmpty() ? EnumSet.of(Ground.CLEAR) : ground;
    }

    private static <K> void add(Map<K, Outcomes> outcomes, K key, BallResult ball) {
        Outcomes before = outcomes.getOrDefault(key, new Outcomes(0, new EnumMap<>(WicketType.class)));
        if (ball.wicket()) {
            before.dismissals().merge(ball.wicketType(), 1, Integer::sum);
        }
        outcomes.put(key, new Outcomes(before.balls() + 1, before.dismissals()));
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
     * @return how many of every hundred deliveries, legal or not, were wides
     */
    public double widesPerHundred() {
        return ratio(100.0 * wides, deliveries);
    }

    /**
     * @return the figures that have a target range
     */
    public List<Measure> measures() {
        Targets targets = Targets.of(matchType, category);
        int sixes = byBoundary.values().stream().mapToInt(AtGrounds::sixes).sum();
        return List.of(
                measure("Runs per innings", ratio(runs, innings), targets.inningsRuns()),
                measure("Balls per wicket", ratio(balls, wickets()), targets.ballsPerWicket()),
                measure("Runs in boundaries %", ratio(100.0 * boundaryRuns, runs), targets.boundaryShare()),
                measure("Extras %", ratio(100.0 * extras, runs), targets.extrasShare()),
                measure("Caught %", dismissalShare(WicketType.CAUGHT), targets.caught()),
                measure("Bowled %", dismissalShare(WicketType.BOWLED), targets.bowled()),
                measure("LBW %", dismissalShare(WicketType.LBW), targets.lbw()),
                measure("Sixes per innings", ratio(sixes, innings), targets.sixes()));
    }

    public String format() {
        StringBuilder out = new StringBuilder();
        line(out, "=== %s%s: %d innings ===", category == Category.WOMEN ? "Women's " : "", matchType.getLabel(),
                innings);
        line(out, "%-24s%9s  %-12s", "Measure", "Value", "Target");
        for (Measure m : measures()) {
            line(out, "%-24s%9.1f  %-12s%s", m.name(), m.value(),
                    String.format(Locale.ROOT, "%.0f-%.0f", m.low(), m.high()), m.onTarget() ? "ok" : "OFF");
        }
        // Not a measure with a target, but how a landed ball's wides compare with the format's drawn ones
        line(out, "%-24s%9.1f  per 100 deliveries", "Wides", widesPerHundred());
        line(out, "%nDismissals");
        dismissals.keySet().forEach(type -> line(out, "%-24s%8.1f%%", type, dismissalShare(type)));
        line(out, "%n%-20s%8s%8s%8s", "Batter", "Innings", "Average", "SR");
        batting.forEach(b -> line(out, "%-20s%8d%8s%8s", b.name(), b.innings(), figure(b.average()),
                figure(b.strikeRate())));
        line(out, "%n%-20s%8s%8s%8s%8s", "Bowler", "Overs", "Wickets", "Average", "Econ");
        bowling.forEach(b -> line(out, "%-20s%8s%8d%8s%8s", b.name(), Scorecard.formatOvers(b.balls(), matchType.ballsPerOver()), b.wickets(),
                figure(b.average()), figure(b.economy())));
        if (!fields.isEmpty()) {
            line(out, "%n%-16s%10s%8s%8s%8s%8s", "Field", "Balls", "Wickets", "B/W", "Econ", "4s/6s%");
            fields.forEach((preset, b) -> line(out, "%-16s%10d%8d%8s%8s%8s", preset.label(), b.balls(), b.wickets(),
                    figure(b.ballsPerWicket()), figure(b.economy()), figure(b.boundaryShare())));
        }
        if (byBoundary.size() > 1) {
            line(out, "%n%-16s%10s%8s%8s%8s%8s%8s", "Boundary", "Innings", "Runs", "R/W", "4s", "6s", "Deep ct");
            byBoundary.forEach((band, g) -> line(out, "%-16s%10d%8s%8s%8s%8s%8s", band, g.innings(),
                    figure(g.runsPerInnings()), figure(g.runsPerWicket()), figure(g.foursPerInnings()),
                    figure(g.sixesPerInnings()), figure(g.deepCatchesPerInnings())));
        }
        if (landings.balls() > 0) {
            line(out, "%nLanded on target: %.1f%%", landings.onTargetShare());
            outcomes(out, "Length", landings.byLength());
            outcomes(out, "Pitched on", landings.byGround());
            line(out, "%n%-24s%10s%8s%8s", "Kind of ball", "Balls", "B/W", "Econ");
            landings.byVariation().forEach((variation, b) -> line(out, "%-24s%10d%8s%8s",
                    variation.kind().description() + (variation.kind() == Variation.Kind.STOCK ? ""
                            : variation.picked() ? ", picked" : ", not picked"),
                    b.balls(), figure(b.ballsPerWicket()), figure(b.economy())));
        }
        return out.toString();
    }

    private static void outcomes(StringBuilder out, String heading, Map<?, Outcomes> outcomes) {
        line(out, "%n%-16s%10s%8s%8s%8s%8s%8s", heading, "Balls", "B/W", "Caught%", "Bowled%", "LBW%", "St%");
        outcomes.forEach((key, o) -> line(out, "%-16s%10d%8s%8s%8s%8s%8s", key, o.balls(),
                figure(o.ballsPerWicket()), figure(o.dismissalShare(WicketType.CAUGHT)),
                figure(o.dismissalShare(WicketType.BOWLED)), figure(o.dismissalShare(WicketType.LBW)),
                figure(o.dismissalShare(WicketType.STUMPED))));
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
