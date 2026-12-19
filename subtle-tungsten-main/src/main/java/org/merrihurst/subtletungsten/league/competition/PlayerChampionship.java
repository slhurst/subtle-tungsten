package org.merrihurst.subtletungsten.league.competition;

import java.util.Optional;

import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

/**
 * A championship of players kept from the same events as the division's table of clubs, as a motorsport keeps its
 * drivers' beside its constructors'. A sport whose players have no standing of their own, as cricket's don't, keeps
 * none ({@link #NONE}), and then nothing is worked out or drawn for one.
 */
public interface PlayerChampionship {

    /**
     * No championship of players.
     */
    PlayerChampionship NONE = _ -> Optional.empty();

    /**
     * @return the players' order in the event, from the result's performances, or none if the event doesn't count
     */
    Optional<Classification> classify(FixtureResult result);

    /**
     * @return what each player takes from an event's classification of players
     */
    default PointsRule points() {
        throw new UnsupportedOperationException("No championship of players is kept");
    }

    /**
     * @return whether the sport keeps one at all: every championship but {@link #NONE} itself, which is the one way to
     * keep none, so a championship that keeps one must give its {@link #points}
     */
    default boolean kept() {
        return this != NONE;
    }
}
