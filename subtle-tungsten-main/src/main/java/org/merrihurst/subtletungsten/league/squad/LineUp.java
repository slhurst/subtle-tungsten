package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A sport's rule for whom a club fields from its roster, as the computer's selectors pick. The career decides who is
 * fit, free and under contract (the {@link Candidate}s); only the sport knows what a side must have in it, such as
 * cricket's keeper and bowlers (see {@code docs/sports-framework.md}).
 */
public interface LineUp {

    /**
     * Picks without drawing anything, so that the same roster always gives the same side.
     *
     * @param roster the club's players, with their condition and whether they're free on the day
     * @throws IllegalStateException if the roster can't make a side the sport allows
     */
    Selection select(List<Candidate> roster, Fixture fixture);

    /**
     * @return how many players a side fields, each of them different, which a side the user picks must have
     */
    int size();

    /**
     * @return what the user is told of a side they picked with the wrong number of players, or one of them twice
     */
    default String wrongSize() {
        return "A side is " + size() + " different players";
    }

    /**
     * @param players the club's candidates, by player id, each of the selection's among them
     * @return why the sport wouldn't field a side the user picked, such as cricket's XI without a keeper, if it
     * wouldn't; the career has already checked that each is fit and free
     */
    default Optional<String> refusal(Selection selection, Map<Integer, Candidate> players) {
        return Optional.empty();
    }
}
