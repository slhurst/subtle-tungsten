package org.merrihurst.career;

import org.merrihurst.career.model.FixtureResult;

import java.util.List;
import java.util.Set;

/**
 * What the user has decided about one of their club's fixtures. It's kept until the week it belongs to has been played.
 *
 * @param matchId   the {@code Match} the user plays it in, or {@link #SIMULATED} to have it played for them
 * @param picks     each entrant's side as picked when the match was made, so the result can be read from the finished
 *                  match, which has only names. Empty if it's simulated
 * @param result    what came of the match once it was over, otherwise {@code null}
 * @param injured   the ids of the players the match injured, as {@code PlayedFixture.injured}. A career saved before
 *                  they were kept reads as none
 * @param washedOutDays for a cup tie the user played and rain washed out, so that it goes to the reserve day, the days
 *                  the first attempt was played on. {@code null} for any other fixture
 * @param ready     the ids of the user's players who could have been picked as it was decided, its match made or handed
 *                  over to be played for them: neither injured nor unavailable, and at the club. The dressing room asks
 *                  who was left out long after, when business since may have brought in a player or changed a contract.
 *                  {@code null} if nobody said, as in a career saved before it was kept
 */
public record OwnFixture(long fixtureId, long matchId, List<Pick> picks, FixtureResult result, Set<Integer> injured,
                         Integer washedOutDays, Set<Integer> ready) {

    public static final long SIMULATED = 0;

    /**
     * The match id of a washed-out cup tie whose reserve day hasn't been started.
     */
    public static final long AWAITING_RESERVE_DAY = -1;

    /**
     * One entrant's side, as picked when the match was made.
     *
     * @param players    who played, in the order they were picked
     * @param specialist the player the sport's line-up marks out, as cricket's wicketkeeper, or 0 if it marks out none
     */
    public record Pick(int clubId, List<Integer> players, Integer specialist) {
        public Pick {
            players = List.copyOf(players);
        }
    }

    public OwnFixture {
        picks = List.copyOf(picks);
        injured = injured == null ? Set.of() : Set.copyOf(injured);
        ready = ready == null ? null : Set.copyOf(ready);
    }

    /**
     * A fixture nobody has been injured in, yet.
     */
    public OwnFixture(long fixtureId, long matchId, List<Pick> picks, FixtureResult result) {
        this(fixtureId, matchId, picks, result, Set.of(), null, null);
    }

    /**
     * @return the club's side as it was picked
     * @throws IllegalArgumentException if the club's side wasn't picked, as for a simulated fixture
     */
    public Pick pickOf(int clubId) {
        return picks.stream().filter(p -> p.clubId() == clubId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No side was picked for club " + clubId));
    }

    public static OwnFixture simulated(long fixtureId) {
        return new OwnFixture(fixtureId, SIMULATED, List.of(), null);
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
        return new OwnFixture(fixtureId, AWAITING_RESERVE_DAY, picks, null, hurt, days, ready);
    }

    /**
     * @return this fixture, played in the match with another id, as one brought in from a file is
     */
    public OwnFixture inMatch(long id) {
        return new OwnFixture(fixtureId, id, picks, result, injured, washedOutDays, ready);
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
        return new OwnFixture(fixtureId, matchId, picks, newResult, hurt,
                washedOutDays, ready);
    }

    /**
     * @param players the ids of the user's players who can be picked for it as things stand, or {@code null} if the
     *                sport doesn't say
     */
    public OwnFixture withReady(Set<Integer> players) {
        return new OwnFixture(fixtureId, matchId, picks, result, injured, washedOutDays, players);
    }
}
