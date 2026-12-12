package org.merrihurst.subtletungsten.league.board;

import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What boards want of managers, and what they make of what they get. Confidence runs from 0 to 100.
 */
public final class Board {
    public static final int START_CONFIDENCE = 60;
    public static final int SACKING_CONFIDENCE = 20;
    /** No manager is sacked on results before this many league matches. */
    public static final int GRACE_MATCHES = 8;

    private Board() {
    }

    /**
     * Sets every club's targets: to finish where its wage bill ranks in its division, to go as far in the cup as that
     * suggests, and to keep wages within what it can afford.
     */
    public static List<SeasonTargets> setTargets(List<ClubOutlook> clubs) {
        Map<Division, List<ClubOutlook>> divisions = clubs.stream().collect(Collectors.groupingBy(ClubOutlook::division,
                () -> new EnumMap<>(Division.class), Collectors.toList()));
        return divisions.values().stream().flatMap(division -> {
            List<ClubOutlook> ranked = division.stream()
                    .sorted(Comparator.comparingLong(ClubOutlook::wageBill).reversed()
                            .thenComparingInt(ClubOutlook::clubId))
                    .toList();
            return ranked.stream().map(club -> {
                int finish = ranked.indexOf(club) + 1;
                return new SeasonTargets(club.clubId(), finish, cupTarget(club.division(), finish, ranked.size()),
                        wageBudget(club));
            });
        }).toList();
    }

    private static int cupTarget(Division division, int finish, int clubs) {
        // The rounds the tiers enter in: the National League in the second qualifying round, then up the divisions
        int entry = switch (division) {
            case ONE -> 5;
            case TWO -> 4;
            case THREE, FOUR -> 3;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 2;
        };
        int further = finish <= clubs / 3 ? 2 : finish <= clubs * 2 / 3 ? 1 : 0;
        return entry + further;
    }

    private static long wageBudget(ClubOutlook club) {
        // Even the poorest board pays for a roster at half the going rate
        long floor = PlayerValuation.averageWage(club.division()) * MarketRules.MIN_ROSTER / 2;
        if (club.expectedIncome() <= 0) {
            return Math.max(floor, club.wageBill() * 21 / 20);
        }
        // Savings are spent slowly, but debts are paid off faster
        long fromBalance = club.balance() / (club.balance() < 0 ? 2 : 4);
        return Math.max(floor, club.expectedIncome() * 13 / 20 + fromBalance);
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
        double change = 0;
        if (progress.played() > 0) {
            double places = (targets.targetFinish() - progress.position()) / (double) progress.clubsInDivision();
            change += places * 4 * Math.min(1, progress.played() / (double) GRACE_MATCHES);
            change += Math.clamp((progress.crowdRatio() - 1) * 3, -1, 1);
        }
        if (progress.balance() < 0) {
            change -= 2;
        }
        if (progress.wageBill() > targets.wageBudget()) {
            change -= 1;
        }
        // A side doing what was asked of it slowly wins the board round
        if (change >= 0) {
            change += 0.5;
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
        return clamp(confidence + (round >= targets.cupRound() ? 5 : -6));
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
