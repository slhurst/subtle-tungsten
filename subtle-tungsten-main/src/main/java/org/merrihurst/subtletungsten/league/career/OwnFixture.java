package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;

/**
 * What the user has decided about one of their club's fixtures. It's kept until the week it belongs to has been played.
 *
 * @param matchId   the {@code Match} the user plays it in, or {@link #SIMULATED} to have it played for them
 * @param homeXi    the home side's XI as picked when the match was made, so the result can be read from the finished
 *                  match, which has only names. Empty if it's simulated
 * @param result    what came of the match once it was over, otherwise {@code null}
 */
public record OwnFixture(long fixtureId, long matchId, List<Integer> homeXi, int homeKeeper, List<Integer> awayXi,
                         int awayKeeper, FixtureResult result) {

    public static final long SIMULATED = 0;

    public OwnFixture {
        homeXi = List.copyOf(homeXi);
        awayXi = List.copyOf(awayXi);
    }

    public static OwnFixture simulated(long fixtureId) {
        return new OwnFixture(fixtureId, SIMULATED, List.of(), 0, List.of(), 0, null);
    }

    public boolean isSimulated() {
        return matchId == SIMULATED;
    }

    public OwnFixture withResult(FixtureResult newResult) {
        return new OwnFixture(fixtureId, matchId, homeXi, homeKeeper, awayXi, awayKeeper, newResult);
    }
}
