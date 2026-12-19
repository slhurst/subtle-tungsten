package org.merrihurst.subtletungsten.league.cricket;

import java.util.List;

import org.merrihurst.subtletungsten.league.event.PlayedFixture;

/**
 * Plays a cricket fixture whose sides have been picked, which is all {@link CricketEvents} needs to play the week's.
 * Cricket's is {@link FixtureSimulator}, and the tests stand in a quicker one so that a season takes seconds.
 * <p>
 * An implementation keeps nothing from one fixture to the next, so that any number can be played at once, and each
 * fixture is seeded by its own setup.
 */
public interface FixturePlayer {

    /**
     * @return what came of the fixture
     */
    PlayedFixture play(FixtureSetup setup);

    /**
     * Plays fixtures that don't depend on each other, in any order or at once.
     *
     * @return what came of each, in the order given
     */
    default List<PlayedFixture> playAll(List<FixtureSetup> setups) {
        return setups.stream().map(this::play).toList();
    }
}
