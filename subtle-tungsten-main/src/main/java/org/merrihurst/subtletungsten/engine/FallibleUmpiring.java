package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * An umpire who is sometimes wrong.
 */
final class FallibleUmpiring implements Umpiring {
    /**
     * The chance that a batter really out LBW or caught behind is given not out. Elite umpires get a little over nine
     * decisions in ten right.
     */
    static final double OUT_MISSED = 0.1;

    /**
     * How many appeals are rightly turned down for each batter wrongly given out. They're what makes reviewing a
     * not out a gamble.
     */
    static final int TURNED_DOWN_PER_WRONG_OUT = 8;

    /**
     * How much likelier the home side's captain is to be given not out when out, as an umpire is a little slower to
     * raise the finger against the player the crowd has come to see lead their side. It's small and fixed, so it never
     * decides a match by itself: about one of their appeals in thirty.
     */
    static final double HOME_REPRIEVE = 0.03;

    /**
     * How many times as often as any other batter the home side's captain is wrongly given out.
     */
    static final double HOME_WRONG_OUT = 0.7;

    /**
     * How many draws make up the {@linkplain Appeal#doubt() doubt} about a decision. A wrong one takes the highest and
     * a right one the lowest, so the two overlap, but a side sure of itself is usually right.
     */
    private static final int DOUBT_DRAWS = 3;

    private final Supplier<RandomGenerator> random;

    FallibleUmpiring(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * The chance that a dot ball is wrongly given out. It's set so that about as many batters are wrongly given out as
     * wrongly reprieved, which keeps innings totals where they were before there were umpiring errors. The shorter the
     * format, the more wickets and the fewer dot balls, so the higher it is. After changing it, compare the totals and
     * balls per wicket that {@code InningsSimulatorRunner} reports with those for a perfect umpire.
     */
    static double wrongOut(MatchType matchType) {
        return switch (matchType) {
            case TEST, FOUR_DAY -> 0.0007;
            case FIFTY_OVER -> 0.0015;
            case TWENTY_OVER -> 0.0035;
        };
    }

    @Override
    public BallResult umpire(BallResult ball, Team bowlingTeam, MatchType matchType) {
        return umpire(ball, bowlingTeam, matchType, false);
    }

    /**
     * Draws as many numbers for the home captain as for any other batter, so leaning only changes how they're read.
     */
    @Override
    public BallResult umpire(BallResult ball, Team bowlingTeam, MatchType matchType, boolean homeCaptain) {
        if (bowlingTeam == null) {
            return ball;
        }
        Player keeper = bowlingTeam.wicketkeeper();
        if (ball.wicket()) {
            boolean behind = ball.wicketType() == WicketType.CAUGHT && keeper != null && keeper.equals(ball.fielder());
            if (!behind && ball.wicketType() != WicketType.LBW) {
                return ball;
            }
            RandomGenerator random = this.random.get();
            boolean givenOut = random.nextDouble() >= OUT_MISSED + (homeCaptain ? HOME_REPRIEVE : 0);
            return ball.withAppeal(Appeal.pending(ball.wicketType(), behind ? keeper : null, givenOut, true,
                    doubt(random, !givenOut)));
        }
        // Only a ball nothing came of could have been given the other way
        if (ball.runs() != 0 || ball.extra() != null || ball.missed() != null) {
            return ball;
        }
        RandomGenerator random = this.random.get();
        double draw = random.nextDouble();
        double wrongOut = wrongOut(matchType);
        if (draw >= wrongOut * (1 + TURNED_DOWN_PER_WRONG_OUT)) {
            return ball;
        }
        boolean givenOut = draw < (homeCaptain ? wrongOut * HOME_WRONG_OUT : wrongOut);
        boolean behind = keeper != null && random.nextBoolean();
        return ball.withAppeal(Appeal.pending(behind ? WicketType.CAUGHT : WicketType.LBW, behind ? keeper : null,
                givenOut, false, doubt(random, givenOut)));
    }

    private static int doubt(RandomGenerator random, boolean wrong) {
        int doubt = random.nextInt(101);
        for (int i = 1; i < DOUBT_DRAWS; i++) {
            int next = random.nextInt(101);
            doubt = wrong ? Math.max(doubt, next) : Math.min(doubt, next);
        }
        return doubt;
    }
}
