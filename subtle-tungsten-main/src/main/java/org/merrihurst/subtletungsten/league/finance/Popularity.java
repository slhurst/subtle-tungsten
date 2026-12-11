package org.merrihurst.subtletungsten.league.finance;

/**
 * How popular a club is, from 0 to 100, with 50 an ordinary following. It follows results with a lag: quickly on the
 * way up and slowly on the way down, so a relegated club keeps its crowd for a while.
 *
 * @param score the popularity, out of 100
 */
public record Popularity(double score) {
    public static final Popularity ORDINARY = new Popularity(50);

    static final double RISE = 0.1;
    static final double FALL = 0.04;
    static final double PROMOTION_LIFT = 10;
    static final double RELEGATION_DROP = 4;

    public Popularity {
        if (!(score >= 0 && score <= 100)) {
            throw new IllegalArgumentException("Popularity is out of 100, not " + score);
        }
    }

    /**
     * @return the multiplier on a club's ordinary crowd, 1 for an ordinary following
     */
    public double factor() {
        return 0.4 + 1.2 * score / 100;
    }

    /**
     * Moves a week towards the popularity that the club's recent results deserve.
     *
     * @param recentWinRate the share of recent matches won, counting a draw or a tie as half, from 0 to 1
     * @param cupRounds     the cup ties won this season
     * @param stars         the players who would stand out a division higher
     */
    public Popularity weekly(double recentWinRate, int cupRounds, int stars) {
        double target = clamp(50 + (recentWinRate - 0.5) * 50 + cupRounds * 3 + Math.min(stars, 5) * 3);
        double rate = target > score ? RISE : FALL;
        return new Popularity(score + (target - score) * rate);
    }

    public Popularity promoted() {
        return new Popularity(clamp(score + PROMOTION_LIFT));
    }

    public Popularity relegated() {
        return new Popularity(clamp(score - RELEGATION_DROP));
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0, 100);
    }
}
