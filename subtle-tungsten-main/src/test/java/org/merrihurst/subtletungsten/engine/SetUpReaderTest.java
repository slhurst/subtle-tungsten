package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetUpReaderTest {

    private static final BattingAttributes AVERAGE = new BattingAttributes(50);

    private static final BowlingAttributes SPINNER = new BowlingAttributes(50, BowlingArm.RIGHT,
            BowlingStyle.FINGER_SPIN);

    private static double chance(SetUp.Kind kind, BattingAttributes batting, int ballsFaced) {
        return SetUpReader.read(kind, batting, ballsFaced, SPINNER).readChance();
    }

    @Test
    void anOrdinaryBallHasNothingToRead() {
        assertSame(SetUp.NONE, SetUpReader.read(SetUp.Kind.NONE, AVERAGE, 40, SPINNER));
    }

    @Test
    void anAverageNewBatterReadsItLessOftenThanNot() {
        SetUp read = SetUpReader.read(SetUp.Kind.THE_OTHER_WAY, AVERAGE, 0, SPINNER);
        assertEquals(SetUp.Kind.THE_OTHER_WAY, read.kind());
        assertEquals(SetUpReader.BASE_CHANCE, read.readChance(), 1e-9);
    }

    @Test
    void aCalmBatterReadsItMoreOften() {
        assertTrue(chance(SetUp.Kind.STRAIGHT_ON, AVERAGE.withComposure(80), 0)
                > chance(SetUp.Kind.STRAIGHT_ON, AVERAGE.withComposure(20), 0));
    }

    @Test
    void eachBallTestsItsOwnAbility() {
        BattingAttributes seamPlayer = new BattingAttributes(50, 80, 20, 50, 50, BattingHand.RIGHT, 50, 50, 20, 50);
        assertTrue(chance(SetUp.Kind.THE_OTHER_WAY, seamPlayer, 0) > chance(SetUp.Kind.STRAIGHT_ON, seamPlayer, 0));
        assertTrue(chance(SetUp.Kind.THE_OTHER_WAY, seamPlayer, 0)
                > chance(SetUp.Kind.FULL_AFTER_SHORT, seamPlayer, 0));
    }

    @Test
    void aSetBatterHasSeenEnoughToReadItMoreOften() {
        double settled = chance(SetUp.Kind.THE_OTHER_WAY, AVERAGE, SetUpReader.SET_BALLS);
        assertEquals(SetUpReader.BASE_CHANCE + SetUpReader.SET, settled, 1e-9);
        assertEquals(settled, chance(SetUp.Kind.THE_OTHER_WAY, AVERAGE, 200), 1e-9);
    }

    @Test
    void nobodyAlwaysOrNeverReadsIt() {
        BattingAttributes great = new BattingAttributes(100, 100, 100, 100, 100, BattingHand.RIGHT, 100, 100, 100,
                100);
        BattingAttributes hopeless = new BattingAttributes(0, 0, 0, 0, 0, BattingHand.RIGHT, 0, 0, 0, 0);
        assertEquals(1 - SetUpReader.LEAST_CHANCE, chance(SetUp.Kind.STRAIGHT_ON, great, 100), 1e-9);
        assertEquals(SetUpReader.LEAST_CHANCE, chance(SetUp.Kind.STRAIGHT_ON, hopeless, 0), 1e-9);
    }

    @Test
    void aSpinnerWhoHidesTheirVariationIsReadLessOften() {
        double plain = SetUpReader.read(SetUp.Kind.STRAIGHT_ON, AVERAGE, 0, SPINNER).readChance();
        double hidden = SetUpReader.read(SetUp.Kind.STRAIGHT_ON, AVERAGE, 0,
                SPINNER.withDetail(new BowlingDetail(0, 0, 0, 0, 20, 0))).readChance();
        assertEquals(plain - 20 * SetUpReader.PER_VARIATION_POINT, hidden, 1e-9);
    }

    @Test
    void aSeamersVariationDetailIsntTheirs() {
        BowlingAttributes seamer = new BowlingAttributes(50);
        assertEquals(chance(SetUp.Kind.THE_OTHER_WAY, AVERAGE, 0), SetUpReader.read(SetUp.Kind.THE_OTHER_WAY, AVERAGE,
                0, seamer.withDetail(new BowlingDetail(0, 0, 0, 0, 20, 0))).readChance());
    }

    @Test
    void needsAKindABatterAndABowler() {
        assertThrows(NullPointerException.class, () -> SetUpReader.read(null, AVERAGE, 0, SPINNER));
        assertThrows(NullPointerException.class, () -> SetUpReader.read(SetUp.Kind.STRAIGHT_ON, null, 0, SPINNER));
        assertThrows(NullPointerException.class, () -> SetUpReader.read(SetUp.Kind.STRAIGHT_ON, AVERAGE, 0, null));
    }
}
