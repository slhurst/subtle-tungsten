package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;

import java.util.random.RandomGenerator;

/**
 * The chance of each kind of extra off any delivery, wides and no-balls included, before the bowler's style counts.
 * Limited-overs umpires call wides far more strictly, so there are many more of them there. The rates are set so
 * extras make up about 5% of the runs in each format, as in international cricket. The bye rate is for an average
 * keeper; {@link #byeFactor} scales it for a better or worse one.
 */
record ExtraOdds(double wide, double noBall, double bye, double legBye) {
    /**
     * How far a bowler's accuracy must be from their overall rating to change how often they bowl wides and no-balls
     * by the usual rate: 10 points above means a fifth fewer, and 10 below a fifth more (see {@link #inaccuracy}).
     */
    static final double ACCURACY_POINTS_PER_WAYWARDNESS = 50;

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
        double wideBelow = called == Wide.DRAWN ? wide * wayward : 0;
        double noBallBelow = wideBelow + noBall * wayward;
        double byeBelow = noBallBelow + bye * byeFactor(keeping);
        double legByeBelow = byeBelow + legBye;
        if (draw < wideBelow) {
            return Extra.WIDE;
        } else if (draw < noBallBelow) {
            return Extra.NO_BALL;
        } else if (draw < byeBelow) {
            return Extra.BYE;
        } else if (draw < legByeBelow) {
            return Extra.LEG_BYE;
        }
        return null;
    }
}
