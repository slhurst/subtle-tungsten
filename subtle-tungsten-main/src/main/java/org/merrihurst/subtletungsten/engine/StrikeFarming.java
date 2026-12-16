package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.Farming;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;

import java.util.OptionalInt;

/**
 * The rulebook for when a batter farms the strike: a set batter with a tailender at the other end turns down singles
 * on the first four balls of an over, so as not to leave the tailender on strike, and looks for one off the fifth or
 * sixth, which would keep them on strike for the next over or expose the tailender to a single ball. Looking for one
 * only makes a single likelier, so neither is certain. It draws no random numbers, so it answers the same way when
 * asked again.
 * <p>
 * Only a batter with traits of their own ({@link BattingAttributes#rated}) farms, so one nobody has rated plays
 * exactly as before farming counted. And nobody turns down a run within a boundary of winning, when every run counts.
 */
public final class StrikeFarming {

    /**
     * How many balls a batter has faced to count as set: {@code Temperament.BALLS_TO_GET_SET}, which is private to the
     * calculators' package, and which {@code BallOddsTest} checks this against.
     */
    public static final int SET_BALLS = 30;

    /** The best batting rating at which a partner counts as a tailender. */
    static final int TAILENDER_RATING = 45;

    /** How many rating points better than the tailender a batter has to be to think the strike is theirs to keep. */
    static final int GAP = 25;

    /** The legal balls of an over on which singles are turned down: the first four. */
    static final int REFUSING_BALLS = 4;

    /** How few runs a side needs to win for every run to count, so that none is turned down: a boundary's worth. */
    static final int EVERY_RUN_COUNTS = 6;

    private StrikeFarming() {
    }

    /**
     * @param striker     the batter on strike
     * @param ballsFaced  how many balls the striker has faced this innings
     * @param partner     the batter at the other end, or {@code null} if there's none to count
     * @param legalBalls  the legal balls already bowled in the over
     * @param runsNeeded  the runs the batting side still needs to win, if it's chasing
     */
    public static Farming decide(BattingAttributes striker, int ballsFaced, BattingAttributes partner, int legalBalls,
                                 OptionalInt runsNeeded) {
        if (partner == null || !striker.rated() || ballsFaced < SET_BALLS
                || partner.overallRating() > TAILENDER_RATING
                || striker.overallRating() - partner.overallRating() < GAP
                || (runsNeeded.isPresent() && runsNeeded.getAsInt() <= EVERY_RUN_COUNTS)) {
            return Farming.NONE;
        }
        return legalBalls < REFUSING_BALLS ? Farming.REFUSE_SINGLES : Farming.LOOK_FOR_ONE;
    }
}
