package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * A line of a cricketer's career figures: some set of matches added up.
 *
 * @param bestRuns the runs conceded in the best figures, or {@code null} if there's no wicket or they're from before
 *                 it was kept
 */
public record CricketLine(int matches, int innings, int dismissals, int runs, int ballsFaced, int highScore,
                         int ballsBowled, int runsConceded, int wickets, int bestWickets, int catches, int stumpings,
                         Integer bestRuns) implements CareerLine {
    public static final CricketLine NONE = new CricketLine(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public CricketLine(int matches, int innings, int dismissals, int runs, int ballsFaced, int highScore,
                      int ballsBowled, int runsConceded, int wickets, int bestWickets, int catches, int stumpings) {
        this(matches, innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets,
                bestWickets, catches, stumpings, null);
    }

    public static CricketLine of(PlayerPerformance performance) {
        CricketFigures p = CricketFigures.of(performance);
        return new CricketLine(1, p.innings(), p.dismissals(), p.runs(), p.ballsFaced(), p.highScore(), p.ballsBowled(),
                p.runsConceded(), p.wickets(), p.bestWickets(), p.catches(), p.stumpings(),
                p.bestRuns());
    }

    /**
     * @return the line as cricket's, which an empty one from the core ({@link CareerLine#NONE}) is as none
     * @throws IllegalArgumentException if it's another sport's
     */
    public static CricketLine of(CareerLine line) {
        if (line instanceof CricketLine cricket) {
            return cricket;
        }
        if (line.matches() == 0) {
            return NONE;
        }
        throw new IllegalArgumentException("Not a cricketer's figures: " + line);
    }

    @Override
    public CricketLine plus(CareerLine other) {
        return plus(of(other));
    }

    public CricketLine plus(CricketLine other) {
        return new CricketLine(matches + other.matches, innings + other.innings, dismissals + other.dismissals,
                runs + other.runs, ballsFaced + other.ballsFaced, Math.max(highScore, other.highScore),
                ballsBowled + other.ballsBowled, runsConceded + other.runsConceded, wickets + other.wickets,
                Math.max(bestWickets, other.bestWickets), catches + other.catches, stumpings + other.stumpings,
                betterBowling(other).bestRuns);
    }

    /**
     * @return whichever of this line and the other has the better best figures: more wickets, then fewer runs, with
     * figures whose runs are known ahead of those whose aren't
     */
    private CricketLine betterBowling(CricketLine other) {
        if (bestWickets != other.bestWickets) {
            return bestWickets > other.bestWickets ? this : other;
        }
        if (bestRuns == null || other.bestRuns == null) {
            return bestRuns == null ? other : this;
        }
        return bestRuns <= other.bestRuns ? this : other;
    }

    /**
     * @return the best figures as wickets for runs, the wickets alone if the runs weren't kept, or a dash without a
     * wicket
     */
    public String bestFigures() {
        if (bestWickets == 0) {
            return "-";
        }
        return bestRuns == null ? String.valueOf(bestWickets) : bestWickets + "/" + bestRuns;
    }

    /**
     * @return runs for each time out, or {@code null} if never out
     */
    public Double battingAverage() {
        return dismissals == 0 ? null : (double) runs / dismissals;
    }

    /**
     * @return runs per hundred balls faced, or {@code null} if none were faced
     */
    public Double strikeRate() {
        return ballsFaced == 0 ? null : 100.0 * runs / ballsFaced;
    }

    /**
     * @return runs conceded for each wicket, or {@code null} without a wicket
     */
    public Double bowlingAverage() {
        return wickets == 0 ? null : (double) runsConceded / wickets;
    }

    /**
     * @return runs conceded per six balls, or {@code null} if none were bowled
     */
    public Double economy() {
        return ballsBowled == 0 ? null : 6.0 * runsConceded / ballsBowled;
    }
}
