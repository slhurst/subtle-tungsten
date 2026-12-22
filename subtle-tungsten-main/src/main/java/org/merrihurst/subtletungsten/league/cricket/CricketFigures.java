package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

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
 * @param knocks      each innings they batted in, which the splits of a player's figures are counted from
 *                    ({@code records.Splits}); kept only until the week is played, and none for figures made without
 *                    the cricket
 * @param spells      each innings they bowled in, likewise
 * @param pitch       the sort of pitch the match was played on, likewise, or {@code null} if it isn't known
 */
public record CricketFigures(int innings, int dismissals, int runs, int ballsFaced, int highScore, int ballsBowled,
                             int runsConceded, int wickets, int bestWickets, int catches, int stumpings,
                             Integer bestRuns, List<Knock> knocks, List<Spell> spells, PitchType pitch)
        implements PlayerPerformance.Figures {

    public CricketFigures {
        // An older save, or the history's copy, has none
        knocks = knocks == null ? List.of() : List.copyOf(knocks);
        spells = spells == null ? List.of() : List.copyOf(spells);
    }

    /**
     * One innings a player batted in.
     *
     * @param innings  which innings of the match it was, from 1
     * @param position where they came in, from 1 for the opener who took the first ball, then in the order the
     *                 batters first appeared; a batter who retired and came back keeps their place
     * @param runs     the runs they scored
     * @param balls    the balls they faced
     * @param out      whether it ended with them out
     */
    public record Knock(int innings, int position, int runs, int balls, boolean out) {
    }

    /**
     * What a player bowled in one innings.
     *
     * @param innings which innings of the match it was, from 1
     * @param balls   legal balls
     * @param runs    the runs conceded
     * @param wickets the wickets they were credited with
     */
    public record Spell(int innings, int balls, int runs, int wickets) {
    }

    /**
     * Figures summed up without the innings they came from.
     */
    public CricketFigures(int innings, int dismissals, int runs, int ballsFaced, int highScore, int ballsBowled,
                          int runsConceded, int wickets, int bestWickets, int catches, int stumpings,
                          Integer bestRuns) {
        this(innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets, bestWickets, catches,
                stumpings, bestRuns, List.of(), List.of(), null);
    }

    /**
     * Figures with no best bowling, as a test or a stand-in for the cricket gives.
     */
    public CricketFigures(int innings, int dismissals, int runs, int ballsFaced, int highScore, int ballsBowled,
                          int runsConceded, int wickets, int bestWickets, int catches, int stumpings) {
        this(innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets, bestWickets, catches,
                stumpings, null);
    }

    /**
     * Without the innings they came from, which the splits have taken in by the time a result goes into the history
     * of fixtures, where they'd add to every performance kept for good.
     */
    @Override
    public CricketFigures forHistory() {
        if (knocks.isEmpty() && spells.isEmpty() && pitch == null) {
            return this;
        }
        return new CricketFigures(innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets,
                bestWickets, catches, stumpings, bestRuns);
    }

    /**
     * The cricket figures of a performance in a cricket career, whose every performance has them.
     */
    public static CricketFigures of(PlayerPerformance performance) {
        return (CricketFigures) performance.figures();
    }
}
