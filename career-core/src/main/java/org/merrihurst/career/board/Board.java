package org.merrihurst.career.board;

import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.market.SquadSizes;
import org.merrihurst.career.model.Division;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * What boards want of managers, and what they make of what they get. Confidence runs from 0 to 100.
 */
public final class Board {
    public static final int START_CONFIDENCE = 60;
    /**
     * The confidence an average board sacks below. Each board's own is within {@link #PATIENCE_SPREAD} of it (see
     * {@link #sackingConfidence}), and the sack rate this and the weekly review aim for is about one manager in eight
     * a season, the computer's and the user's alike.
     */
    public static final int SACKING_CONFIDENCE = 20;
    /** How many places short of its target a club can finish without the board minding. */
    static final int MARGIN_PLACES = 2;
    /** How far a board's patience can be from the average, in points of confidence. */
    static final int PATIENCE_SPREAD = 6;
    /** No manager is sacked on results before this many league matches. */
    public static final int GRACE_MATCHES = 8;

    private Board() {
    }

    /**
     * What this board will put up with: some are quicker to lose patience than others, so that boards don't all
     * reach the same verdict in the same week. It's drawn from a generator of the board's own (the club and manager),
     * so it's steady for as long as they work together, and it uses nothing from the calendar's streams.
     *
     * @return the confidence below which this board sacks
     */
    public static int sackingConfidence(int clubId, int managerId) {
        return SACKING_CONFIDENCE - PATIENCE_SPREAD + boardGenerator(clubId, managerId).nextInt(2 * PATIENCE_SPREAD + 1);
    }

    /**
     * @return how much this board feels a bad week, from 0.75 to 1.25 times the usual
     */
    static double temper(int clubId, int managerId) {
        RandomGenerator random = boardGenerator(clubId, managerId);
        random.nextInt();
        return 0.75 + random.nextDouble() / 2;
    }

    private static RandomGenerator boardGenerator(int clubId, int managerId) {
        return new SplittableRandom(0x9E3779B97F4A7C15L * (clubId + 1) + 0xC2B2AE3D27D4EB4FL * (managerId + 7));
    }

    /**
     * Sets every club's targets: to finish where its wage bill ranks in its division, to go as far in the cup as that
     * suggests, and to keep wages within what it can afford.
     *
     * @param squads how big the sport's squads are, the least of which even the poorest board pays for
     */
    public static List<SeasonTargets> setTargets(List<ClubOutlook> clubs, SquadSizes squads) {
        Map<Division, List<ClubOutlook>> divisions = clubs.stream().collect(Collectors.groupingBy(ClubOutlook::division,
                () -> new TreeMap<>(), Collectors.toList()));
        return divisions.values().stream().flatMap(division -> {
            List<ClubOutlook> ranked = division.stream()
                    .sorted(Comparator.comparingLong(ClubOutlook::wageBill).reversed()
                            .thenComparingInt(ClubOutlook::clubId))
                    .toList();
            return ranked.stream().map(club -> {
                int finish = ranked.indexOf(club) + 1;
                return new SeasonTargets(club.clubId(), finish, cupTarget(club.division(), finish, ranked.size()),
                        wageBudget(club, squads));
            });
        }).toList();
    }

    /**
     * A budget the board raised last season stands as the least it allows this season, since the wages it agreed to
     * are still being paid: the manager who asked for them shouldn't find the board marking them down for it. It
     * keeps no more of it than it would grant now, the fresh budget and half the bank balance (as {@link WageRequest}
     * does), so a club that has spent its savings or fallen into debt doesn't go on paying wages it can't afford.
     * Only a manager's request raises a budget, so a computer club's is always worked out afresh.
     *
     * @param last      the club's targets for the season just ended, if its board set any
     * @param balance   what the club has in the bank now
     * @param embargoed whether the club is barred from spending
     */
    public static SeasonTargets keepingRaise(SeasonTargets fresh, Optional<SeasonTargets> last, long balance,
                                             boolean embargoed) {
        if (embargoed) {
            return fresh;
        }
        long affordable = fresh.wageBudget() + Math.max(0, balance) / WageRequest.BALANCE_DIVISOR;
        return last.filter(t -> t.raisedIn() > 0)
                .map(t -> Math.min(t.wageBudget(), affordable))
                .filter(kept -> kept > fresh.wageBudget())
                .map(kept -> new SeasonTargets(fresh.clubId(), fresh.targetFinish(), fresh.cupRound(), kept))
                .orElse(fresh);
    }

    /**
     * The user's board doesn't cut the wage budget of a club whose books are forecast to be in credit when the coming
     * winter is over: a manager who has kept the club solvent shouldn't find they may pay less than last season. Any
     * credit at all is enough, so the budget only rises while the books stay in credit, however its income falls; it
     * comes down once the forecast does, as the wages the user agrees to are theirs to keep within it.
     *
     * @param last   the club's targets for the season just ended, if its board set any
     * @param spring the balance the club's books forecast after the winter, with its wages as they are
     */
    public static SeasonTargets notCut(SeasonTargets fresh, Optional<SeasonTargets> last, long spring) {
        return last.filter(t -> spring > 0 && t.wageBudget() > fresh.wageBudget())
                .map(t -> new SeasonTargets(fresh.clubId(), fresh.targetFinish(), fresh.cupRound(), t.wageBudget()))
                .orElse(fresh);
    }

