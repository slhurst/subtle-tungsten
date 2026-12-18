package org.merrihurst.subtletungsten.league.event;

import java.util.List;

import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.PlayedFixture;

/**
 * Plays the events of a career that the user doesn't play themselves, which is all a career's weekly loop needs of a
 * sport. Cricket's is {@code FixtureSimulator}, and the tests stand in a quicker one so that a season takes seconds.
 * <p>
 * It still takes and gives cricket's two-sided fixture, as the event isn't yet anything more general (see
 * {@code docs/sports-framework.md}). An implementation keeps nothing from one event to the next, so that any number
 * can be played at once, and each event is seeded by its own setup.
 */
public interface EventPlayer {

    /**
     * @return what came of the event
     */
    PlayedFixture play(FixtureSetup setup);

    /**
     * Plays events that don't depend on each other, in any order or at once.
     *
     * @return what came of each, in the order given
     */
    default List<PlayedFixture> playAll(List<FixtureSetup> setups) {
        return setups.stream().map(this::play).toList();
    }
}
