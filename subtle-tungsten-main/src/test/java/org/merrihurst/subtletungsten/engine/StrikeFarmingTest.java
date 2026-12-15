package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.Farming;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StrikeFarmingTest {

    private static final BattingAttributes SET_BATTER = new BattingAttributes(75, 80, 70, 75, 75, BattingHand.RIGHT);
    private static final BattingAttributes TAILENDER = new BattingAttributes(30);
    private static final int SET = StrikeFarming.SET_BALLS;

    @Test
    void aSetBatterRefusesSinglesForTheFirstFourBallsAndLooksForOneAfter() {
        for (int legal = 0; legal < 6; legal++) {
            assertEquals(legal < 4 ? Farming.REFUSE_SINGLES : Farming.LOOK_FOR_ONE,
                    StrikeFarming.decide(SET_BATTER, SET, TAILENDER, legal, OptionalInt.empty()), "ball " + legal);
        }
    }

    @Test
    void aBatterStillGettingSetDoesNotFarm() {
        assertEquals(Farming.NONE, StrikeFarming.decide(SET_BATTER, SET - 1, TAILENDER, 0, OptionalInt.empty()));
    }

    @Test
    void aPartnerWhoCanBatIsTrustedWithTheStrike() {
        assertEquals(Farming.NONE, StrikeFarming.decide(SET_BATTER, SET, new BattingAttributes(60), 0,
                OptionalInt.empty()));
        assertEquals(Farming.NONE, StrikeFarming.decide(new BattingAttributes(55, 60, 50, 55, 55, BattingHand.LEFT),
                SET, new BattingAttributes(40), 0, OptionalInt.empty()), "not much better than them");
        assertEquals(Farming.NONE, StrikeFarming.decide(SET_BATTER, SET, null, 0, OptionalInt.empty()));
    }

    @Test
    void aBatterNobodyHasRatedRunsAsBefore() {
        assertEquals(Farming.NONE, StrikeFarming.decide(new BattingAttributes(90), SET, TAILENDER, 0,
                OptionalInt.empty()));
    }

    @Test
    void noRunIsTurnedDownWithinABoundaryOfWinning() {
        assertEquals(Farming.NONE, StrikeFarming.decide(SET_BATTER, SET, TAILENDER, 0, OptionalInt.of(6)));
        assertEquals(Farming.REFUSE_SINGLES, StrikeFarming.decide(SET_BATTER, SET, TAILENDER, 0, OptionalInt.of(7)));
    }
}