    private static int cupTarget(Division division, int finish, int clubs) {
        int further = finish <= clubs / 3 ? 2 : finish <= clubs * 2 / 3 ? 1 : 0;
        return entryRound(division) + further;
    }

    /**
     * @return the round a division's clubs enter the cup in: the National League in the second qualifying round, then
     * up the divisions
     */
    private static int entryRound(Division division) {
        return switch (division.level()) {
            case 1 -> 5;
            case 2 -> 4;
            case 3, 4 -> 3;
            default -> 2;
        };
    }

    private static long wageBudget(ClubOutlook club, SquadSizes squads) {
        // Even the poorest board pays for a roster at half the going rate
        long floor = PlayerValuation.averageWage(club.division()) * squads.minimum() / 2;
        if (club.expectedIncome() <= 0) {
            return Math.max(floor, club.wageBill() * 21 / 20);
        }
        // Three quarters of income: computer clubs no longer sign every free agent they can afford (ComputerMarket), so
        // a bigger budget doesn't empty the market, and higher still lets the richest clubs take the titles and bid fees up.
        // Savings are spent slowly, but debts are paid off faster
        long fromBalance = club.balance() / (club.balance() < 0 ? 2 : 4);
        return Math.max(floor, fromIncome(club.expectedIncome()) + fromBalance);
    }

    private static long fromIncome(long income) {
        return income * 3 / 4;
    }

    /**
     * A board told of income it didn't know of when it set its budget, such as a sponsor the user signs after the
     * targets are set, allows the wages it would have for it.
     *
     * @param annual what the club will take in a year besides what the board reckoned on
     */
    public static SeasonTargets withIncome(SeasonTargets targets, long annual) {
        return new SeasonTargets(targets.clubId(), targets.targetFinish(), targets.cupRound(),
                targets.wageBudget() + fromIncome(annual), targets.raisedIn());
    }

    /**
     * The weekly review: results against the target, which count for more as the season goes on, then the bank, the
     * wage bill and the crowds.
     */
    /**
     * @return what the board's confidence amounts to, in words
     */
    public static String mood(int confidence) {
        return confidence >= 60 ? "The board is happy with you."
                : confidence >= 40 ? "The board is watching."
                : confidence >= 20 ? "The board is losing patience." : "Your job is on the line.";
    }

    public static int review(int confidence, SeasonTargets targets, ClubProgress progress) {
        return review(confidence, targets, progress, progress.played(), 1);
    }

    /**
     * @param managed the league matches this manager has taken charge of, so a new manager isn't judged on a season's
     *                results they had no hand in
     * @param temper  how much this board feels a bad week (see {@link #temper})
     */
    public static int review(int confidence, SeasonTargets targets, ClubProgress progress, int managed,
                             double temper) {
        double change = 0;
        if (progress.played() > 0) {
            // A club a place or two short of its target is within what chance does to a season
            int shortfall = targets.targetFinish() - progress.position();
            double places = (shortfall < 0 ? Math.min(0, shortfall + MARGIN_PLACES) : shortfall)
                    / (double) progress.clubsInDivision();
            change += places * 3 * Math.min(1, managed / (double) GRACE_MATCHES);
            change += Math.clamp((progress.crowdRatio() - 0.8) * 2, -0.5, 0.5);
        }
        if (progress.balance() < 0) {
            change -= 1;
        }
        // A wage bill a little over the budget is a niggle, and one far over it is a worry
        double over = progress.wageBill() / (double) Math.max(1, targets.wageBudget()) - 1;
        if (over > 0) {
            change -= Math.min(1, over * 2) * 0.25;
        }
        // A side doing what was asked of it slowly wins the board round
        if (change >= 0) {
            change += 0.5;
        } else {
            change *= temper;
        }
        return clamp(confidence + (int) Math.round(change));
    }

    /**
     * @param round the furthest cup round reached, once the club is out or has won
     */
    public static int cupReview(int confidence, SeasonTargets targets, int round, boolean won) {
        if (won) {
            return clamp(confidence + 15);
        }
        return clamp(confidence + (round >= targets.cupRound() ? 5 : -3));
    }

    public static int seasonReview(int confidence, SeasonTargets targets, SeasonOutcome outcome) {
        int change = 3 * (targets.targetFinish() - outcome.finalPosition()) + 5;
        if (outcome.champions()) {
            change += 20;
        }
        if (outcome.promoted()) {
            change += 20;
        }
        if (outcome.relegated()) {
            change -= 30;
        }
        return clamp(confidence + change);
    }

    private static int clamp(int confidence) {
        return Math.clamp(confidence, 0, 100);
    }
}
