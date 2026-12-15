package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

/**
 * The per-format odds of an extra, a wicket and each number of runs, shared by {@link ProbabilityBasedBallCalculator} and
 * {@link AttributeBasedBallCalculator}, and the rules for shifting them by how much better the batter is than the
 * bowler.
 */
final class BallOdds {
    /**
     * The batting rating minus the bowling rating in an average match-up (the best bowlers do most of the bowling,
     * so it's a little negative). The odds below are tuned to average cricket, so a match-up with this edge
     * gets them unchanged; this value was picked to keep the simulated averages where they were before skill counted.
     */
    static final int NEUTRAL_EDGE = -3;

    /**
     * How far a bowler's accuracy must be from their overall rating to change how often they bowl wides and no-balls
     * by the usual rate: 10 points above means a fifth fewer, and 10 below a fifth more (see {@link #inaccuracy}).
     */
    static final double ACCURACY_POINTS_PER_WAYWARDNESS = 50;

    /**
     * How far a pair's running (the average of how far each batter's is from their overall rating) must be from level
     * to change how often they're run out, and how many twos and threes they take, by the usual amount: 10 points above
     * means a fifth fewer run outs and a fifth more of the scoring shots' share going for 2 or 3, and 10 below the
     * reverse.
     */
    static final double RUNNING_POINTS_PER_USUAL_RATE = 50;

    /**
     * How much a batter's share of 4s and 6s grows for each point their power is above their overall rating, or shrinks
     * for each point below.
     */
    static final double BOUNDARIES_PER_POWER_POINT = 0.01;

    /**
     * How much less often a batter scores off a ball for each point their power is above their overall rating, or more
     * often for each point below. It about cancels what {@link #BOUNDARIES_PER_POWER_POINT} is worth in runs, so power
     * changes how a batter scores much more than how fast.
     */
    static final double SCORING_PER_POWER_POINT = 0.003;

    /**
     * The most points between a batter's power and their overall rating that count, so the most one-sided hitter or
     * nudger still plays something like cricket.
     */
    static final int MOST_POWER_POINTS = 40;

    /**
     * How many balls a batter takes to get set, after which facing more makes no difference.
     */
    static final int BALLS_TO_GET_SET = 30;

    /**
     * How many times more likely a batter is to get out on the first ball they face than once set. Batters are
     * commonly reckoned to be around one and a half to twice as vulnerable early in an innings.
     */
    static final double NEW_BATTER_WICKET_RISK = 1.9;

    /**
     * How likely a batter is to score off the first ball they face, as a share of how likely once set.
     */
    static final double NEW_BATTER_SCORING = 0.8;

    /**
     * After a break (lunch, tea or stumps) a set batter has to get their eye in again, though not from scratch: they
     * start again as if they'd faced this many balls, so they're a little vulnerable for the first ten or so after it.
     */
    static final int BALLS_SET_AFTER_A_BREAK = 20;

    /**
     * The most of the boundaries' share of a scoring draw that a six factor can give to sixes, so that however short a
     * ground's boundary, some of its boundaries are still fours.
     */
    static final double MOST_SIX_SHARE = 0.75;

    /**
     * How many balls a batter can face before their concentration starts to go.
     */
    static final int CONCENTRATION_LASTS = 150;

    /**
     * How much more likely a batter is to get out for every hundred balls they've faced beyond
     * {@link #CONCENTRATION_LASTS}, as tiredness and lapses of concentration creep in. It's slow: a batter who has
     * batted all day is only a little easier to get out than one who has just got set.
     */
    static final double CONCENTRATION_LAPSE_PER_HUNDRED_BALLS = 0.1;

    /**
     * The most that lost concentration adds to the chance of getting out, reached after 450 balls.
     */
    static final double MOST_CONCENTRATION_LAPSE = 0.3;

    /**
     * How many runs short of a hundred (or two hundred, and so on) a batter gets nervous: the nervous nineties.
     * Short of a fifty it's half as many runs, and half as strong.
     */
    static final int NERVOUS_RUNS = 10;

    /**
     * How far a batter's composure must be above their overall rating to shake off pressure and the nineties entirely,
     * or below it to feel them twice over (see {@link #calm}). It's more than the widest gap a career's batters are
     * given, so nobody generated sits at either end.
     */
    static final double COMPOSURE_POINTS = 20;

    /**
     * How many times more likely a batter in the nineties is to get out.
     */
    static final double NERVES_WICKET_RISK = 1.15;

    /**
     * How likely a batter in the nineties is to score off a ball, as a share of how likely otherwise: they're more
     * careful, and the fielding side sets the field to tie them down.
     */
    static final double NERVES_SCORING = 0.9;

    /**
     * The odds of runs off a ball that isn't a wicket.
     *
     * @param scoringOneIn 1 in this many balls scores, for an average match-up. A whole number in every men's table, as
     *                     it was an int before the women's tables needed finer steps
     * @param outOf        a scoring ball draws a number below this
     * @param sixBelow     below this it's a 6
     * @param fourBelow    then below this it's a 4
     * @param threeBelow   then below this a 3
     * @param twoBelow     then below this a 2, and otherwise a 1
     */
    private record RunOdds(double scoringOneIn, int outOf, int sixBelow, int fourBelow, int threeBelow, int twoBelow) {
        private RunOdds {
            if (!(0 < sixBelow && sixBelow < fourBelow && fourBelow < threeBelow && threeBelow < twoBelow
                    && twoBelow < outOf)) {
                throw new IllegalArgumentException("thresholds must be cumulative so every number of runs can happen");
            }
        }
    }

    /**
     * The chance of each kind of extra off any delivery, wides and no-balls included, before the bowler's style counts.
     * Limited-overs umpires call wides far more strictly, so there are many more of them there. The rates are set so
     * extras make up about 5% of the runs in each format, as in international cricket. The bye rate is for an average
     * keeper; {@link #byeFactor} scales it for a better or worse one.
     */
    private record ExtraOdds(double wide, double noBall, double bye, double legBye) {
    }

