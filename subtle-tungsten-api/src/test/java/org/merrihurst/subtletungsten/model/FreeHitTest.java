package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FreeHitTest {

    private static final Player BATTER = Players.player("A");
    private static final BallResult NO_BALL = BallResult.extra(Extra.NO_BALL, 1, BATTER);
    private static final BallResult WIDE = BallResult.extra(Extra.WIDE, 1, BATTER);
    private static final BallResult DOT = new BallResult(0, false, BATTER, null);
    private static final BallResult LEG_BYE = BallResult.extra(Extra.LEG_BYE, 1, BATTER);

    @Test
    void theBallAfterANoBallIsAFreeHit() {
        assertTrue(FreeHit.isNext(MatchType.TWENTY_OVER, List.of(DOT, NO_BALL)));
        assertTrue(FreeHit.isNext(MatchType.FIFTY_OVER, List.of(NO_BALL)));
    }

    @Test
    void aFreeHitLastsThroughWidesAndNoBalls() {
        assertTrue(FreeHit.isNext(MatchType.TWENTY_OVER, List.of(NO_BALL, WIDE, WIDE)));
        assertTrue(FreeHit.isNext(MatchType.TWENTY_OVER, List.of(NO_BALL, NO_BALL)));
    }

    @Test
    void aLegalBallEndsTheFreeHit() {
        assertFalse(FreeHit.isNext(MatchType.TWENTY_OVER, List.of(NO_BALL, DOT)));
        assertFalse(FreeHit.isNext(MatchType.TWENTY_OVER, List.of(NO_BALL, LEG_BYE)));
    }

    @Test
    void noFreeHitWithoutANoBall() {
        assertFalse(FreeHit.isNext(MatchType.TWENTY_OVER, List.of()));
        assertFalse(FreeHit.isNext(MatchType.TWENTY_OVER, List.of(WIDE)));
    }

    @Test
    void multiDayCricketHasNoFreeHits() {
        assertFalse(FreeHit.isNext(MatchType.TEST, List.of(NO_BALL)));
        assertFalse(FreeHit.isNext(MatchType.FOUR_DAY, List.of(NO_BALL)));
    }
}
