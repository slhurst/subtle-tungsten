package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

/**
 * The odds of each thing that can happen off a ball in one format and category, shared by
 * {@link ProbabilityBasedBallCalculator} and {@link AttributeBasedBallCalculator}: how often a wicket falls, and the
 * tables for the runs, the extras, the batter's temperament and the pressure. {@link Approach} is what shifts them.
 *
 * @param dismissalShift how this category's dismissals differ from the men's
 */
record BallOdds(int ballsPerWicket, RunOdds runOdds, Temperament temperament, ExtraOdds extraOdds,
                PressureOdds pressureOdds, DismissalMix.Shift dismissalShift) {
    /**
     * The batting rating minus the bowling rating in an average match-up (the best bowlers do most of the bowling,
     * so it's a little negative). The odds below are tuned to average cricket, so a match-up with this edge
     * gets them unchanged; this value was picked to keep the simulated averages where they were before skill counted.
     */
    static final int NEUTRAL_EDGE = -3;

    // The wicket odds are for a chance: a catch or stumping can still go down (see Fielding), so they're a little
    // shorter than the dismissals they lead to, to keep averages where they were before chances were missed.
    // P(wicket) 1/57; P(runs) 1/4, of which P(6) 2/118, P(4) 30/118, P(3) 2/118, P(2) 20/118, P(1) 64/118
    private static final BallOdds TEST = new BallOdds(57, new RunOdds(4, 118, 2, 32, 34, 54), new Temperament(0.855, 1.05),
            new ExtraOdds(0.004, 0.006, 0.003, 0.006), new PressureOdds(8, 60));
    // P(wicket) 1/34; P(runs) 1/2, of which P(6) 5/150, P(4) 25/150, P(3) 3/150, P(2) 22/150, P(1) 95/150
    // The boundary split is lower than it was before bowlers' overs were capped: with weaker bowlers sent down the
    // overs the best two used to bowl, the old one gave well over 300 an innings, with too many of them in boundaries.
    private static final BallOdds FIFTY_OVER = new BallOdds(34, new RunOdds(2, 150, 5, 30, 33, 55), new Temperament(0.77, 1.05),
            new ExtraOdds(0.025, 0.004, 0.002, 0.012), new PressureOdds(4, 36));
    // P(wicket) 1/18; P(runs) 1/2, of which P(6) 8/80, P(4) 17/80, P(3) 2/80, P(2) 11/80, P(1) 42/80
    // The wicket odds were 1/16 before the powerplay counted. Openers attacking it, and the catches its field brings,
    // took a wicket every 16 balls or so, too few for a T20, so the base odds were lengthened to 1/17 to make up for
    // them. They're 1/18 now, as the rated squads were back to a wicket every 16.5 to 17 balls, bowlers' variations
    // having taken a third of a ball off with every ball landed.
    private static final BallOdds TWENTY_OVER = new BallOdds(18, new RunOdds(2, 80, 8, 25, 27, 38), new Temperament(0.66, 1.11),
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
            new Temperament(0.855, 1.05), new ExtraOdds(0.004, 0.006, 0.003, 0.006), new PressureOdds(8, 60),
            new DismissalMix.Shift(1.3, 1.2, 0.5, 1));
    // P(wicket) 1/32; P(runs) 1/2.3, of which P(6) 3/300, P(4) 54/300, P(3) 7/300, P(2) 50/300, P(1) 186/300
    private static final BallOdds WOMEN_FIFTY_OVER = new BallOdds(32, new RunOdds(2.3, 300, 3, 57, 64, 114),
            new Temperament(0.77, 1.05), new ExtraOdds(0.025, 0.004, 0.002, 0.012), new PressureOdds(4, 36),
            new DismissalMix.Shift(1.3, 1.1, 2, 2.5));
    // P(wicket) 1/17; P(runs) 1/1.93, of which P(6) 4/160, P(4) 34/160, P(3) 4/160, P(2) 24/160, P(1) 94/160. A
    // little more bowled than the 50-over shift, as too many T20 wickets were catches against the domestic 50%.
    private static final BallOdds WOMEN_TWENTY_OVER = new BallOdds(17, new RunOdds(1.93, 160, 4, 38, 42, 66),
            new Temperament(0.66, 1.11), new ExtraOdds(0.035, 0.005, 0.002, 0.012), new PressureOdds(3, 18),
            new DismissalMix.Shift(1.45, 1.1, 2, 2.5));

    private BallOdds(int ballsPerWicket, RunOdds runOdds, Temperament temperament, ExtraOdds extraOdds,
                     PressureOdds pressureOdds) {
        this(ballsPerWicket, runOdds, temperament, extraOdds, pressureOdds, DismissalMix.Shift.NONE);
    }

    /**
     * @return the men's odds for the format, as every match had before women's cricket was played
     */
    static BallOdds of(MatchType matchType) {
        return switch (matchType.tempo()) {
            case LONG -> TEST;
            case ONE_DAY -> FIFTY_OVER;
            case TWENTY20 -> TWENTY_OVER;
        };
    }

    /**
     * @return the odds for the format in the category's game. The men's are {@link #of(MatchType)}'s, whatever else
     * changes, so a men's ball draws exactly as it did before women's cricket was played
     */
    static BallOdds of(MatchType matchType, Category category) {
        return switch (category) {
            case MEN -> of(matchType);
            case WOMEN -> switch (matchType.tempo()) {
                case LONG -> WOMEN_FOUR_DAY;
                case ONE_DAY -> WOMEN_FIFTY_OVER;
                case TWENTY20 -> WOMEN_TWENTY_OVER;
            };
        };
    }

    /**
     * @return the mix of the ways a wicket falls in this game, from the men's mix for the ball. The men's is the
     * same mix, so that no rounding can change which dismissal a seeded roll gives
     */
    DismissalMix dismissals(DismissalMix mix) {
        return dismissalShift == DismissalMix.Shift.NONE ? mix : mix.shifted(dismissalShift);
    }

    /**
     * The delivery that {@link ExtraOdds#extra} decided was an extra. Nobody is out off one: run outs and stumpings off
     * wides and no-balls are rare enough to leave out. Off a no-ball the batter plays a shot as usual, at the usual odds;
     * the other extras' runs are drawn here, mostly singles with the odd boundary.
     *
     * @param edge     the batter's scoring edge, for the runs off a no-ball
     * @param approach how the batter is playing, for the runs off a no-ball
     */
    BallResult extraBall(RandomGenerator random, Extra extra, Player batter, double edge, Approach approach) {
        return extraBall(random, extra, batter, edge, approach, 1);
    }

    /**
     * Like {@link #extraBall(RandomGenerator, Extra, Player, double, Approach)}, with the batter's
     * {@link Running#running running} for the runs off a no-ball.
     */
    BallResult extraBall(RandomGenerator random, Extra extra, Player batter, double edge, Approach approach,
                         double running) {
        int runs = switch (extra) {
            case NO_BALL -> 1 + runOdds.runs(random, edge, approach, running);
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
}
