package org.merrihurst.career.squad;

import org.merrihurst.career.coaches.Coaching;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.random.RandomGenerator;

/**
 * A sport's rules for how its players change from one season to the next: how they grow and age, and when they give
 * the game up. The career decides who plays where and what a club spends; only the sport knows what a winter does to
 * the attributes its {@link org.merrihurst.career.model.Athlete} holds (see
 * {@code docs/sports-framework.md}).
 */
public interface PlayerModel {

    /**
     * What a player's season and club give them to grow on over the winter.
     *
     * @param appearances the fixtures they played in the season just gone
     * @param captained   those of them in which they captained their side
     * @param facilities  the club's, from 1 to 5, as its facilities' standard
     *                    ({@link org.merrihurst.career.model.Ground#facilities()})
     * @param fullTime    whether they're a professional
     * @param coached     what the club's coaches do
     */
    record Season(int appearances, int captained, int facilities, boolean fullTime, Coaching coached) {

        /**
         * A season with the usual coaching and no captaincy, as a youngster's year in an academy is. Its arguments are
         * in the order of the record's own, less those it fixes.
         *
         * @param appearances the fixtures they played, or their academy year's worth of them
         * @param facilities  the club's, from 1 to 5
         * @param fullTime    whether they're a professional
         */
        public static Season of(int appearances, int facilities, boolean fullTime) {
            return new Season(appearances, 0, facilities, fullTime, Coaching.STANDARD);
        }
    }

    /**
     * @return the appearances a regular makes in a full season, which a year in an academy is measured against
     */
    int fullSeason();

    /**
     * @return the player a year older, with what they can do moved by the season they had
     */
    LeaguePlayer winter(LeaguePlayer player, Season season, RandomGenerator random);

    /**
     * @param seasonsUnsigned how many seasons in a row they've ended without a club, 0 for one who has one
     * @return whether the player gives the game up this winter
     */
    boolean retires(LeaguePlayer player, int seasonsUnsigned, RandomGenerator random);

    /**
     * @return whether the player is past the age at which their body starts to let them down, so that losing ability
     * over a winter is age catching up with them
     */
    boolean pastPeak(LeaguePlayer player);
}
