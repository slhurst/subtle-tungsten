package org.merrihurst.subtletungsten.league.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.model.league.Difficulty;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptaincyMarketTest {

    private static final CaptaincyAttributes ORDINARY = new CaptaincyAttributes(52, 53);
    private static final CaptaincyAttributes GOOD = new CaptaincyAttributes(85, 80);
    private static final CaptaincyAttributes POOR = new CaptaincyAttributes(30, 40);

    private static LeaguePlayer captaining(LeaguePlayer player, CaptaincyAttributes captaincy) {
        return new LeaguePlayer(player.id(), new Cricketer(Cricketer.player(player).withCaptaincy(captaincy)), player.age(),
                player.nationality(), player.overseas(), player.potential());
    }

    private final LeaguePlayer unrated = MarketWorld.player(1, Role.BATTER, 60, 27, false);

    @Test
    void aGoodCaptainIsWorthMore() {
        LeaguePlayer captain = captaining(unrated, GOOD);
        assertTrue(PlayerValuation.value(captain, CountyPyramid.TWO, 60, 2)
                > PlayerValuation.value(unrated, CountyPyramid.TWO, 60, 2));
        assertTrue(PlayerValuation.wage(captain, CountyPyramid.TWO, 60) > PlayerValuation.wage(unrated, CountyPyramid.TWO, 60));
    }

    @Test
    void aCaptainIsWorthNoMoreThanAFewPoints() {
        LeaguePlayer best = captaining(unrated, new CaptaincyAttributes(100, 100));
        assertEquals(Cricketer.CAPTAINCY_POINTS,
                PlayerValuation.worth(best) - PlayerValuation.ability(best));
    }

    @Test
    void captaincyNobodyWouldPickIsWorthNothing() {
        LeaguePlayer poor = captaining(unrated, POOR);
        assertEquals(PlayerValuation.value(unrated, CountyPyramid.TWO, 60, 2), PlayerValuation.value(poor, CountyPyramid.TWO, 60, 2));
        assertEquals(PlayerValuation.wage(unrated, CountyPyramid.TWO, 60), PlayerValuation.wage(poor, CountyPyramid.TWO, 60));
    }

    @Test
    void anUnratedPlayerIsWorthTheirAbility() {
        assertEquals(PlayerValuation.ability(unrated), PlayerValuation.worth(unrated));
        assertEquals(0, unrated.athlete().captaincyWorth(0));
    }

    @Test
    void anOrdinaryClubJudgesCaptaincyAsItIs() {
        LeaguePlayer captain = captaining(unrated, GOOD);
        assertEquals(0, MarketJudgement.captaincyMisjudged(captain, 3, Difficulty.NORMAL));
        assertEquals(PlayerValuation.worth(captain),
                MarketJudgement.judgedWorth(captain, 3, Difficulty.NORMAL));
        assertEquals(0, MarketJudgement.captaincyMisjudged(captain, 3, Difficulty.HARD));
    }

    @Test
    void anEasyClubMisjudgesCaptaincyByALimitedAmountThatStaysPut() {
        LeaguePlayer captain = captaining(unrated, GOOD);
        boolean wrong = false;
        for (int club = 1; club <= 40; club++) {
            int misjudged = MarketJudgement.captaincyMisjudged(captain, club, Difficulty.EASY);
            assertEquals(misjudged, MarketJudgement.captaincyMisjudged(captain, club, Difficulty.EASY));
            assertTrue(Math.abs(misjudged) <= 2 * MarketJudgement.MISJUDGEMENT);
            wrong |= misjudged != 0;
        }
        assertTrue(wrong);
        assertEquals(0, MarketJudgement.captaincyMisjudged(unrated, 5, Difficulty.EASY),
                "nobody misjudges what isn't rated");
    }

    @Test
    void aGoodCaptainIsOneAClearStepAboveTheAverage() {
        LeaguePlayer good = captaining(unrated, new CaptaincyAttributes(60, 60));
        assertEquals(Team.AVERAGE_CAPTAINCY + 20, Team.captaincyScore(Cricketer.player(good)));
        assertTrue(good.athlete().goodCaptain(0));
        assertTrue(!good.athlete().goodCaptain(-1), "a club that thinks them worse doesn't want them");
        assertTrue(captaining(unrated, ORDINARY).athlete().goodCaptain(20));
    }

    /**
     * Club 2 has a side of ordinary captains, or one good one, and club 3 holds a good captain as good a player as
     * club 2's, so club 2 has no other reason to want him.
     */
    private static MarketWorld world(boolean captained) {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.TWO).club(2, CountyPyramid.TWO).club(3, CountyPyramid.TWO);
        world.squad(2, 62).squad(3, 62);
        world.players.replaceAll(p -> captaining(p, ORDINARY));
        world.players.replaceAll(p -> p.id() == 3 && captained || p.id() == 23 ? captaining(p, GOOD) : p);
        return world;
    }

    /** Club 2 looks for a captain, at normal difficulty, as {@link ComputerMarket#trade} has it do. */
    private static void seek(MarketBook book, Set<Integer> userClubs, int week) {
        ComputerMarket.seekCaptain(book, 2, userClubs, week, Difficulty.NORMAL,
                MarketJudgement.bestFirst(2, Difficulty.NORMAL));
    }

    @Test
    void aClubWithoutAGoodCaptainSignsOne() {
        MarketBook book = world(false).open(0);
        seek(book, Set.of(1), 0);
        assertEquals(1, book.deals().size(), book.deals().toString());
        assertEquals(23, book.deals().getFirst().playerId());
        assertEquals(2, book.contract(23).orElseThrow().clubId());
    }

    @Test
    void aClubWithAGoodCaptainLooksForNone() {
        MarketBook book = world(true).open(0);
        seek(book, Set.of(1), 0);
        assertTrue(book.deals().isEmpty());
    }

    @Test
    void aClubWhoseCaptaincyNobodyHasRatedLooksForNone() {
        MarketWorld world = world(false);
        world.players.replaceAll(p -> p.id() <= 20 ? captaining(p, CaptaincyAttributes.AVERAGE) : p);
        MarketBook book = world.open(0);
        seek(book, Set.of(1), 0);
        assertTrue(book.deals().isEmpty());
    }

    @Test
    void aClubGoesForNoCaptainTooPoorToPlay() {
        MarketWorld world = world(false);
        world.players.replaceAll(p -> p.id() == 23 ? captaining(MarketWorld.player(23, Role.BATTER, 40, 27, false),
                GOOD) : p);
        MarketBook book = world.open(0);
        seek(book, Set.of(1), 0);
        assertTrue(book.deals().isEmpty());
    }

    @Test
    void anOrdinaryClubJudgesAnUnratedPlayerByAbilityAlone() {
        assertEquals(MarketJudgement.judged(unrated, 3, Difficulty.NORMAL),
                MarketJudgement.judgedWorth(unrated, 3, Difficulty.NORMAL));
    }

    @Test
    void aClubNeverLooksForACaptainAmongTheUsersPlayers() {
        MarketBook book = world(false).open(0);
        seek(book, Set.of(1, 3), 0);
        assertTrue(book.deals().isEmpty(), book.deals().toString());
    }

    @Test
    void theUserHasTheFirstLookAtACaptainOutOfContract() {
        MarketWorld world = world(false);
        world.contracts.removeIf(c -> c.playerId() == 23);
        MarketBook preSeason = world.open(0);
        seek(preSeason, Set.of(1), 0);
        assertTrue(preSeason.deals().isEmpty(), preSeason.deals().toString());

        MarketBook midSeason = world.open(12);
        seek(midSeason, Set.of(1), 12);
        assertEquals(23, midSeason.deals().getFirst().playerId());
        assertEquals(DealType.FREE_SIGNING, midSeason.deals().getFirst().type());
    }
}
