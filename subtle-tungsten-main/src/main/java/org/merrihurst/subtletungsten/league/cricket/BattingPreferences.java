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
 * the spread of the draw, so a few play against type.
 */
public final class BattingPreferences {

    /**
     * The rating points of noise each role's fit is drawn with, about as much as a batter's traits lean one way or
     * another, so that their traits decide the role more often than not but not always.
     */
    static final double NOISE = 5;

    /**
     * The rating points a keeper's or an all-rounder's fit for the middle and lower order is raised by, as they
     * usually bat there, with the top places left to the specialist batters.
     */
    static final double LOWER_FOR_ALL_ROUNDERS = 6;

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
        int overall = batting.overallRating();
        boolean allRounder = player.wicketkeeper() || player.bowlingAttributes().rated();
        double lower = allRounder ? LOWER_FOR_ALL_ROUNDERS : 0;
        // Each is how far the traits the role asks for stand above the batter's overall rating
        double[] fit = {
                (batting.defensiveAbility() + batting.seamAbility()) / 2.0 - overall,
                (batting.defensiveAbility() + batting.spinAbility() + batting.composure()) / 3.0 - overall,
                (batting.spinAbility() + batting.aggressiveAbility()) / 2.0 - overall + lower,
                (batting.aggressiveAbility() + batting.powerAbility()) / 2.0 - overall + lower,
        };
        BattingRole best = BattingRole.OPENER;
        double bestFit = Double.NEGATIVE_INFINITY;
        for (BattingRole role : BattingRole.values()) {
            double drawn = fit[role.ordinal()] + random.nextGaussian() * NOISE;
            if (drawn > bestFit) {
                best = role;
                bestFit = drawn;
            }
        }
        int strength = (int) Math.clamp(Math.round(STRENGTH + random.nextGaussian() * STRENGTH_SPREAD), 1,
                BattingPreference.MOST);
        return new BattingPreference(best, strength);
    }
}
