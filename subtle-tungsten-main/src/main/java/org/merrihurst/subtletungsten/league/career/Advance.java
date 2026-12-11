package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;

/**
 * What Continue did.
 *
 * @param career   the career as it now stands
 * @param decision why it stopped
 * @param played   the fixtures it played, with every player's figures, for the store's history
 */
public record Advance(Career career, Decision decision, List<Result> played) {

    /**
     * A fixture played, and when.
     */
    public record Result(int season, int week, FixtureResult result) {
    }

    public Advance {
        played = List.copyOf(played);
    }
}