    // The wicket odds are for a chance: a catch or stumping can still go down (see Fielding), so they're a little
    // shorter than the dismissals they lead to, to keep averages where they were before chances were missed.
    // P(wicket) 1/57; P(runs) 1/4, of which P(6) 2/118, P(4) 30/118, P(3) 2/118, P(2) 20/118, P(1) 64/118
    private static final BallOdds TEST = new BallOdds(57, new RunOdds(4, 118, 2, 32, 34, 54), new GettingSet(0.855, 1.05),
            new ExtraOdds(0.004, 0.006, 0.003, 0.006), new PressureOdds(8, 60));
    // P(wicket) 1/34; P(runs) 1/2, of which P(6) 5/150, P(4) 25/150, P(3) 3/150, P(2) 22/150, P(1) 95/150
    // The boundary split is lower than it was before bowlers' overs were capped: with weaker bowlers sent down the
    // overs the best two used to bowl, the old one gave well over 300 an innings, with too many of them in boundaries.
    private static final BallOdds FIFTY_OVER = new BallOdds(34, new RunOdds(2, 150, 5, 30, 33, 55), new GettingSet(0.77, 1.05),
            new ExtraOdds(0.025, 0.004, 0.002, 0.012), new PressureOdds(4, 36));
    // P(wicket) 1/17; P(runs) 1/2, of which P(6) 8/80, P(4) 17/80, P(3) 2/80, P(2) 11/80, P(1) 42/80
    // The wicket odds were 1/16 before the powerplay counted. Openers attacking it, and the catches its field brings,
    // took a wicket every 16 balls or so, too few for a T20, so the base odds were lengthened to make up for them.
    private static final BallOdds TWENTY_OVER = new BallOdds(17, new RunOdds(2, 80, 8, 25, 27, 38), new GettingSet(0.66, 1.11),
            new ExtraOdds(0.035, 0.005, 0.002, 0.012), new PressureOdds(3, 18));

    // Women's cricket, tuned to the figures in docs/womens-cricket.md ("Reference figures"), which come from Cricsheet's
    // ball-by-ball records of the women's internationals between full members and the English domestic competitions
    // since 2022. The women's game scores more slowly, hits about a quarter as many sixes and a few fewer fours, and
    // loses wickets about as often, more of them bowled, stumped and run out and fewer caught, as fewer balls are hit
    // in the air towards the rope. They're picked before any draw, and draw exactly as the men's do. Like the men's,
    // they're tuned on the static squads with their finer ratings (InningsSimulatorRunner --women). The 50-over and
    // T20 tables were first tuned on the determinism test's unrated XIs, which score about a tenth more, and left the
    // squads short of runs and bowled out too soon, so they were lengthened and quickened to suit.
    // Four-day: P(wicket) 1/54; P(runs) 1/4.2, of which P(6) 2/236, P(4) 62/236, P(3) 4/236, P(2) 40/236, P(1) 128/236
    private static final BallOdds WOMEN_FOUR_DAY = new BallOdds(54, new RunOdds(4.2, 236, 2, 64, 68, 108),
            new GettingSet(0.855, 1.05), new ExtraOdds(0.004, 0.006, 0.003, 0.006), new PressureOdds(8, 60),
            new DismissalShift(1.3, 1.2, 0.5, 1));
    // P(wicket) 1/32; P(runs) 1/2.3, of which P(6) 3/300, P(4) 54/300, P(3) 7/300, P(2) 50/300, P(1) 186/300
    private static final BallOdds WOMEN_FIFTY_OVER = new BallOdds(32, new RunOdds(2.3, 300, 3, 57, 64, 114),
            new GettingSet(0.77, 1.05), new ExtraOdds(0.025, 0.004, 0.002, 0.012), new PressureOdds(4, 36),
            new DismissalShift(1.3, 1.1, 2, 2.5));
    // P(wicket) 1/17; P(runs) 1/1.93, of which P(6) 4/160, P(4) 34/160, P(3) 4/160, P(2) 24/160, P(1) 94/160. A
    // little more bowled than the 50-over shift, as too many T20 wickets were catches against the domestic 50%.
    private static final BallOdds WOMEN_TWENTY_OVER = new BallOdds(17, new RunOdds(1.93, 160, 4, 38, 42, 66),
            new GettingSet(0.66, 1.11), new ExtraOdds(0.035, 0.005, 0.002, 0.012), new PressureOdds(3, 18),
            new DismissalShift(1.45, 1.1, 2, 2.5));

    // The field in each phase of a limited-overs innings (see inPhase): 10% more wickets in the powerplay, all of them
    // catches, with 5% more balls scored off and 30% more of those in boundaries; in the middle overs 2% fewer scored
    // off and 10% fewer boundaries. They were tuned so each format's averages stay in range (see CalibrationReport).
    private static final Approach POWERPLAY = new Approach(1.1, 1.05, 1.3);

    /**
     * How a free hit scales the odds on top of attacking, which {@code OverCalculator} has the batter do: with nothing
     * to lose but a run out, they swing at more balls and harder, so more go for 4 or 6. Free hits in T20s go for
     * a little over two runs a ball, more than a third of them boundaries, which this gives a 70-rated batter. The
     * wicket factor is left alone: the wickets attacking brings are swings and misses, dot balls off a free hit.
     */
    static final Approach FREE_HIT = new Approach(1, 1.15, 1.5);
    private static final Approach MIDDLE_OVERS = new Approach(1.0, 0.98, 0.9);

    private final int ballsPerWicket;
    private final RunOdds runOdds;
    private final GettingSet gettingSet;
    private final ExtraOdds extraOdds;
    private final PressureOdds pressureOdds;
    private final DismissalShift dismissalShift;

    private BallOdds(int ballsPerWicket, RunOdds runOdds, GettingSet gettingSet, ExtraOdds extraOdds,
                     PressureOdds pressureOdds) {
        this(ballsPerWicket, runOdds, gettingSet, extraOdds, pressureOdds, DismissalShift.NONE);
    }

    private BallOdds(int ballsPerWicket, RunOdds runOdds, GettingSet gettingSet, ExtraOdds extraOdds,
                     PressureOdds pressureOdds, DismissalShift dismissalShift) {
        this.dismissalShift = dismissalShift;
        this.ballsPerWicket = ballsPerWicket;
        this.runOdds = runOdds;
        this.gettingSet = gettingSet;
        this.extraOdds = extraOdds;
        this.pressureOdds = pressureOdds;
    }

