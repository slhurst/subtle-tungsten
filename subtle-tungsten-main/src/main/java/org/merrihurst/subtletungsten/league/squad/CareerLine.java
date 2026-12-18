package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * A line of career figures: some set of fixtures added up.
 *
 * @param bestRuns the runs conceded in the best figures, or {@code null} if there's no wicket or they're from before
 *                 it was kept
 */
public record CareerLine(int matches, int innings, int dismissals, int runs, int ballsFaced, int highScore,
                         int ballsBowled, int runsConceded, int wickets, int bestWickets, int catches, int stumpings,
                         Integer bestRuns) {
    public static final CareerLine NONE = new CareerLine(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public CareerLine(int matches, int innings, int dismissals, int runs, int ballsFaced, int highScore,
                      int ballsBowled, int runsConceded, int wickets, int bestWickets, int catches, int stumpings) {
        this(matches, innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets,
                bestWickets, catches, stumpings, null);
    }

    public static CareerLine of(PlayerPerformance performance) {
        CricketFigures p = CricketFigures.of(performance);
        return new CareerLine(1, p.innings(), p.dismissals(), p.runs(), p.ballsFaced(), p.highScore(), p.ballsBowled(),
                p.runsConceded(), p.wickets(), p.bestWickets(), p.catches(), p.stumpings(),
                p.bestRuns());
    }

    public CareerLine plus(CareerLine other) {
        return new CareerLine(matches + other.matches, innings + other.innings, dismissals + other.dismissals,
                runs + other.runs, ballsFaced + other.ballsFaced, Math.max(highScore, other.highScore),
                ballsBowled + other.ballsBowled, runsConceded + other.runsConceded, wickets + other.wickets,
                Math.max(bestWickets, other.bestWickets), catches + other.catches, stumpings + other.stumpings,
                betterBowling(other).bestRuns);
    }

    /**
     * @return whichever of this line and the other has the better best figures: more wickets, then fewer runs, with
     * figures whose runs are known ahead of those whose aren't
     */
    private CareerLine betterBowling(CareerLine other) {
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
