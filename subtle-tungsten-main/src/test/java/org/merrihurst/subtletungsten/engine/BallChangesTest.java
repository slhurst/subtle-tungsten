package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class BallChangesTest {

    private static final Player BATTER = Players.player("Batter");
    private static final Player PARTNER = Players.player("Partner");

    private static Over over(String bowler, int runsOffEachBall) {
        List<BallResult> balls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            balls.add(new BallResult(runsOffEachBall, false, BATTER, null));
        }
        return new Over(Players.player(bowler), ImmutableList.copyOf(balls), BATTER, PARTNER);
    }

    /**
     * @return an over of dot balls that, bowled as over {@code index} of the innings, ends with a change of ball that
     * passes {@code wanted}, or with none if {@code wanted} is {@code null}
     */
    private static Over overWith(int index, MatchType type, Predicate<BallChanges.Change> wanted) {
        for (int n = 0; ; n++) {
            Over over = over("Bowler " + n, 0);
            BallChanges.Change change = BallChanges.after(over, index, type);
            if (wanted == null ? change == null : change != null && wanted.test(change)) {
                return over;
            }
        }
    }

    /**
     * @return {@code count} overs, none of which changes the ball
     */
    private static List<Over> unchanged(int count, MatchType type) {
        List<Over> overs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            overs.add(overWith(i, type, null));
        }
        return overs;
    }

    @Test
    void theSameOverAlwaysChangesTheBallAlike() {
        for (int i = 0; i < 500; i++) {
            assertEquals(BallChanges.after(over("Bowler " + i, i % 3), i, MatchType.TEST),
                    BallChanges.after(over("Bowler " + i, i % 3), i, MatchType.TEST));
        }
    }

    @Test
    void aRedBallGoesOutOfShapeMoreOftenThanAWhiteOne() {
        int overs = 40_000;
        int red = 0;
        int white = 0;
        for (int i = 0; i < overs; i++) {
            Over over = over("Bowler " + i, i % 3);
            BallChanges.Change redChange = BallChanges.after(over, i % 100, MatchType.TEST);
            red += redChange == null ? 0 : 1;
            white += BallChanges.after(over, i % 100, MatchType.TWENTY_OVER) == null ? 0 : 1;
            if (redChange != null) {
                assertEquals(BallChanges.Cause.OUT_OF_SHAPE, redChange.cause());
            }
        }
        assertEquals(BallChanges.RED_OUT_OF_SHAPE_PER_OVER, red / (double) overs, 0.0015);
        assertEquals(BallChanges.WHITE_OUT_OF_SHAPE_PER_OVER, white / (double) overs, 0.001);
    }

    @Test
    void sixesAreSometimesLost() {
        int overs = 20_000;
        int lost = 0;
        for (int i = 0; i < overs; i++) {
            BallChanges.Change change = BallChanges.after(over("Bowler " + i, 6), i % 20, MatchType.TWENTY_OVER);
            lost += change != null && change.cause() == BallChanges.Cause.LOST ? 1 : 0;
        }
        double sixLost = 1 - Math.pow(1 - BallChanges.LOST_PER_SIX, 6);
        assertEquals(sixLost, lost / (double) overs, 0.006);
    }

    @Test
    void aReplacementPlaysAsMuchOlderOrNewerAsItsChange() {
        for (int i = 0; i < 200; i++) {
            BallChanges.Change change = BallChanges.after(over("Bowler " + i, 0), i, MatchType.TEST);
            if (change != null) {
                assertTrue(Math.abs(change.ageChange()) <= BallChanges.MOST_AGE_CHANGE, change.toString());
            }
        }
        List<Over> overs = unchanged(10, MatchType.TWENTY_OVER);
        assertEquals(10, BallChanges.ageInPlay(MatchType.TWENTY_OVER, overs, 10));
        overs.add(overWith(10, MatchType.TWENTY_OVER, c -> c.ageChange() == 5));
        overs.addAll(unchanged(13, MatchType.TWENTY_OVER).subList(11, 13));
        // Changed after the 11th over, and still in use two overs later
        assertEquals(13 + 5, BallChanges.ageInPlay(MatchType.TWENTY_OVER, overs, 13));
    }

    @Test
    void noReplacementPlaysNewerThanNew() {
        List<Over> overs = new ArrayList<>();
        overs.add(overWith(0, MatchType.TWENTY_OVER, c -> c.ageChange() == -BallChanges.MOST_AGE_CHANGE));
        overs.add(overWith(1, MatchType.TWENTY_OVER, null));
        // Changed when it was an over old, so the replacement plays as new, and has bowled an over since
        assertEquals(1, BallChanges.ageInPlay(MatchType.TWENTY_OVER, overs, 2));
    }

    @Test
    void aFiftyOverChangeOnlyChangesTheBallAtItsEnd() {
        List<Over> overs = unchanged(3, MatchType.FIFTY_OVER);
        overs.add(overWith(3, MatchType.FIFTY_OVER, c -> c.ageChange() == 4));
        // The fifth over is bowled from the end of the first, third and so on, whose ball is unchanged
        assertEquals(2, BallChanges.ageInPlay(MatchType.FIFTY_OVER, overs, 2));
        overs.add(overWith(4, MatchType.FIFTY_OVER, null));
        assertEquals(2 + 4, BallChanges.ageInPlay(MatchType.FIFTY_OVER, overs, 2));
    }

    @Test
    void aNewBallLeavesTheOldOnesChangesBehind() {
        List<Over> overs = new ArrayList<>();
        overs.add(overWith(0, MatchType.TEST, c -> c.ageChange() == 6));
        overs.addAll(unchanged(4, MatchType.TEST).subList(1, 4));
        assertEquals(4 + 6, BallChanges.ageInPlay(MatchType.TEST, overs, 4));
        // A new ball taken after the second over
        assertEquals(2, BallChanges.ageInPlay(MatchType.TEST, overs, 2));
    }

    @Test
    void aCaptainsBallOlderThanTheInningsCountsWhatTheInningsHasDoneToIt() {
        List<Over> overs = List.of(overWith(0, MatchType.TEST, c -> c.ageChange() == -BallChanges.MOST_AGE_CHANGE));
        assertEquals(90 - BallChanges.MOST_AGE_CHANGE, BallChanges.ageInPlay(MatchType.TEST, overs, 90));
    }

    @Test
    void followingAnInningsOverByOverAgesTheBallAsReadingItWhole() {
        Random random = new Random(3);
        for (MatchType type : MatchType.values()) {
            BallChanges.Following following = new BallChanges.Following();
            // Two innings one after the other, the second as long as the first, as the follower must start again
            for (int innings = 0; innings < 2; innings++) {
                List<Over> overs = new ArrayList<>();
                for (int i = 0; i < 200; i++) {
                    // Sixes enough for some balls to be lost
                    overs.add(over("Bowler " + random.nextInt(6), random.nextInt(3) == 0 ? 6 : random.nextInt(3)));
                    int age = 1 + random.nextInt(overs.size() + 10);
                    assertEquals(BallChanges.ageInPlay(type, overs, age), following.ageInPlay(type, overs, age),
                            type + " innings " + innings + " after " + overs.size() + " overs");
                }
            }
        }
    }
}
