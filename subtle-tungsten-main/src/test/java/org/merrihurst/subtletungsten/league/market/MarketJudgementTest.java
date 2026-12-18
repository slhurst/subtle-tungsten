package org.merrihurst.subtletungsten.league.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.model.Difficulty;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketJudgementTest {

    private final LeaguePlayer young = MarketWorld.player(1, Role.BATTER, 60, 20, false);
    private final LeaguePlayer old = MarketWorld.player(2, Role.BATTER, 60, 35, false);

    @Test
    void anOrdinaryClubJudgesAPlayerByAbility() {
        assertEquals(PlayerValuation.ability(young), MarketJudgement.judged(young, 3, Difficulty.NORMAL));
    }

    @Test
    void anEasyClubIsWrongByALimitedAmountThatStaysPut() {
        int ability = PlayerValuation.ability(young);
        boolean wrong = false;
        for (int club = 1; club <= 40; club++) {
            int judged = MarketJudgement.judged(young, club, Difficulty.EASY);
            assertEquals(judged, MarketJudgement.judged(young, club, Difficulty.EASY));
            assertTrue(Math.abs(judged - ability) <= MarketJudgement.MISJUDGEMENT);
            wrong |= judged != ability;
        }
        assertTrue(wrong);
    }

    @Test
    void aShrewdClubLooksAtTheSeasonsAhead() {
        assertTrue(MarketJudgement.judged(young, 3, Difficulty.HARD)
                >= MarketJudgement.judged(young, 3, Difficulty.NORMAL));
        assertEquals(PlayerValuation.ability(old) - MarketJudgement.FADING_MARK,
                MarketJudgement.judged(old, 3, Difficulty.HARD));
    }

    @Test
    void normalDifficultyTradesAsBeforeAndTheOthersDifferently() {
        MarketState state = MarketWorld.pyramid(7).state();
        MarketRound before = ComputerMarket.trade(state, 0, Set.of(1), new Random(3));

        assertEquals(before, ComputerMarket.trade(state, 0, Set.of(1), new Random(3), Stopgaps.NONE,
                Difficulty.NORMAL));
        assertNotEquals(before, ComputerMarket.trade(state, 0, Set.of(1), new Random(3), Stopgaps.NONE,
                Difficulty.EASY));
        assertNotEquals(before, ComputerMarket.trade(state, 0, Set.of(1), new Random(3), Stopgaps.NONE,
                Difficulty.HARD));
    }
}