    /**
     * The odds above are tuned to average cricket, new batters and set ones together, so a set batter is safer and
     * scores more than them, and a new one less. These factors say how much, for a set batter; a new one's follow
     * from {@link #NEW_BATTER_WICKET_RISK} and {@link #NEW_BATTER_SCORING}. They were picked to keep the simulated
     * averages where they were before getting set counted, and the Test and 50-over wicket factors lowered a little
     * when breaks, concentration and nerves came to count, to make up for the wickets those add. The shorter the
     * format, the sooner batters get out, so the more of their balls are faced while still getting set, and the
     * further a set batter is from average.
     *
     * @param setWicketFactor  multiplies the chance of a set batter getting out
     * @param setScoringFactor multiplies the chance of a set batter scoring off a ball
     */
    private record GettingSet(double setWicketFactor, double setScoringFactor) {
        /**
         * The effect fades with the square of the balls still to go before the batter is set, so it's strongest over
         * their first ten or so balls and has mostly gone by twenty.
         */
        Approach apply(Approach approach, int ballsFaced) {
            double unsettled = unsettled(ballsFaced);
            double wicketFactor = setWicketFactor * (1 + (NEW_BATTER_WICKET_RISK - 1) * unsettled);
            double scoringFactor = setScoringFactor * (1 - (1 - NEW_BATTER_SCORING) * unsettled);
            return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor() * scoringFactor,
                    approach.boundaryFactor(), approach.sixFactor());
        }
    }

    /**
     * @return how far the batter is from set, from 1 before their first ball to 0 once they've faced
     * {@link #BALLS_TO_GET_SET}. It fades with the square of the balls still to go, so it's strongest over their first
     * ten or so balls and has mostly gone by twenty
     */
    static double unsettled(int ballsFaced) {
        return Math.pow(Math.clamp(1 - ballsFaced / (double) BALLS_TO_GET_SET, 0, 1), 2);
    }

    /**
     * @return the balls the batter counts as having faced towards getting set: all of them, unless a break has sent a
     * set batter back to {@link #BALLS_SET_AFTER_A_BREAK}
     */
    static int settled(BatterState batter) {
        return Math.min(batter.ballsFaced(), batter.ballsSinceBreak() + BALLS_SET_AFTER_A_BREAK);
    }

    /**
     * Adjusts an approach for how set the batter is, as {@link #whenFaced(Approach, BatterState)} does for a batter
     * with no runs who hasn't been through a break.
     *
     * @param ballsFaced how many balls the batter has already faced this innings
     */
    Approach whenFaced(Approach approach, int ballsFaced) {
        return whenFaced(approach, BatterState.faced(ballsFaced));
    }

    /**
     * Adjusts an approach for where the batter's innings has got to:
     * <ul>
     *     <li>a new batter hasn't got their eye in, so is more likely to get out and less likely to score, until
     *     they've faced {@link #BALLS_TO_GET_SET} balls</li>
     *     <li>a break unsettles a set batter, who starts again as if they'd faced {@link #BALLS_SET_AFTER_A_BREAK}</li>
     *     <li>a long innings wears down concentration (see {@link #CONCENTRATION_LASTS})</li>
     *     <li>nearing a hundred, or less so a fifty, makes a batter nervous (see {@link #NERVOUS_RUNS})</li>
     * </ul>
     * Only the odds change, not how many numbers are drawn, so seeded simulations stay deterministic.
     */
    Approach whenFaced(Approach approach, BatterState batter) {
        return whenFaced(approach, batter, 1);
    }

    /**
     * As {@link #whenFaced(Approach, BatterState)}, for a batter who feels the nineties as much as {@code calm} says
     * (see {@link #calm}): both the risk they add and the care that slows the scoring, as a batter who doesn't feel
     * them plays on as before. A calm of 1 multiplies exactly, so leaves the odds exactly as they were.
     */
    Approach whenFaced(Approach approach, BatterState batter, double calm) {
        Approach set = gettingSet.apply(approach, settled(batter));
        double nerves = nerves(batter.runs()) * calm;
        double wicketFactor = concentration(batter.ballsFaced()) * (1 + (NERVES_WICKET_RISK - 1) * nerves);
        double scoringFactor = 1 - (1 - NERVES_SCORING) * nerves;
        return new Approach(set.wicketFactor() * wicketFactor, set.scoringFactor() * scoringFactor,
                set.boundaryFactor(), set.sixFactor());
    }

    /**
     * @return what lost concentration multiplies the chance of getting out by: 1 until the batter has faced
     * {@link #CONCENTRATION_LASTS} balls, then rising slowly to at most {@code 1 + }{@link #MOST_CONCENTRATION_LAPSE}
     */
    static double concentration(int ballsFaced) {
        double beyond = Math.max(0, ballsFaced - CONCENTRATION_LASTS) / 100.0;
        return 1 + Math.min(MOST_CONCENTRATION_LAPSE, beyond * CONCENTRATION_LAPSE_PER_HUNDRED_BALLS);
    }

    /**
     * @return how nervous a batter on this score is, from 0 to 1: fully within {@link #NERVOUS_RUNS} of a hundred
     * (or two hundred, and so on), half within half as many of a fifty (or one hundred and fifty), and otherwise not
     * at all
     */
    static double nerves(int runs) {
        int pastHundreds = runs % 100;
        if (pastHundreds >= 100 - NERVOUS_RUNS) {
            return 1;
        }
        return pastHundreds < 50 && pastHundreds >= 50 - NERVOUS_RUNS / 2 ? 0.5 : 0;
    }

    /**
     * How much more likely a batter is to get out for each dot ball in a row beyond the format's usual run of them.
     */
    static final double PRESSURE_PER_DOT_BALL = 0.04;

    /**
     * The most dot balls beyond the usual run that add to the pressure, so it tops out at 20% more likely to get out.
     * Batters dig in after a while, and an uncapped rise would turn a long maiden spell in a Test into a collapse.
     */
    static final int MOST_PRESSING_DOT_BALLS = 5;

    /**
     * How much less likely a batter is to get out once the partnership is settled, as a share of the usual chance.
     */
    static final double SETTLED_PARTNERSHIP_RELIEF = 0.1;

    /**
     * Multiplies the chance of a wicket on top of the pressure. Settled partnerships are commoner than long runs of dot
     * balls, so without it batters would get out about 6% less often than before pressure counted; this puts the
     * simulated averages back where they were. It was fitted with {@code InningsSimulatorRunner}'s calibration report,
     * so rerun that to refit it after changing the pressure or the wicket odds.
     */
    static final double PRESSURE_NEUTRAL_FACTOR = 1.06;

    /**
     * The format's numbers for {@link Pressure}.
     *
     * @param usualDotBalls  how many dot balls in a row pass without adding pressure. Batters in a Test score off
     *                       about one ball in four, so a run of several is ordinary there; in the shorter formats,
     *                       scoring off about every other ball, a run of four is already unusual
     * @param settledBalls   how many balls a partnership takes to be settled, the relief growing evenly until then;
     *                       about as long as a typical partnership in the format lasts
     */
    private record PressureOdds(int usualDotBalls, int settledBalls) {
        int pressingDotBalls(Pressure pressure) {
            return Math.clamp(pressure.dotBalls() - usualDotBalls, 0, MOST_PRESSING_DOT_BALLS);
        }

        Approach apply(Approach approach, Pressure pressure, double calm) {
            int pressing = pressingDotBalls(pressure);
            double relief = SETTLED_PARTNERSHIP_RELIEF * Math.min(pressure.partnershipBalls() / (double) settledBalls, 1);
            double wicketFactor = PRESSURE_NEUTRAL_FACTOR * (1 + PRESSURE_PER_DOT_BALL * pressing * calm)
                    * (1 - relief);
            // Left alone in an ordinary match, so that it's decided exactly as before nerves counted
            if (pressure.nerves() > 0) {
                wicketFactor *= 1 + pressure.nerves() * calm;
            }
            return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor(),
                    approach.boundaryFactor(), approach.sixFactor());
        }
    }

    /**
     * Adjusts an approach for the pressure the batting side is under: a run of dot balls makes a wicket a little more
     * likely, and a settled partnership a little less. A batter's nerves on a big occasion make it likelier still.
     * Only the odds change, not how many numbers are drawn, so seeded simulations stay deterministic.
     */
    Approach underPressure(Approach approach, Pressure pressure) {
        return underPressure(approach, pressure, 1);
    }

    /**
     * As {@link #underPressure(Approach, Pressure)}, for a batter who feels what pressure adds to the chance of a wicket
     * as much as {@code calm} says (see {@link #calm}): the dot balls and the occasion's nerves, not the settled
     * partnership's relief. A calm of 1 multiplies exactly, so leaves the odds exactly as they were.
     */
    Approach underPressure(Approach approach, Pressure pressure, double calm) {
        return pressureOdds.apply(approach, pressure, calm);
    }

    /**
     * How much more likely a batter is to get out in a collapse, as a share of the usual chance, for each wicket in
     * quick succession beyond the first (see {@link Pressure#quickWickets}).
     */
    static final double COLLAPSE_WICKET_RISK = 0.1;

    /**
     * The most quick wickets beyond the first that count, so a collapse makes a wicket at most a fifth more likely.
     * Without a cap, one bad spell would snowball through the rest of the side.
     */
    static final int MOST_COLLAPSE_WICKETS = 2;

    /**
     * Adjusts an approach for a collapse: two or more wickets in quick succession unsettle the batters, until the new
     * pair have been together a while (see {@link Pressure#QUICK_BALLS}). A batter feels it as much as {@code calm}
     * says (see {@link #calm}). Only a batter with traits of their own feels it ({@link BattingAttributes#rated}), so
     * one nobody has rated plays exactly as before collapses counted. The wicket odds were tuned before then; the few
     * wickets this adds are part of how real collapses come about, so they weren't tuned back out.
     */
    Approach inACollapse(Approach approach, Pressure pressure, BattingAttributes batting) {
        int beyondFirst = Math.min(pressure.quickWickets() - 1, MOST_COLLAPSE_WICKETS);
        if (beyondFirst <= 0 || !batting.rated()) {
            return approach;
        }
        double wicketFactor = 1 + COLLAPSE_WICKET_RISK * beyondFirst * calm(batting);
        return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor(),
                approach.boundaryFactor(), approach.sixFactor());
    }

    /**
     * How much less likely a batter in the best of form is to get out on the first ball they face, as a share of the
     * usual chance, and how much more likely one in the worst of it is. It fades as {@link #unsettled} does, as form
     * shows most before a batter has got their eye in: once in, they're in. Getting set makes a new batter about twice
     * as likely to get out as a set one ({@link #NEW_BATTER_WICKET_RISK}), so this takes back up to a quarter of that.
     */
    static final double CONFIDENT_START = 0.25;

    /**
     * How much more often a batter in the best of form scores off a ball while getting set, as a share of the usual
     * chance, and how much less often one in the worst of it does. It fades as {@link #CONFIDENT_START} does.
     */
    static final double CONFIDENT_SCORING = 0.1;

    /**
     * How much more likely a bowler in the best of form is to take a wicket with any ball, as a share of the usual
     * chance, and how much less likely one in the worst of it is. It's small, as the bowler's form already adds to
     * their rating for the match: this is the part that comes from believing in it.
     */
    static final double CONFIDENT_BOWLING = 0.05;

    /**
     * Adjusts an approach for how sure of themselves the batter and the bowler are from the matches before this one
     * (see {@link Confidence}): the batter's counts while they're getting set, and the bowler's on every ball. With no
     * confidence either way the approach is given back as it was, without a sum, so a match outside a career plays
     * exactly as before confidence counted.
     */
    Approach withConfidence(Approach approach, Confidence confidence, BatterState batter) {
        if (confidence.none()) {
            return approach;
        }
        double start = confidence.batter() * unsettled(settled(batter));
        double wicketFactor = (1 - CONFIDENT_START * start) * (1 + CONFIDENT_BOWLING * confidence.bowler());
        double scoringFactor = 1 + CONFIDENT_SCORING * start;
        return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor() * scoringFactor,
                approach.boundaryFactor(), approach.sixFactor());
    }

    /**
     * @return how much of what pressure and the nineties do to the batter they feel: 1 for a batter
     * whose composure equals their overall rating, falling evenly to none {@link #COMPOSURE_POINTS} above it and
     * rising to twice as much as far below
     */
    public static double calm(BattingAttributes batting) {
        return Math.clamp(1 - (batting.composure() - batting.overallRating()) / COMPOSURE_POINTS, 0, 2);
    }

    /**
     * @return how many of the dot balls in a row are beyond the format's usual run of them, and so add to the
     * pressure, up to {@link #MOST_PRESSING_DOT_BALLS}
     */
    int pressingDotBalls(Pressure pressure) {
        return pressureOdds.pressingDotBalls(pressure);
    }

    /**
     * @return whether the partnership has lasted long enough to be settled, and so give the batters its full relief
     */
    boolean settledPartnership(Pressure pressure) {
        return pressure.partnershipBalls() >= pressureOdds.settledBalls();
    }

    /**
     * @return the men's odds for the format, as every match had before women's cricket was played
     */
    static BallOdds of(MatchType matchType) {
        return switch (matchType) {
            case TEST, FOUR_DAY -> TEST;
            case FIFTY_OVER -> FIFTY_OVER;
            case TWENTY_OVER -> TWENTY_OVER;
        };
    }

    /**
     * @return the odds for the format in the category's game. The men's are {@link #of(MatchType)}'s, whatever else
     * changes, so a men's ball draws exactly as it did before women's cricket was played
     */
    static BallOdds of(MatchType matchType, Category category) {
        return switch (category) {
            case MEN -> of(matchType);
            case WOMEN -> switch (matchType) {
                case TEST, FOUR_DAY -> WOMEN_FOUR_DAY;
                case FIFTY_OVER -> WOMEN_FIFTY_OVER;
                case TWENTY_OVER -> WOMEN_TWENTY_OVER;
            };
        };
    }

    /**
     * How a category's dismissals differ from the men's mix for the same ball (see {@link DismissalMix}): each
     * multiplies that way of getting out, and caught takes up the difference.
     */
    record DismissalShift(double bowled, double lbw, double stumped, double runOut) {
        static final DismissalShift NONE = new DismissalShift(1, 1, 1, 1);
    }

    /**
     * @return the mix of the ways a wicket falls in this game, from the men's mix for the ball. The men's is the
     * same mix, so that no rounding can change which dismissal a seeded roll gives
     */
    DismissalMix dismissals(DismissalMix mix) {
        return dismissalShift == DismissalShift.NONE ? mix : mix.shifted(dismissalShift);
    }

    /**
     * How much more often a bowler of this style bowls wides and no-balls than the format's rate. Fast bowlers push
     * for pace and overstep or stray more; everyone else is taken as average.
     */
    static double wayward(BowlingStyle style) {
        return switch (style) {
            case FAST -> 1.3;
            case FAST_MEDIUM -> 1.15;
            default -> 1;
        };
    }

    /**
     * How many times the format's bye rate a keeper of this rating lets through. It falls evenly from 1 for an
     * {@link FieldingAttributes#AVERAGE_RATING average} keeper to none for a flawless one, and rises at the same rate
     * below average, so a 40-rated stand-in gives away twice as many.
     *
     * @param keeping the wicketkeeper's {@link FieldingAttributes#keeping() keeping} rating
     */
    static double byeFactor(int keeping) {
        return (100.0 - Math.clamp(keeping, 0, 100)) / (100 - FieldingAttributes.AVERAGE_RATING);
    }

    /**
     * Decides whether a delivery is an extra, drawing once whatever the outcome, so the draws that follow line up
     * from one delivery to the next. An average keeper leaves the odds as they were before keeping counted.
     *
     * @param keeping the wicketkeeper's keeping rating, which decides how many byes get through
     * @return the kind of extra, or {@code null} if the ball is bowled to the batter as usual
     */
    Extra extra(RandomGenerator random, BowlingStyle style, int keeping) {
        return extra(random, wayward(style), keeping, Wide.DRAWN);
    }

    /**
     * Like {@link #extra(RandomGenerator, BowlingStyle, int)}, but a bowler more accurate than their overall rating
     * bowls fewer wides and no-balls, and a less accurate one more (see {@link #inaccuracy}).
     */
    Extra extra(RandomGenerator random, BowlingAttributes bowling, int keeping) {
        return extra(random, bowling, keeping, Wide.DRAWN);
    }

    /**
     * Whether a ball is a wide: drawn at the format's rate when nothing says where it went, or already decided by where
     * it passed the batter (see {@code LandingEffect}).
     */
    enum Wide {
        DRAWN, CALLED, NOT_CALLED
    }

    /**
     * Like {@link #extra(RandomGenerator, BowlingAttributes, int)}, for a ball whose wide may already have been
     * decided. It draws once, as that does, so the draws that follow line up whichever way the wide went. A ball
     * already called wide is one whatever the draw; one that isn't can still be a no-ball or give byes or leg-byes,
     * at the usual rates.
     */
    Extra extra(RandomGenerator random, BowlingAttributes bowling, int keeping, Wide wide) {
        return extra(random, bowling, keeping, wide, false);
    }

    /**
     * Like {@link #extra(RandomGenerator, BowlingAttributes, int, Wide)}, for a ball the umpire may already have called
     * a no-ball for being one bouncer too many (see {@link Bouncer}). It still draws once. A wide is called first, as a
     * ball passing out of the batter's reach is one whatever its height.
     */
    Extra extra(RandomGenerator random, BowlingAttributes bowling, int keeping, Wide wide, boolean noBallCalled) {
        return extra(random, wayward(bowling.style()) * inaccuracy(bowling), keeping, wide, noBallCalled);
    }

    /**
     * How many times as many wides and no-balls as is usual for their style a bowler of this accuracy bowls. It's 1
     * when their accuracy equals their overall rating, falls by a fiftieth for each point of accuracy above it and
     * rises by as much for each point below, between a quarter and twice as many.
     */
    static double inaccuracy(BowlingAttributes bowling) {
        return Math.clamp(1 - (bowling.accuracy() - bowling.overallRating()) / ACCURACY_POINTS_PER_WAYWARDNESS,
                0.25, 2);
    }

    private Extra extra(RandomGenerator random, double wayward, int keeping, Wide called) {
        return extra(random, wayward, keeping, called, false);
    }

    private Extra extra(RandomGenerator random, double wayward, int keeping, Wide called, boolean noBallCalled) {
        double draw = random.nextDouble();
        if (called == Wide.CALLED) {
            return Extra.WIDE;
        }
        if (noBallCalled) {
            return Extra.NO_BALL;
        }
        // A ball already found not to be wide has no share of the draw for one. The other extras keep shares of the
        // same size, so a ball that isn't wide is as likely as ever to be each of them
        double wide = called == Wide.DRAWN ? extraOdds.wide() * wayward : 0;
        double noBall = wide + extraOdds.noBall() * wayward;
        double bye = noBall + extraOdds.bye() * byeFactor(keeping);
        double legBye = bye + extraOdds.legBye();
        if (draw < wide) {
            return Extra.WIDE;
        } else if (draw < noBall) {
            return Extra.NO_BALL;
        } else if (draw < bye) {
            return Extra.BYE;
        } else if (draw < legBye) {
            return Extra.LEG_BYE;
        }
        return null;
    }

    /**
     * The delivery that {@link #extra} decided was an extra. Nobody is out off one: run outs and stumpings off wides
     * and no-balls are rare enough to leave out. Off a no-ball the batter plays a shot as usual, at the usual odds;
     * the other extras' runs are drawn here, mostly singles with the odd boundary.
     *
     * @param edge     the batter's scoring edge, for the runs off a no-ball
     * @param approach how the batter is playing, for the runs off a no-ball
     */
    BallResult extraBall(RandomGenerator random, Extra extra, Player batter, double edge, Approach approach) {
        return extraBall(random, extra, batter, edge, approach, 1);
    }

    /**
     * Like {@link #extraBall(RandomGenerator, Extra, Player, double, Approach)}, with the batter's {@link #running} for
     * the runs off a no-ball.
     */
    BallResult extraBall(RandomGenerator random, Extra extra, Player batter, double edge, Approach approach,
                         double running) {
        int runs = switch (extra) {
            case NO_BALL -> 1 + runs(random, edge, approach, running);
            // A wide that beats the keeper and reaches the boundary is five: the penalty and four more
            case WIDE -> runsOrBoundary(random, 90, 95, 5);
            case BYE -> runsOrBoundary(random, 55, 70, 4);
            case LEG_BYE -> runsOrBoundary(random, 75, 85, 4);
        };
        return BallResult.extra(extra, runs, batter);
    }

    /**
     * Draws out of 100: below {@code oneBelow} it's 1 run, then below {@code twoBelow} 2, and otherwise the boundary.
     */
    private static int runsOrBoundary(RandomGenerator random, int oneBelow, int twoBelow, int boundary) {
        int draw = random.nextInt(100);
        return draw < oneBelow ? 1 : draw < twoBelow ? 2 : boundary;
    }

    /**
     * @param edge positive when the batter is better than the bowler, relative to an average match-up
     */
    boolean wicket(RandomGenerator random, double edge) {
        return wicket(random, edge, Approach.NEUTRAL);
    }

    boolean wicket(RandomGenerator random, double edge, Approach approach) {
        return random.nextDouble() < wicketChance(edge, approach);
    }

    private double wicketChance(double edge, Approach approach) {
        double skillFactor = Math.clamp(1 - edge / 100.0, 0.4, 2.0); // better batters get out less often
        return skillFactor * approach.wicketFactor() / ballsPerWicket;
    }

    /**
     * Whether a ball takes a wicket, and if so whether it's one the field added.
     */
    enum Wicket {
        NOT_OUT,
        /** Out in any of the usual ways, which the dismissal mix then picks */
        OUT,
        /** Caught by a fielder who's only there because of the field, off a shot that would otherwise be safe */
        CAUGHT_BY_THE_FIELD
    }

    /**
     * Like {@link #wicket(RandomGenerator, double, Approach)}, with the field's effect on top. It draws once, as that
     * does. A field that adds wickets leaves every usual one standing and adds catches. One that takes them away
     * lowers the chance, and what's lost are catches, so the mix for an {@link Wicket#OUT} must then be one
     * {@link DismissalMix#withFewerCatches with fewer of them}.
     *
     * @param approach how the batter is playing, already adjusted for how set they are
     * @param field    multiplies the chance of a wicket (see {@link FieldOdds})
     */
    Wicket wicket(RandomGenerator random, double edge, Approach approach, double field) {
        double usual = wicketChance(edge, approach);
        double draw = random.nextDouble();
        if (draw < usual * Math.min(field, 1)) {
            return Wicket.OUT;
        }
        return draw < usual * field ? Wicket.CAUGHT_BY_THE_FIELD : Wicket.NOT_OUT;
    }

    /**
     * How the field in each phase of a limited-overs innings scales the odds, on top of the batter's approach. With
     * only two fielders out in the powerplay, more shots reach the boundary, and more are caught by those crowding the
     * bat. In the middle overs the field spreads out, so boundaries are harder to find and batters settle for singles.
     * The death overs keep the middle overs' field, but the batters attack (see
     * {@code SituationalBattingApproachChooser}), so the boundary share there is left as it is. Over a whole innings
     * the phases about cancel out, so averages stay close to where they were before phases counted.
     */
    static Approach inPhase(InningsPhase phase) {
        return switch (phase) {
            case POWERPLAY -> POWERPLAY;
            case MIDDLE_OVERS -> MIDDLE_OVERS;
            case DEATH_OVERS, NONE -> Approach.NEUTRAL;
        };
    }

    /**
     * @param edge positive when the batter is better than the bowler, relative to an average match-up
     */
    int runs(RandomGenerator random, double edge) {
        return runs(random, edge, Approach.NEUTRAL);
    }

    int runs(RandomGenerator random, double edge, Approach approach) {
        return runs(random, edge, approach, 1);
    }

    /**
     * Like {@link #runs(RandomGenerator, double, Approach)}, for a batter who takes {@code running} times the usual
     * share of 2s and 3s (see {@link #running}). It draws the same numbers however they run.
     */
    int runs(RandomGenerator random, double edge, Approach approach, double running) {
        double skillFactor = Math.clamp(1 + edge / 200.0, 0.7, 1.3); // better batters score off more balls
        if (random.nextDouble() >= skillFactor * approach.scoringFactor() / runOdds.scoringOneIn()) {
            return 0;
        }
        // A neutral approach draws exactly as before, so seeded results don't change
        double numberOfRunsDecider = approach.boundaryFactor() == 1 ? random.nextInt(runOdds.outOf())
                : boundaryWeighted(random, approach.boundaryFactor());
        if (numberOfRunsDecider < sixBelow(approach.sixFactor())) {
            return 6;
        } else if (numberOfRunsDecider < runOdds.fourBelow()) {
            return 4;
        } else if (numberOfRunsDecider < stretched(runOdds.threeBelow(), running)) {
            return 3;
        } else if (numberOfRunsDecider < stretched(runOdds.twoBelow(), running)) {
            return 2;
        } else {
            return 1;
        }
    }

    /**
     * @return where the line between sixes and fours falls for a ball whose share of sixes among the boundaries is
     * {@code sixFactor} times the format's. The boundaries keep their share of the draw, so a draw that was a 4 or a 6
     * still is one, and only which of the two changes. A factor of exactly 1 leaves the format's own line, so seeded
     * results don't change
     */
    private double sixBelow(double sixFactor) {
        if (sixFactor == 1) {
            return runOdds.sixBelow();
        }
        if (sixFactor < 1) {
            return runOdds.sixBelow() * sixFactor;
        }
        // Never below the format's own line, so that a factor over 1 never gives fewer sixes, even if a format's
        // share were ever over the cap
        return Math.max(runOdds.sixBelow(), Math.min(runOdds.sixBelow() * sixFactor,
                runOdds.fourBelow() * MOST_SIX_SHARE));
    }

    /**
     * How many times as often as usual the striker is run out, running with this partner. It's 1 when the pair's
     * {@link #runningGap running} is level, falls by a fiftieth for each point above and rises by as much for each point
     * below, between a quarter and twice as often.
     */
    static double runOutRisk(BattingAttributes striker, BattingAttributes nonStriker) {
        return runOutRisk(striker, nonStriker, 0);
    }

    /**
     * As {@link #runOutRisk(BattingAttributes, BattingAttributes)}, against a side whose arms are {@code arm} points
     * stronger than its speed (see {@link Delivery#arm()}), which counts as much against the pair as a point of their
     * running counts for them. A side whose arms are as its speed leaves the risk exactly as it was.
     */
    static double runOutRisk(BattingAttributes striker, BattingAttributes nonStriker, double arm) {
        return Math.clamp(1 - (runningGap(striker, nonStriker) - arm) / RUNNING_POINTS_PER_USUAL_RATE, 0.25, 2);
    }

    /**
     * How many times their usual share of the scoring shots a striker running with this partner takes 2 or 3 off, at
     * the expense of singles: the mirror image of {@link #runOutRisk}.
     */
    static double running(BattingAttributes striker, BattingAttributes nonStriker) {
        return running(striker, nonStriker, 0);
    }

    /**
     * As {@link #running(BattingAttributes, BattingAttributes)}, against a side whose arms are {@code arm} points
     * stronger than its speed: a strong arm deters the second run. A side whose arms are as its speed leaves it exactly
     * as it was.
     */
    static double running(BattingAttributes striker, BattingAttributes nonStriker, double arm) {
        return Math.clamp(1 + (runningGap(striker, nonStriker) - arm) / RUNNING_POINTS_PER_USUAL_RATE, 0.25, 2);
    }

    /**
     * A run needs both batters, so the pair's running is the average of how far each one's is above their overall
     * rating: a quick partner makes up for a slow batter.
     */
    private static double runningGap(BattingAttributes striker, BattingAttributes nonStriker) {
        return (striker.runningAbility() - striker.overallRating()
                + nonStriker.runningAbility() - nonStriker.overallRating()) / 2.0;
    }

    /**
     * How a batter's power shifts the odds: more of their scoring shots go for 4 or 6, but they score off fewer balls,
     * while one who'd rather rotate the strike does the reverse. {@link Approach#NEUTRAL} when their power equals their
     * overall rating.
     */
    static Approach power(BattingAttributes batting) {
        int gap = Math.clamp(batting.powerAbility() - batting.overallRating(), -MOST_POWER_POINTS, MOST_POWER_POINTS);
        return new Approach(1, 1 - gap * SCORING_PER_POWER_POINT, 1 + gap * BOUNDARIES_PER_POWER_POINT);
    }

    /**
     * @return a threshold for 2s or 3s, moved so that its distance beyond the 4s' is {@code running} times as great.
     * As {@code running} is positive the thresholds stay in order, and as it's at most 2 (see {@link #running}) they
     * leave room for singles in every format.
     */
    private double stretched(int threshold, double running) {
        return runOdds.fourBelow() + (threshold - runOdds.fourBelow()) * running;
    }

    /**
     * Draws a number from 0 to {@code outOf} like {@code random.nextInt(outOf)}, but with the 6s' and 4s' share of it
     * scaled by {@code boundaryFactor}, and the rest left as it is.
     * <p>
     * It draws from a line stretched to fit the bigger (or smaller) boundary share, then maps the draw back onto the
     * usual 0 to {@code outOf}: a draw in the stretched boundary part is shrunk back into 0 to {@code fourBelow}, and
     * one beyond it is shifted down by the stretch, so it lands where it would have without one. The result isn't
     * always a whole number, but only its place among the thresholds matters.
     */
    private double boundaryWeighted(RandomGenerator random, double boundaryFactor) {
        int boundaries = runOdds.fourBelow();
        double decider = random.nextDouble() * (boundaries * boundaryFactor + runOdds.outOf() - boundaries);
        return decider < boundaries * boundaryFactor ? decider / boundaryFactor : decider - boundaries * (boundaryFactor - 1);
    }

    /**
     * How a batter's {@link BattingAggression} scales the odds, on top of the batter's edge over the bowler.
     *
     * @param wicketFactor   multiplies the chance of a wicket
     * @param scoringFactor  multiplies the chance of scoring off a ball
     * @param boundaryFactor multiplies the share of scoring balls that go for 4 or 6
     * @param sixFactor      multiplies the share of those 4s and 6s that are 6s (see {@link #sixBelow})
     */
    record Approach(double wicketFactor, double scoringFactor, double boundaryFactor, double sixFactor) {
        static final Approach NEUTRAL = new Approach(1, 1, 1);

        /**
         * An approach that leaves the split between 4s and 6s as the format has it.
         */
        Approach(double wicketFactor, double scoringFactor, double boundaryFactor) {
            this(wicketFactor, scoringFactor, boundaryFactor, 1);
        }

        /**
         * @return the scoring, boundary and six odds of this approach scaled by {@code field}'s, for the runs off a ball
         * bowled with that field, at that ground, or by a batter with that {@link BallOdds#power power}. The wicket
         * factor stays this one's, as {@link #wicket(RandomGenerator, double, Approach, double)} applies the field's
         * itself.
         */
        Approach withField(Approach field) {
            return new Approach(wicketFactor, scoringFactor * field.scoringFactor(),
                    boundaryFactor * field.boundaryFactor(), sixFactor * field.sixFactor());
        }

        /**
         * @return this approach with the chance of a wicket multiplied by {@code factor}
         */
        Approach withWickets(double factor) {
            return new Approach(wicketFactor * factor, scoringFactor, boundaryFactor, sixFactor);
        }

        /**
         * Attacking scores more, especially in boundaries, and gets out more; defending the reverse. The better the
         * batter's ability at that approach, the more it gains and the less it costs: a 100-rated attacker scores
         * faster than a 0-rated one and gets out less often doing it; a 100-rated defender is harder to dismiss and
         * gives up fewer runs.
         *
         * @param ability the batter's aggressive ability when attacking, or defensive ability when defending, 0–100
         */
        static Approach of(BattingAggression aggression, int ability) {
            double skill = Math.clamp(ability / 100.0, 0, 1);
            return switch (aggression) {
                case ATTACK -> new Approach(1.8 - 0.6 * skill, 1.1 + 0.15 * skill, 1.3 + 0.5 * skill);
                case NEUTRAL -> NEUTRAL;
                case DEFEND -> new Approach(0.8 - 0.3 * skill, 0.6 + 0.2 * skill, 0.5 + 0.3 * skill);
            };
        }

        /**
         * @return this approach with each of its factors multiplied by {@code other}'s
         */
        Approach times(Approach other) {
            return new Approach(wicketFactor * other.wicketFactor, scoringFactor * other.scoringFactor,
                    boundaryFactor * other.boundaryFactor);
        }

        /**
         * How playing the field scales the odds, on top of how the batter has been told to play. Each reading gives
         * something up for what it gains, and the better the batter at what it asks of them, the more it gains:
         * running for working the singles, aggression for hitting over the top, and defence for soft hands.
         * <p>
         * Working the singles scores off more balls but sends fewer to the rope, and is out no more often than
         * usual: the wickets it saves come from aiming away from the ring's catchers. Hitting over the
         * top finds more boundaries and is caught more often. Soft hands get out less and score less. Against the
         * short-ball trap, hooking (by short-ball ability) finds more boundaries and is caught more often, the more so
         * the worse the batter is at it, and ducking (by short-ball ability too) gives the trap fewer catches but
         * scores off fewer balls. Hitting into the open side of a packed field (by aggression) scores off more balls
         * and is out a little more often, playing against the line. Where the batter aims (see {@code Strokeplay})
         * adds to the singles and the boundaries when the ball lands, as the gaps they aim at have nobody to stop it.
         */
        static Approach of(FieldReading reading, BattingAttributes batting) {
            return of(reading, switch (reading) {
                case NONE -> batting.overallRating();
                case WORK_SINGLES -> batting.runningAbility();
                case TAKE_ON, INTO_THE_OFF_SIDE, INTO_THE_LEG_SIDE -> batting.aggressiveAbility();
                case SOFT_HANDS -> batting.defensiveAbility();
                case HOOK, DUCK -> batting.shortBallAbility();
            });
        }

        /**
         * Like {@link #of(FieldReading, BattingAttributes)}, for a batter whose ability at what the reading asks of
         * them is given, 0–100.
         */
        static Approach of(FieldReading reading, int ability) {
            double skill = Math.clamp(ability / 100.0, 0, 1);
            return switch (reading) {
                case NONE -> NEUTRAL;
                case WORK_SINGLES -> new Approach(1, 1.02 + 0.05 * skill, 0.8);
                case TAKE_ON -> new Approach(1.25 - 0.15 * skill, 1, 1.15 + 0.2 * skill);
                case SOFT_HANDS -> new Approach(0.95 - 0.05 * skill, 0.88 + 0.04 * skill, 0.85);
                case HOOK -> new Approach(1.3 - 0.2 * skill, 1, 1.15 + 0.25 * skill);
                case DUCK -> new Approach(0.95 - 0.1 * skill, 0.85, 0.75);
                case INTO_THE_OFF_SIDE, INTO_THE_LEG_SIDE -> new Approach(1.1 - 0.05 * skill, 1.03 + 0.05 * skill, 1);
            };
        }

        /**
         * Like {@link #of(BattingAggression, int)}, with the ability that suits the approach: the batter's aggressive
         * ability when attacking (or playing neutral, when it doesn't matter), and defensive ability when defending.
         */
        static Approach of(BattingAggression aggression, BattingAttributes batting) {
            return of(aggression, aggression == BattingAggression.DEFEND ? batting.defensiveAbility() : batting.aggressiveAbility());
        }
    }
}
