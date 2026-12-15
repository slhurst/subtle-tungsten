package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.SplittableRandom;

/**
 * How much a big occasion weighs on a player: a derby, on someone who has been at the club a long time and is the sort
 * to feel it. Players have no temperament of their own in the world, so it's worked out from who they are, the same
 * every time, rather than drawn and saved: a career saved before it counted has it already, and nothing draws from any
 * of the career's generators for it.
 */
public final class Temperament {

    /**
     * The most a derby can weigh on anyone: the fiercest rivalry, on the most loyal and most susceptible player, makes
     * them a fifth more likely to get out (see {@code PlayerMind.nerves}).
     */
    public static final double MOST_NERVES = 0.2;

    /** How much of a derby a player feels on joining a club: everyone knows a derby is a derby. */
    static final double NEWCOMER = 0.25;

    /** How much more each season at the club makes them feel it, so that five make them feel it all. */
    static final double PER_SEASON = 0.15;

    /**
     * How much more a player who came through the club's own academy feels its derbies, as if they'd been there two
     * seasons more.
     */
    static final double HOME_GROWN = 2 * PER_SEASON;

    /** The ages between which a player grows out of nerves, from feeling them most to least. */
    static final int YOUNG = 20;
    static final int SEASONED = 34;

    /** Mixes a player's id into the seed of their own temperament, so neighbouring ids aren't alike. */
    private static final long SALT = 0x5DEECE66DL;

    private Temperament() {
    }

    /**
     * @return from 0 to 1, how much the player feels pressure: half their nature, which is theirs for good, and half
     * their age, as experience steadies a player
     */
    public static double susceptibility(LeaguePlayer player) {
        double nature = nature(player.id());
        double youth = Math.clamp((SEASONED - player.age()) / (double) (SEASONED - YOUNG), 0, 1);
        return (nature + youth) / 2;
    }

    /**
     * @return from 0 to 1, the half of the player's susceptibility that's their nature and never changes. Their
     * composure is derived from it too (see {@code FinerAttributes}), so the player who feels a derby is the one who
     * feels a run of dot balls
     */
    public static double nature(int playerId) {
        return new SplittableRandom(playerId * SALT).nextDouble();
    }

    /**
     * @param seasons how many seasons the player has played for the club, this one included if they have played in it
     * @return from {@value #NEWCOMER} to 1, how much the club's derbies mean to the player
     */
    public static double loyalty(int seasons) {
        return loyalty(seasons, false);
    }

    /**
     * @param homeGrown whether they came through the club's own academy
     * @return as {@link #loyalty(int)}, and more for one of the club's own
     */
    public static double loyalty(int seasons, boolean homeGrown) {
        return Math.min(1, NEWCOMER + PER_SEASON * Math.max(0, seasons) + (homeGrown ? HOME_GROWN : 0));
    }

    /**
     * @param rivalry how strong the clubs' rivalry is, from 0 (none) to 10
     * @return how much the match weighs on the player (see {@code PlayerMind.nerves}): nothing if the clubs aren't
     * rivals
     */
    public static double nerves(int rivalry, double loyalty, double susceptibility) {
        return MOST_NERVES * Math.clamp(rivalry, 0, 10) / 10.0 * loyalty * susceptibility;
    }

    /**
     * @return how many seasons the record has the player playing for the club, in any competition
     */
    public static int seasonsAt(CareerRecord record, int clubId) {
        return (int) record.entries().stream().filter(e -> e.clubId() == clubId && e.season() > 0)
                .mapToInt(CareerRecord.Entry::season).distinct().count();
    }
}
