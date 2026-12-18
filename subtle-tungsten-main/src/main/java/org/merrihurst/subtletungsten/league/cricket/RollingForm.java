package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * How a fixture's innings and spells move a player's form. Each is judged against what someone of that rating would be
 * expected to do in that format, so a tail-ender's twenty counts for more than an opener's.
 */
final class RollingForm {
    /** The share of the old form that survives a fixture the player did something in. */
    static final double KEPT_PER_FIXTURE = 0.85;

    /** Rating points that an innings, or a spell, far above or below expectation moves form. */
    static final double SWING = 3;

    /** Balls bowled at which a spell counts in full: a shorter one says less. */
    private static final int FULL_SPELL = 60;

    private RollingForm() {
    }

    static double after(double form, Player player, CompetitionFormat format, PlayerPerformance played) {
        CricketFigures performance = CricketFigures.of(played);
        boolean batted = performance.innings() > 0;
        boolean bowled = performance.ballsBowled() > 0;
        if (!batted && !bowled) {
            return form;
        }
        double moved = form * KEPT_PER_FIXTURE;
        if (batted) {
            moved += SWING * batting(player, format, performance);
        }
        if (bowled) {
            moved += SWING * bowling(player, format, performance);
        }
        return Math.clamp(moved, -PlayerCondition.FORM_LIMIT, PlayerCondition.FORM_LIMIT);
    }

    /**
     * @return from -1 for nothing to 1 for twice what was expected or better, summed over the innings
     */
    private static double batting(Player player, CompetitionFormat format, CricketFigures performance) {
        double scale = switch (format) {
            case FOUR_DAY -> 1;
            case ONE_DAY -> 0.9;
            case T20 -> 0.6;
        };
        double perInnings = scale * (10 + Math.max(0, player.battingAttributes().overallRating() - 30) * 0.6);
        double expected = perInnings * performance.innings();
        double score = Math.clamp((performance.runs() - expected) / expected, -1, 1);
        // Not out for a few says nothing against anyone
        return performance.dismissals() == 0 ? Math.max(0, score) : score * performance.innings();
    }

    /**
     * Wickets against what a bowler of this rating takes in that many balls, and runs against the format's rate.
     */
    private static double bowling(Player player, CompetitionFormat format, CricketFigures performance) {
        double strikeRate;
        double runsPerBall;
        switch (format) {
            case FOUR_DAY -> {
                strikeRate = 60;
                runsPerBall = 0.55;
            }
            case ONE_DAY -> {
                strikeRate = 38;
                runsPerBall = 0.9;
            }
            default -> {
                strikeRate = 22;
                runsPerBall = 1.3;
            }
        }
        int balls = performance.ballsBowled();
        double worse = 1 - Math.clamp((player.bowlingAttributes().overallRating() - 60) / 100.0, -0.4, 0.4);
        double wickets = performance.wickets() - balls / (strikeRate * worse);
        double runs = (balls * runsPerBall * worse - performance.runsConceded()) / (balls * runsPerBall);
        double weight = Math.min(1, balls / (double) FULL_SPELL);
        return weight * Math.clamp(wickets / 2 + runs, -1, 1);
    }
}
