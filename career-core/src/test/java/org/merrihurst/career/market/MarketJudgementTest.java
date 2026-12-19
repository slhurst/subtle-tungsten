package org.merrihurst.career.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.motorsport.Careers;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketJudgementTest {

    private final LeaguePlayer young = Careers.driver(1, 60, 20);
    private final LeaguePlayer old = Careers.driver(2, 60, 35);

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
        // Every team down to its two race drivers, the rest out of contract, so that each signs who it judges best
        MarketState founded = Careers.founded().market();
        Map<Integer, Integer> kept = new HashMap<>();
        MarketState state = founded.withContracts(founded.contracts().stream()
                .filter(c -> kept.merge(c.clubId(), 1, Integer::sum) <= Careers.SQUADS.side()).toList());
        MarketRound before = ComputerMarket.trade(state, Careers.SQUADS, 0, Set.of(1), new Random(3));

        assertEquals(before, ComputerMarket.trade(state, Careers.SQUADS, 0, Set.of(1), new Random(3), Stopgaps.NONE,
                Difficulty.NORMAL));
        assertNotEquals(before, ComputerMarket.trade(state, Careers.SQUADS, 0, Set.of(1), new Random(3), Stopgaps.NONE,
                Difficulty.EASY));
        assertNotEquals(before, ComputerMarket.trade(state, Careers.SQUADS, 0, Set.of(1), new Random(3), Stopgaps.NONE,
                Difficulty.HARD));
    }
}
