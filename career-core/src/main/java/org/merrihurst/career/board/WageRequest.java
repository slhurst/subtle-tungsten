package org.merrihurst.career.board;

import org.merrihurst.career.market.TransferWindow;

/**
 * A manager asking their board for a bigger wage budget. A board that believes in its manager, and has money in the
 * bank, pays for more wages and expects a better finish for them. It will do so once in each half of a season, the
 * second starting when the mid-season window opens.
 */
public final class WageRequest {
    /** The confidence below which a board won't hear of it. */
    static final int LEAST_CONFIDENCE = 40;
    /**
     * A board commits no more than this fraction of the bank balance, as one over it, to a year's extra wages, and keeps
     * no more of a raise into the next season than it would grant then ({@link Board#keepingRaise}).
     */
    static final int BALANCE_DIVISOR = 2;
    /** A rise smaller than this fraction of the budget, as one over it, isn't worth making. */
    private static final int LEAST_RISE_DIVISOR = 50;

    private WageRequest() {
    }

    /**
     * @param targets the targets afterwards, changed if it's {@code granted}
     * @param refusal why not, if it isn't
     */
    public record Answer(boolean granted, SeasonTargets targets, String refusal) {
    }

    /**
     * @param balance the bank balance
     * @param week    the week of the season, 0 before it starts
     */
    public static Answer ask(SeasonTargets targets, int confidence, long balance, boolean embargoed, int week) {
        int half = week < TransferWindow.MID_SEASON_OPENS ? 1 : 2;
        if (targets.raisedIn() >= half) {
            return refused(targets, half == 1 ? "They've already raised it: ask again when the mid-season window opens"
                    : "They've already raised it, and won't again this season");
        }
        if (confidence < LEAST_CONFIDENCE) {
            return refused(targets, "They won't spend more until they're happier with your work");
        }
        if (embargoed || balance < 0) {
            return refused(targets, "The club owes money, so there'll be no more for wages");
        }
        int percent = confidence >= 75 ? 15 : confidence >= 60 ? 10 : 5;
        long rise = Math.min(targets.wageBudget() * percent / 100, balance / BALANCE_DIVISOR) / 100 * 100;
        if (rise <= 0 || rise < targets.wageBudget() / LEAST_RISE_DIVISOR) {
            return refused(targets, "There isn't enough in the bank to pay for more wages");
        }
        return new Answer(true, new SeasonTargets(targets.clubId(), Math.max(1, targets.targetFinish() - 1),
                targets.cupRound(), targets.wageBudget() + rise, half), null);
    }

    private static Answer refused(SeasonTargets targets, String why) {
        return new Answer(false, targets, why);
    }
}
