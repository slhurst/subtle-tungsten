package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class AppealTest {

    private static final Player BATTER = player("Batter");
    private static final Player PARTNER = player("Partner");
    private static final Player KEEPER = player("Keeper");
    private static final Player BOWLER = player("Bowler");

    private static Player player(String name) {
        return new Player(name, new BattingAttributes(50), new BowlingAttributes(50));
    }

    private static Team team(String name, long id) {
        List<Player> players = IntStream.rangeClosed(1, 11).mapToObj(i -> player(name + i)).toList();
        return new Team(players, name, id);
    }

    private static BallResult lbw(boolean givenOut, boolean out) {
        return new BallResult(0, false, BATTER, null).withNonStriker(PARTNER)
                .withAppeal(Appeal.pending(WicketType.LBW, null, givenOut, out, 50));
    }

    @Test
    void theBallIsAsTheUmpireGaveItUntilReviewed() {
        BallResult given = lbw(true, false);
        assertTrue(given.wicket());
        assertEquals(WicketType.LBW, given.wicketType());
        assertEquals(PARTNER, given.nonStriker());
        assertTrue(given.awaitingReview());
        assertEquals(Appeal.Side.BATTING, given.appeal().reviewer());

        BallResult turnedDown = lbw(false, true);
        assertFalse(turnedDown.wicket());
        assertNull(turnedDown.wicketType());
        assertEquals(Appeal.Side.BOWLING, turnedDown.appeal().reviewer());
    }

    @Test
    void aReviewShowsWhatReallyHappened() {
        BallResult reprieved = lbw(true, false).decideReview(true);
        assertFalse(reprieved.wicket());
        assertEquals(Appeal.Status.OVERTURNED, reprieved.appeal().status());

        BallResult caught = new BallResult(0, false, BATTER, null)
                .withAppeal(Appeal.pending(WicketType.CAUGHT, KEEPER, false, true, 90)).decideReview(true);
        assertTrue(caught.wicket());
        assertEquals(KEEPER, caught.fielder());

        BallResult upheld = lbw(true, true).decideReview(true);
        assertTrue(upheld.wicket());
        assertEquals(Appeal.Status.UPHELD, upheld.appeal().status());
    }

    @Test
    void anErrorStandsIfNotReviewed() {
        BallResult ball = lbw(true, false).decideReview(false);
        assertTrue(ball.wicket());
        assertEquals(Appeal.Status.NOT_REVIEWED, ball.appeal().status());
        assertFalse(ball.awaitingReview());
        assertThrows(IllegalStateException.class, () -> ball.decideReview(true));
        assertThrows(IllegalStateException.class, () -> new BallResult(0, false, BATTER, null).decideReview(true));
    }

    @Test
    void onlySensibleAppealsAreAllowed() {
        assertThrows(IllegalArgumentException.class, () -> Appeal.pending(WicketType.BOWLED, null, true, true, 0));
        assertThrows(IllegalArgumentException.class, () -> Appeal.pending(WicketType.CAUGHT, null, true, true, 0));
        assertThrows(IllegalArgumentException.class, () -> Appeal.pending(WicketType.LBW, KEEPER, true, true, 0));
        assertThrows(IllegalArgumentException.class, () -> Appeal.pending(WicketType.LBW, null, true, true, 101));
        assertThrows(IllegalArgumentException.class, () -> Appeal.pending(WicketType.LBW, null, true, true, -1));
        assertThrows(IllegalArgumentException.class,
                () -> new Appeal(WicketType.LBW, null, true, false, 0, Appeal.Status.UPHELD));
        assertThrows(IllegalArgumentException.class,
                () -> new Appeal(WicketType.LBW, null, true, true, 0, Appeal.Status.OVERTURNED));
        Appeal appeal = Appeal.pending(WicketType.LBW, null, true, true, 0);
        assertThrows(IllegalArgumentException.class,
                () -> new BallResult(1, true, BATTER, WicketType.LBW, null, null, null, false, null, appeal));
        assertThrows(IllegalArgumentException.class,
                () -> new BallResult(0, false, BATTER, null, null, null, null, false, null, appeal));
    }

    @Test
    void theOverWaitsForItsLastBall() {
        PartOver partOver = new PartOver(BOWLER, ImmutableList.of(lbw(true, false)), null, PARTNER);
        assertTrue(partOver.awaitingReview());

        PartOver reprieved = partOver.decideReview(true);
        assertEquals(BATTER, reprieved.striker());
        assertFalse(reprieved.needsBatter());
        assertTrue(partOver.decideReview(false).needsBatter());

        PartOver turnedDown = new PartOver(BOWLER, ImmutableList.of(lbw(false, true)), BATTER, PARTNER);
        assertNull(turnedDown.decideReview(true).striker());
        assertEquals(BATTER, turnedDown.decideReview(false).striker());

        PartOver none = PartOver.start(BOWLER, BATTER, PARTNER);
        assertFalse(none.awaitingReview());
        assertThrows(IllegalStateException.class, () -> none.decideReview(true));
    }

    @Test
    void onlyReviewsThatFindTheUmpireRightAreUsedUp() {
        Team batting = team("Bat", 1);
        Team bowling = team("Bowl", 2);
        Innings innings = InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).overs(1).inProgress().build();
        assertEquals(2, innings.reviewsLeft(Appeal.Side.BATTING));
        BallResult dot = new BallResult(0, false, innings.nextStriker(), null);
        BallResult upheld = dot.withAppeal(Appeal.pending(WicketType.LBW, null, false, false, 1)).decideReview(true);
        BallResult overturned = dot.withAppeal(Appeal.pending(WicketType.LBW, null, true, false, 1)).decideReview(true);
        BallResult ignored = dot.withAppeal(Appeal.pending(WicketType.LBW, null, false, false, 1)).decideReview(false);

        innings.addOver(new Over(bowling.players().get(8), ImmutableList.of(upheld, overturned, ignored, dot, dot, dot),
                innings.nextNonStriker(), innings.nextStriker()));
        innings.setPartOver(new PartOver(bowling.players().get(9), ImmutableList.of(upheld, upheld),
                innings.nextStriker(), innings.nextNonStriker()));

        assertEquals(2, innings.reviewsLeft(Appeal.Side.BATTING));
        assertEquals(0, innings.reviewsLeft(Appeal.Side.BOWLING), "never below nothing");
        assertEquals(1, innings.reviewsLeft(Appeal.Side.BOWLING, null));
    }

    @Test
    void aTestAllowsMoreReviews() {
        assertEquals(3, MatchType.TEST.reviewsPerInnings());
        assertEquals(2, MatchType.FIFTY_OVER.reviewsPerInnings());
        assertEquals(2, MatchType.TWENTY_OVER.reviewsPerInnings());
    }
}
