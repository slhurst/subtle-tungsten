package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.SplittableRandom;

/**
 * Gives a career's batter a preference for where they bat (see {@link BattingPreference} and
 * {@code docs/batting-roles.md}). Like the finer attributes, it's derived from the player's id and ratings, from a
 * generator of its own, so the world draws exactly what it drew before preferences existed.
 * <p>
 * Only those picked to bat, whose batting traits are their own ({@link BattingAttributes#rated()}), have one: a
 * bowler bats in the lower order wherever they'd like to. The role leans on how they bat, so that a batter who
 * defends well and plays seam tends to open and one who hits hard tends to finish, but the leaning is no more than
 * the spread of the draw, so a few play against type. Nobody picked to bat prefers a place below the middle order's, which
 * ends at seven: those below are for the bowlers.
 */
public final class BattingPreferences {

    /**
     * The rating points of noise each role's fit is drawn with, about as much as a batter's traits lean one way or
     * another, so that their traits decide the role more often than not but not always.
     */
    static final double NOISE = 5;

    /**
     * The rating points a keeper's or an all-rounder's fit for the middle order is raised by, as they usually
     * bat there, with the top places left to the specialist batters.
     */
    static final double MIDDLE_FOR_ALL_ROUNDERS = 6;

    /** The mean and spread of a preference's strength, out of {@link BattingPreference#MOST}. */
    static final double STRENGTH = 50;
    static final double STRENGTH_SPREAD = 25;

    /** Mixes a player's id into the seed of their preference, so it's unrelated to anything else drawn of theirs. */
    private static final long SALT = 0xD1B54A32D192ED03L;

    private BattingPreferences() {
    }

    /**
     * @param id the player's id in the career, which seeds what's derived
     * @return the preference of a player with these ratings: {@link BattingPreference#NONE} for one not picked to bat
     */
    public static BattingPreference of(int id, Player player) {
        BattingAttributes batting = player.battingAttributes();
        if (!batting.rated()) {
            return BattingPreference.NONE;
        }
        SplittableRandom random = new SplittableRandom(id * SALT);
        double[] fit = fits(player);
        BattingRole best = BattingRole.OPENER;
        double bestFit = Double.NEGATIVE_INFINITY;
        for (int role = 0; role < fit.length; role++) {
            double drawn = fit[role] + random.nextGaussian() * NOISE;
            if (drawn > bestFit) {
                best = BattingRole.values()[role];
                bestFit = drawn;
            }
        }
        // Once drawn for the lower order, which nobody may prefer now, and still drawn so that those who didn't are as
        // they were
        random.nextGaussian();
        int strength = (int) Math.clamp(Math.round(STRENGTH + random.nextGaussian() * STRENGTH_SPREAD), 1,
                BattingPreference.MOST);
        return new BattingPreference(best, strength);
    }

    /**
     * Puts right a player of a career saved when a batter could prefer the lower order: they prefer whichever higher
     * role their traits suit best instead, as strongly as before. Anyone else is left as they are.
     *
     * @return the player, preferring no place below the middle order's
     */
    public static Player corrected(Player player) {
        BattingPreference preference = player.preference();
        if (preference.role() != BattingRole.LOWER_ORDER) {
            return player;
        }
        double[] fit = fits(player);
        int best = 0;
        for (int role = 1; role < fit.length; role++) {
            best = fit[role] > fit[best] ? role : best;
        }
        return player.withPreference(new BattingPreference(BattingRole.values()[best], preference.strength()));
    }

    /**
     * @return for each role a batter may prefer, from the openers down, how far the traits it asks for stand above
     * the batter's overall rating
     */
    private static double[] fits(Player player) {
        BattingAttributes batting = player.battingAttributes();
        int overall = batting.overallRating();
        boolean allRounder = player.wicketkeeper() || player.bowlingAttributes().rated();
        return new double[]{
                (batting.defensiveAbility() + batting.seamAbility()) / 2.0 - overall,
                (batting.defensiveAbility() + batting.spinAbility() + batting.composure()) / 3.0 - overall,
                (batting.spinAbility() + batting.aggressiveAbility()) / 2.0 - overall
                        + (allRounder ? MIDDLE_FOR_ALL_ROUNDERS : 0),
        };
    }
}
