package org.merrihurst.subtletungsten.league.board;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * How well a manager is thought of, from 0 to 100: it grows with promotions, trophies and over-achievement, and decides
 * who'll take them on.
 */
public final class Reputation {
    /** Where a career starts for someone nobody has heard of. */
    public static final int UNKNOWN = 10;

    /** The most a season's player awards add to their manager's reputation. */
    private static final int MOST_FOR_AWARDS = 2;

    private Reputation() {
    }

    /**
     * @return the reputation of someone already managing in the division
     */
    public static int of(Division division) {
        return switch (division.level()) {
            case 1 -> 70;
            case 2 -> 55;
            case 3 -> 45;
            case 4 -> 35;
            default -> 20;
        };
    }

    /**
     * @return the reputation a club in the division looks for; anyone may manage in the National League
     */
    public static int wantedBy(Division division) {
        return switch (division.level()) {
            case 1 -> 60;
            case 2 -> 48;
            case 3 -> 38;
            case 4 -> 28;
            default -> 0;
        };
    }

    /**
     * @return what a reputation is called
     */
    public static String label(int reputation) {
        return reputation < 15 ? "Unknown" : reputation < 30 ? "Journeyman" : reputation < 45 ? "Respected"
                : reputation < 60 ? "Well regarded" : reputation < 75 ? "Highly rated" : "Legend";
    }

    /**
     * @return how likely a club in the division is to give a manager of this reputation the job
     */
    public static String chance(int reputation, Division division) {
        int percent = Math.clamp((reputation - wantedBy(division) + 10) * 5L, 0, 100);
        return percent == 100 ? "Certain" : percent >= 60 ? "Good" : percent >= 25 ? "Slim"
                : percent > 0 ? "Very slim" : "Hopeless";
    }

    public static int afterSeason(int reputation, SeasonTargets targets, SeasonOutcome outcome) {
        int change = Math.clamp(targets.targetFinish() - outcome.finalPosition(), -4, 4);
        if (outcome.champions()) {
            change += 12;
        }
        if (outcome.cupWinner()) {
            change += 10;
        }
        if (outcome.promoted()) {
            change += 8;
        }
        if (outcome.relegated()) {
            change -= 10;
        }
        change += Math.min(MOST_FOR_AWARDS, outcome.awards());
        return clamp(reputation + change);
    }

    public static int afterSacking(int reputation) {
        return clamp(reputation - 10);
    }

    public static int afterResigning(int reputation) {
        return clamp(reputation - 3);
    }

    private static int clamp(int reputation) {
        return Math.clamp(reputation, 0, 100);
    }
}
