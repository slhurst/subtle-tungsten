package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * What a cricketer did in one fixture, as a scorecard counts it.
 *
 * @param innings     how many innings they batted in
 * @param dismissals  how many of those ended with them out
 * @param highScore   the most runs they made in one innings
 * @param ballsBowled legal balls
 * @param bestWickets the most wickets they took in one innings
 * @param bestRuns    the runs they conceded in the innings of those best figures, or {@code null} if they took no
 *                    wicket
 */
public record CricketFigures(int innings, int dismissals, int runs, int ballsFaced, int highScore, int ballsBowled,
                             int runsConceded, int wickets, int bestWickets, int catches, int stumpings,
                             Integer bestRuns) implements PlayerPerformance.Figures {

    /**
     * Figures with no best bowling, as a test or a stand-in for the cricket gives.
     */
    public CricketFigures(int innings, int dismissals, int runs, int ballsFaced, int highScore, int ballsBowled,
                          int runsConceded, int wickets, int bestWickets, int catches, int stumpings) {
        this(innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets, bestWickets, catches,
                stumpings, null);
    }

    /**
     * The cricket figures of a performance in a cricket career, whose every performance has them.
     */
    public static CricketFigures of(PlayerPerformance performance) {
        return (CricketFigures) performance.figures();
    }
}
