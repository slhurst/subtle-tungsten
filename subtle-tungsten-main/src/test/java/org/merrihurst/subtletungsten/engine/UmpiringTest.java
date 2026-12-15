package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class UmpiringTest {

    private static final List<Player> PLAYERS = IntStream.rangeClosed(1, 11)
            .mapToObj(i -> Players.named("P" + i).keeper(i == 1).build())
            .toList();
    private static final Team TEAM = new Team(PLAYERS, "Field", 1);
    private static final Team KEEPERLESS = new Team(PLAYERS, "Field", 1, null);
    private static final Player KEEPER = PLAYERS.getFirst();
    private static final Player BATTER = Players.player("Batter");

    private static final BallResult DOT = new BallResult(0, false, BATTER, null);
    private static final BallResult LBW = new BallResult(0, true, BATTER, WicketType.LBW);
    private static final BallResult BEHIND = new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(KEEPER);

    private static List<BallResult> umpire(BallResult ball, Team team, int times) {
        Umpiring umpiring = Umpiring.seeded(new SplittableRandom(1));
        List<BallResult> balls = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            balls.add(umpiring.umpire(ball, team, MatchType.TWENTY_OVER));
        }
        return balls;
    }

    @Test
    void aPerfectUmpireChangesNothing() {
        for (BallResult ball : List.of(DOT, LBW, BEHIND)) {
            assertSame(ball, Umpiring.perfect().umpire(ball, TEAM, MatchType.TEST));
        }
    }

    @Test
    void onlyLbwsAndCatchesBehindAndDotBallsCanBeAppealedFor() {
        List<BallResult> others = List.of(
                new BallResult(0, true, BATTER, WicketType.BOWLED),
                new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(PLAYERS.get(3)),
                new BallResult(4, false, BATTER, null),
                BallResult.extra(Extra.BYE, 1, BATTER),
                BallResult.missedChance(BATTER, new MissedChance(WicketType.CAUGHT, KEEPER)));
        for (BallResult ball : others) {
            assertTrue(umpire(ball, TEAM, 2000).stream().allMatch(ball::equals), ball.toString());
        }
        assertSame(DOT, Umpiring.unseeded().umpire(DOT, null, MatchType.TEST));
    }

    @Test
    void aboutOneRealWicketInTenIsGivenNotOut() {
        for (BallResult wicket : List.of(LBW, BEHIND)) {
            List<BallResult> balls = umpire(wicket, TEAM, 10_000);

            assertTrue(balls.stream().allMatch(b -> b.awaitingReview() && b.appeal().out()
                    && b.appeal().type() == wicket.wicketType() && b.wicket() == b.appeal().givenOut()));
            long missed = balls.stream().filter(b -> !b.wicket()).count();
            assertTrue(missed > 900 && missed < 1100, missed + " missed");
        }
    }

    @Test
    void dotBallsDrawAppealsMostOfThemRightlyTurnedDown() {
        List<BallResult> appealed = umpire(DOT, TEAM, 200_000).stream().filter(b -> b.appeal() != null).toList();

        long givenOut = appealed.stream().filter(BallResult::wicket).count();
        // 0.35% of a T20's dot balls, and eight times as many turned down
        assertTrue(givenOut > 600 && givenOut < 800, givenOut + " given out");
        assertTrue(appealed.size() - givenOut > 5300 && appealed.size() - givenOut < 5900);
        assertTrue(appealed.stream().noneMatch(b -> b.appeal().out()));
        assertTrue(appealed.stream().anyMatch(b -> b.appeal().type() == WicketType.LBW));
        assertTrue(appealed.stream().anyMatch(b -> KEEPER.equals(b.appeal().fielder())));
    }

    @Test
    void withoutAKeeperOnlyLbwIsAppealedFor() {
        assertTrue(umpire(DOT, KEEPERLESS, 20_000).stream().filter(b -> b.appeal() != null)
                .allMatch(b -> b.appeal().type() == WicketType.LBW));
        BallResult caught = new BallResult(0, true, BATTER, WicketType.CAUGHT);
        assertTrue(umpire(caught, KEEPERLESS, 10).stream().allMatch(caught::equals));
    }

    @Test
    void doubtRunsHigherWhenTheUmpireIsWrong() {
        List<Appeal> appeals = umpire(LBW, TEAM, 10_000).stream().map(BallResult::appeal).toList();

        double wrong = appeals.stream().filter(a -> !a.givenOut()).mapToInt(Appeal::doubt).average().orElseThrow();
        double right = appeals.stream().filter(Appeal::givenOut).mapToInt(Appeal::doubt).average().orElseThrow();
        assertTrue(wrong > 70 && right < 30, wrong + " against " + right);
        // Wrong decisions are the rare ones, so being sure has to be far likelier about them to be worth acting on
        long sureAndWrong = appeals.stream().filter(a -> !a.givenOut() && a.doubt() >= 75).count();
        long sureAndRight = appeals.stream().filter(a -> a.givenOut() && a.doubt() >= 75).count();
        double wrongOnes = appeals.stream().filter(a -> !a.givenOut()).count();
        assertTrue(sureAndWrong / wrongOnes > 0.5, sureAndWrong + " of " + wrongOnes);
        assertTrue(sureAndRight / (appeals.size() - wrongOnes) < 0.05, sureAndRight + " sure but mistaken");
    }

    @Test
    void theComputerReviewsWhenDoubtfulEnough() {
        assertTrue(ReviewRule.reviews(ReviewRule.DOUBT_TO_REVIEW, 2, false));
        assertFalse(ReviewRule.reviews(ReviewRule.DOUBT_TO_REVIEW - 1, 2, false));
        assertFalse(ReviewRule.reviews(ReviewRule.DOUBT_TO_REVIEW, 1, false));
        assertTrue(ReviewRule.reviews(ReviewRule.DOUBT_TO_RISK_THE_LAST, 1, false));
        assertTrue(ReviewRule.reviews(0, 1, true), "nothing to save it for");
        assertFalse(ReviewRule.reviews(100, 0, true));
    }

    @Test
    void aHomeCaptainIsALittleSlowerToBeGivenOut() {
        Umpiring away = Umpiring.seeded(new SplittableRandom(3));
        Umpiring home = Umpiring.seeded(new SplittableRandom(3));
        int awayMissed = 0;
        int homeMissed = 0;
        for (int i = 0; i < 20_000; i++) {
            awayMissed += away.umpire(LBW, TEAM, MatchType.TEST, false).wicket() ? 0 : 1;
            homeMissed += home.umpire(LBW, TEAM, MatchType.TEST, true).wicket() ? 0 : 1;
        }
        // The same draws, read a little more kindly, so every reprieve of another batter is one of the home captain too
        assertTrue(homeMissed > awayMissed, homeMissed + " against " + awayMissed);
        double extra = (homeMissed - awayMissed) / 20_000.0;
        assertEquals(FallibleUmpiring.HOME_REPRIEVE, extra, 0.005);
    }

    @Test
    void aHomeCaptainIsWronglyGivenOutLessOftenButAppealedAgainstAsOften() {
        Umpiring away = Umpiring.seeded(new SplittableRandom(4));
        Umpiring home = Umpiring.seeded(new SplittableRandom(4));
        int awayAppeals = 0;
        int homeAppeals = 0;
        int awayOut = 0;
        int homeOut = 0;
        for (int i = 0; i < 200_000; i++) {
            BallResult awayBall = away.umpire(DOT, TEAM, MatchType.TWENTY_OVER, false);
            BallResult homeBall = home.umpire(DOT, TEAM, MatchType.TWENTY_OVER, true);
            awayAppeals += awayBall.appeal() == null ? 0 : 1;
            homeAppeals += homeBall.appeal() == null ? 0 : 1;
            awayOut += awayBall.wicket() ? 1 : 0;
            homeOut += homeBall.wicket() ? 1 : 0;
        }
        assertEquals(awayAppeals, homeAppeals);
        assertTrue(homeOut < awayOut, homeOut + " against " + awayOut);
    }

    @Test
    void aPerfectUmpireLeansToNobody() {
        assertSame(LBW, Umpiring.perfect().umpire(LBW, TEAM, MatchType.TEST, true));
    }
}
