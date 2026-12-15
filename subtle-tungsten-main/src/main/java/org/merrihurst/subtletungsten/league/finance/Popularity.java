package org.merrihurst.subtletungsten.league.finance;

/**
 * How popular a club is, from 0 to 100, with 50 an ordinary following, though results, cup runs and stars keep an
 * established club's nearer {@link #TYPICAL}. It follows results with a lag: quickly on the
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
    /** What winning a division or the cup does for a club's following, beyond the results that won it. */
    static final double HONOUR_LIFT = 6;
    /** What each of a club's stars adds to the following its results deserve, up to {@link #MOST_STARS} of them. */
    static final double STAR_PULL = 3;
    /** The most stars a club's following counts: beyond them, another adds nothing. */
    static final int MOST_STARS = 5;
    /**
     * What a season of the career's week-by-week following adds to the pre-history's beyond the stars: it rises faster
     * than it falls, so a run of wins lifts it more than a run of defeats takes away, and cup ties and honours lift it
     * further, where the pre-history moves each club once a season on its whole season's results. Measured by founding
     * careers and seeing where their clubs' popularity stood a season or two later, which was this much above where it
     * started in every division once the stars were counted. A change to how popularity moves may need it measured
     * again (docs/league.md, "Crowds").
     */
    static final double SETTLING = 7;

    /**
     * Where an established League club's popularity sits: results, cup runs and stars keep most clubs well above an
     * ordinary 50.
     */
    public static final double TYPICAL = 75;

    /**
     * The crowd a club of {@link #TYPICAL} popularity draws against an ordinary following's, which is what it drew when
     * the factor was in proportion to popularity. Anchoring the factor there kept a typical club's crowds, sponsors and
     * so the League's money where they were when the factor was made steeper.
     */
    static final double TYPICAL_FACTOR = 1.3;

    /**
     * How steeply a crowd follows popularity: the factor grows by e^SPREAD for every 50 points, so it doubles in about 20.
     * Tuned against the economy report, where it took the County Championship's spread of income between its richest and
     * poorest thirds from 1.9 times to 2.3.
     */
    static final double SPREAD = 1.75;

    public Popularity {
        if (!(score >= 0 && score <= 100)) {
            throw new IllegalArgumentException("Popularity is out of 100, not " + score);
        }
    }

    /**
     * Exponential rather than in proportion, so that the clubs whose results have made them popular draw crowds well
     * beyond the rest of their division, while an unloved club still has a following.
     *
     * @return the multiplier on a club's crowd, from 0.1 at no popularity to 3.1 at the most, and 1.3 for a typical
     * established club
     */
    public double factor() {
        return TYPICAL_FACTOR * Math.exp(SPREAD * (score - TYPICAL) / 50);
    }

    /**
     * Moves a week towards the popularity that the club's recent results deserve.
     *
     * @param recentWinRate the share of recent matches won, counting a draw or a tie as half, from 0 to 1
     * @param cupRounds     the cup ties won this season
     * @param stars         the players who would stand out a division higher
     */
    public Popularity weekly(double recentWinRate, int cupRounds, int stars) {
        double target = clamp(50 + (recentWinRate - 0.5) * 50 + cupRounds * 3 + starPull(stars));
        double rate = target > score ? RISE : FALL;
        return new Popularity(score + (target - score) * rate);
    }

    /**
     * A following that has come from results alone, as the pre-history's does, with what the club's stars and a
     * season's ups and downs add to it, which is where a season or two of {@link #weekly} would take it.
     */
    public Popularity established(int stars) {
        return new Popularity(clamp(score + SETTLING + starPull(stars)));
    }

    private static double starPull(int stars) {
        return Math.min(stars, MOST_STARS) * STAR_PULL;
    }

    public Popularity promoted() {
        return new Popularity(clamp(score + PROMOTION_LIFT));
    }

    /**
     * @return the popularity after winning a division or the cup
     */
    public Popularity honoured() {
        return new Popularity(clamp(score + HONOUR_LIFT));
    }

    public Popularity relegated() {
        return new Popularity(clamp(score - RELEGATION_DROP));
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0, 100);
    }
}
