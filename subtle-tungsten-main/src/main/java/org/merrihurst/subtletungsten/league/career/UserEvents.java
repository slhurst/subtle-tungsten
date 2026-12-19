package org.merrihurst.subtletungsten.league.career;

import java.util.Optional;

import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * What the user has played of their own fixtures in the app, as whoever moves the career on can see it. The career
 * doesn't know what an event played in the app is, so the sport works out what came of one: cricket's are matches,
 * summed up as the simulator would have played them ({@code OwnMatches}).
 */
@FunctionalInterface
public interface UserEvents {

    /**
     * Nothing played in the app, as for a career no one is playing matches in.
     */
    UserEvents NONE = (_, _, _) -> Optional.empty();

    /**
     * @param own the user's link to the event they're playing for the fixture
     * @return what came of the event, once it's over: empty while it's still being played, or if there's none
     */
    Optional<Ended> ended(Career career, Fixture fixture, OwnFixture own);

    /**
     * An event of the user's that's over.
     */
    interface Ended {

        /**
         * @return whether it ended with no result, so that a cup tie goes to its reserve day
         */
        boolean washedOut();

        /**
         * @return what came of it, as the career keeps a fixture played: worked out only when asked, as it can take a
         * while and isn't always wanted
         */
        PlayedFixture played();
    }
}
