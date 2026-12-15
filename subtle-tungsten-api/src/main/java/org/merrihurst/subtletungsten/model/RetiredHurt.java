package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * A batter hit by a ball and hurt badly enough to leave the field once it's over. Retiring hurt isn't a dismissal, so
 * no wicket falls, but it leaves the batter's end empty for the next one in.
 *
 * @param injury      how badly they're hurt, which says whether they can come back
 * @param replacement who replaces a concussed batter in the XI for the rest of the match, or {@code null} if nobody
 *                    has yet, or ever will, as the side may have nobody to send on. Only a concussion is replaced
 */
public record RetiredHurt(Injury injury, Player replacement) {

    public RetiredHurt {
        Objects.requireNonNull(injury, "injury");
        if (replacement != null && injury != Injury.CONCUSSION) {
            throw new IllegalArgumentException("Only a concussed batter is replaced");
        }
    }

    public RetiredHurt(Injury injury) {
        this(injury, null);
    }

    public enum Injury {
        /** Bruised, and able to resume their innings once they've had treatment. */
        KNOCK,
        /** Too badly hurt to bat again in the innings, or to bowl again in the match. */
        SERIOUS,
        /**
         * Concussed, so out of the match, and replaced by a like-for-like substitute who may bat and bowl in their
         * place, as the playing conditions allow.
         */
        CONCUSSION;

        /**
         * @return whether the batter may come back later in the innings
         */
        public boolean resumes() {
            return this == KNOCK;
        }
    }

    /**
     * @return whether the batter is concussed and their replacement still has to be chosen
     */
    public boolean awaitingReplacement() {
        return injury == Injury.CONCUSSION && replacement == null;
    }

    public RetiredHurt withReplacement(Player replacement) {
        if (!awaitingReplacement()) {
            throw new IllegalStateException("Nobody is waiting to be replaced");
        }
        return new RetiredHurt(injury, Objects.requireNonNull(replacement, "replacement"));
    }
}
