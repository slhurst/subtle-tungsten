package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Locale;

/**
 * The toss before the first innings, which decides who chooses whether to bat or bowl first.
 *
 * @param landed       which way up the coin came down
 * @param winner       the side that won the toss
 * @param battingFirst the side the winner chose to bat first, or {@code null} if the user won and will choose by
 *                     starting the first innings
 */
public record Toss(Coin landed, Team winner, Team battingFirst) {

    /**
     * @return who won the toss, and what they chose if they have, e.g. {@code England won the toss and chose to bat}
     */
    public String summary() {
        String won = winner.name() + " won the toss";
        if (battingFirst == null) {
            return won;
        }
        return won + " and chose to " + (battingFirst.equals(winner) ? "bat" : "bowl");
    }

    public enum Coin {
        HEADS, TAILS;

        /**
         * @return the side's name as people say it, e.g. {@code heads}
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
