package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UnorthodoxOddsTest {

    private static final List<ShotKind> UNORTHODOX = List.of(ShotKind.RAMP, ShotKind.REVERSE_SWEEP, ShotKind.SWITCH_HIT);

    private static BattingAttributes rated(int rating) {
        return new BattingAttributes(rating, BattingHand.RIGHT);
    }

    @Test
    void anOrthodoxShotChangesNothing() {
        UnorthodoxOdds odds = UnorthodoxOdds.of(ShotKind.ORTHODOX, rated(50));
        assertEquals(new UnorthodoxOdds(Approach.NEUTRAL, 1, 1, 1, 1), odds);
        assertNull(UnorthodoxOdds.mishits(ShotKind.ORTHODOX));
        assertEquals(50, UnorthodoxOdds.ability(ShotKind.ORTHODOX, rated(50)));
    }

    @Test
    void theBetterTheBatterTheLessTheRiskAndTheMoreTheRuns() {
        for (ShotKind shot : UNORTHODOX) {
            UnorthodoxOdds poor = UnorthodoxOdds.of(shot, rated(40));
            UnorthodoxOdds good = UnorthodoxOdds.of(shot, rated(90));
            assertTrue(good.wickets() < poor.wickets(), shot.name());
            assertTrue(good.wickets() >= 1, shot.name());
            assertTrue(good.scoring().scoringFactor() > poor.scoring().scoringFactor(), shot.name());
            assertTrue(good.scoring().boundaryFactor() > poor.scoring().boundaryFactor(), shot.name());
        }
    }

    @Test
    void eachGetsBattersOutInItsOwnWay() {
        assertTrue(UnorthodoxOdds.of(ShotKind.RAMP, rated(60)).bowled() > 1);
        assertTrue(UnorthodoxOdds.of(ShotKind.REVERSE_SWEEP, rated(60)).lbw() > 1);
        assertTrue(UnorthodoxOdds.of(ShotKind.REVERSE_SWEEP, rated(60)).stumped() < 1);
        assertTrue(UnorthodoxOdds.of(ShotKind.REVERSE_SWEEP, rated(60)).bowled() < 1);
        assertTrue(UnorthodoxOdds.of(ShotKind.SWITCH_HIT, rated(60)).lbw() > 1);
    }

    @Test
    void aMistimedOneMayGoAnywhereButMostlyWhereItWasMeantTo() {
        for (ShotKind shot : UNORTHODOX) {
            int[] mishits = UnorthodoxOdds.mishits(shot);
            assertEquals(Zone.values().length, mishits.length);
            assertTrue(Arrays.stream(mishits).allMatch(weight -> weight > 0));
        }
        int[] ramped = UnorthodoxOdds.mishits(ShotKind.RAMP);
        assertTrue(ramped[Zone.FINE_LEG.ordinal()] > ramped[Zone.MID_OFF.ordinal()]);
        int[] reversed = UnorthodoxOdds.mishits(ShotKind.REVERSE_SWEEP);
        assertTrue(reversed[Zone.POINT.ordinal()] > reversed[Zone.SQUARE_LEG.ordinal()]);
    }
}
