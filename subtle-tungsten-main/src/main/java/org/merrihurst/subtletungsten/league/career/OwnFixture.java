package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Set;

/**
 * What the user has decided about one of their club's fixtures. It's kept until the week it belongs to has been played.
 *
 * @param matchId   the {@code Match} the user plays it in, or {@link #SIMULATED} to have it played for them
 * @param homeXi    the home side's XI as picked when the match was made, so the result can be read from the finished
 *                  match, which has only names. Empty if it's simulated
 * @param result    what came of the match once it was over, otherwise {@code null}
 * @param injured   the ids of the players the match injured, as {@code PlayedFixture.injured}. A career saved before
 *                  they were kept reads as none
 * @param washedOutDays for a cup tie the user played and rain washed out, so that it goes to the reserve day, the days
 *                  the first attempt was played on. {@code null} for any other fixture
 */
public record OwnFixture(long fixtureId, long matchId, List<Integer> homeXi, int homeKeeper, List<Integer> awayXi,
                         int awayKeeper, FixtureResult result, Set<Integer> injured, Integer washedOutDays) {

    public static final long SIMULATED = 0;

    /**
     * The match id of a washed-out cup tie whose reserve day hasn't been started.
     */
    public static final long AWAITING_RESERVE_DAY = -1;

    public OwnFixture {
        homeXi = List.copyOf(homeXi);
        awayXi = List.copyOf(awayXi);
        injured = injured == null ? Set.of() : Set.copyOf(injured);
    }

    /**
     * A fixture nobody has been injured in, yet.
     */
    public OwnFixture(long fixtureId, long matchId, List<Integer> homeXi, int homeKeeper, List<Integer> awayXi,
                      int awayKeeper, FixtureResult result) {
        this(fixtureId, matchId, homeXi, homeKeeper, awayXi, awayKeeper, result, Set.of(), null);
    }

    public static OwnFixture simulated(long fixtureId) {
        return new OwnFixture(fixtureId, SIMULATED, List.of(), 0, List.of(), 0, null);
    }

    public boolean awaitsReserveDay() {
        return matchId == AWAITING_RESERVE_DAY;
    }

    /**
     * @param days the days the washed-out attempt was played on
     * @param hurt the ids of the players it injured
     * @return this fixture, waiting to be played again
     */
    public OwnFixture washedOut(int days, Set<Integer> hurt) {
        return new OwnFixture(fixtureId, AWAITING_RESERVE_DAY, homeXi, homeKeeper, awayXi, awayKeeper, null, hurt, days);
    }

    /**
     * @return this fixture, played in the match with another id, as one brought in from a file is
     */
    OwnFixture inMatch(long id) {
        return new OwnFixture(fixtureId, id, homeXi, homeKeeper, awayXi, awayKeeper, result, injured, washedOutDays);
    }

    public boolean isSimulated() {
        return matchId == SIMULATED;
    }

    public OwnFixture withResult(FixtureResult newResult) {
        return withResult(newResult, Set.of());
    }

    /**
     * @param hurt the ids of the players the match injured
     */
    public OwnFixture withResult(FixtureResult newResult, Set<Integer> hurt) {
        return new OwnFixture(fixtureId, matchId, homeXi, homeKeeper, awayXi, awayKeeper, newResult, hurt,
                washedOutDays);
    }
}
