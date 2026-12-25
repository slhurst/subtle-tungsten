package org.merrihurst.career.squad;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;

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
     * Picks without drawing anything, so that the same roster always gives the same side. A sport that lets a side play
     * short gives one of fewer than {@link #size} when no more can play, and one of fewer than {@link #fewest} means
     * the club can't play at all.
     *
     * @param roster the club's players, with their condition and whether they're free on the day
     * @throws IllegalStateException if the roster can't make a side the sport allows
     */
    Selection select(List<Candidate> roster, Fixture fixture);

    /**
     * @return the rule as the career's season has it: itself, unless the sport's governing body changes whom a side may
     * field between seasons, as cricket's may its limit of overseas players ({@code docs/rule-changes.md})
     */
    default LineUp forSeason(Career career) {
        return this;
    }

    /**
     * @return how many players a side fields, each of them different, which a side the user picks must have
     */
    int size();

    /**
     * @return the fewest players a side may play with when its club has no more who can; the whole side unless the sport
     * says otherwise
     */
    default int fewest() {
        return size();
    }

    /**
     * @return whether a player the selectors put in the specialist's place is only standing in, as none of the club's
     * own can play. The user chooses who does that for their side
     */
    default boolean standsIn(Candidate specialist) {
        return false;
    }

    /**
     * @return what the user is told of a side they picked with the wrong number of players, or one of them twice
     */
    default String wrongSize() {
        return "A side is " + size() + " different players";
    }

    /**
     * @param players those of the club's candidates who can play, by player id, each of the selection's among them, so
     *                that a sport can let somebody stand in for a specialist the club is without
     * @return why the sport wouldn't field a side the user picked, such as cricket's XI without a keeper, if it
     * wouldn't; the career has already checked that each is fit and free
     */
    default Optional<String> refusal(Selection selection, Map<Integer, Candidate> players) {
        return Optional.empty();
    }

    /**
     * @param players the club's candidates, by player id, each of the selection's among them
     * @return who the computer's selectors would have captain the selection's XI, or {@code null} if the sport names
     * no captain or nobody would
     */
    default Integer selectorsCaptain(Selection selection, Map<Integer, Candidate> players) {
        return null;
    }

    /**
     * @return the fewest players a squad named for an event has, the side and those who travel with it; the side
     * alone unless the sport says otherwise
     */
    default int squadMinimum() {
        return size();
    }

    /**
     * @return the most players a squad named for an event has
     */
    default int squadMaximum() {
        return squadMinimum();
    }

    /**
     * Everyone a club could pick from for an event, as the event would find them: with their condition and whether
     * they're free on the day. It's what the user picks their side from, so a sport whose user picks nobody needn't
     * say, and has none.
     *
     * @param career the career as it stands
     * @param clubs  its clubs
     * @param book   its market, which says who is under contract where
     */
    default List<Candidate> candidates(Career career, Clubs clubs, MarketBook book, int clubId, Fixture fixture) {
        return List.of();
    }
}
