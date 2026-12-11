package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * A line of career figures: some set of fixtures added up.
 */
public record CareerLine(int matches, int innings, int dismissals, int runs, int ballsFaced, int highScore,
                         int ballsBowled, int runsConceded, int wickets, int bestWickets, int catches, int stumpings) {
    public static final CareerLine NONE = new CareerLine(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static CareerLine of(PlayerPerformance p) {
        return new CareerLine(1, p.innings(), p.dismissals(), p.runs(), p.ballsFaced(), p.highScore(), p.ballsBowled(),
                p.runsConceded(), p.wickets(), p.bestWickets(), p.catches(), p.stumpings());
    }

    public CareerLine plus(CareerLine other) {
        return new CareerLine(matches + other.matches, innings + other.innings, dismissals + other.dismissals,
                runs + other.runs, ballsFaced + other.ballsFaced, Math.max(highScore, other.highScore),
                ballsBowled + other.ballsBowled, runsConceded + other.runsConceded, wickets + other.wickets,
                Math.max(bestWickets, other.bestWickets), catches + other.catches, stumpings + other.stumpings);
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
