package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.DEFEND;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.NEUTRAL;

class FieldReaderTest {

    private static final int NEW = 0;
    private static final int SET_IN_A_TEST = FieldChooser.SET_IN_MULTI_DAY;
    /** A batter as good against the short ball as they are overall. */
    private static final BattingAttributes BATTING = new BattingAttributes(70);
    private static final int QUICK = TargetChooser.SHORT_BALL_MPH;

    private static Field test(FieldPreset preset) {
        return preset.field(InningsPhase.NONE, BowlingStyle.FAST);
    }

    private static FieldReading inATest(FieldPreset preset, BattingAggression instruction, int ballsFaced) {
        return FieldReader.read(test(preset), test(FieldPreset.STANDARD), MatchType.TEST, instruction,
                ballsFaced, BATTING, QUICK);
    }

    @Test
    void theStandardFieldReadsAsNothing() {
        for (BattingAggression instruction : BattingAggression.values()) {
            assertEquals(FieldReading.NONE, inATest(FieldPreset.STANDARD, instruction, NEW));
            assertEquals(FieldReading.NONE, inATest(FieldPreset.STANDARD, instruction, SET_IN_A_TEST));
        }
    }

    @Test
    void aSpreadFieldIsWorkedForSingles() {
        assertEquals(FieldReading.WORK_SINGLES, inATest(FieldPreset.DEFENSIVE, NEUTRAL, SET_IN_A_TEST));
        assertEquals(FieldReading.WORK_SINGLES, inATest(FieldPreset.DEFENSIVE, DEFEND, NEW));
    }

    @Test
    void aBatterToldToAttackKeepsSwingingAtASpreadField() {
        assertEquals(FieldReading.NONE, inATest(FieldPreset.DEFENSIVE, ATTACK, SET_IN_A_TEST));
    }

    @Test
    void aNewBatterPlaysCatchersWithSoftHands() {
        assertEquals(FieldReading.SOFT_HANDS, inATest(FieldPreset.ATTACKING, NEUTRAL, NEW));
    }

    @Test
    void aSetBatterHitsOverTheCatchersUnlessToldToDefend() {
        assertEquals(FieldReading.TAKE_ON, inATest(FieldPreset.ATTACKING, NEUTRAL, SET_IN_A_TEST));
        assertEquals(FieldReading.SOFT_HANDS, inATest(FieldPreset.ATTACKING, DEFEND, SET_IN_A_TEST));
    }

    @Test
    void aBatterToldToAttackHitsOverTheCatchersEvenWhenNew() {
        assertEquals(FieldReading.TAKE_ON, inATest(FieldPreset.ATTACKING, ATTACK, NEW));
    }

    @Test
    void aFieldUpToSaveTheSingleIsHitOverBySetBatters() {
        Field death = FieldPreset.STANDARD.field(InningsPhase.DEATH_OVERS, BowlingStyle.FAST);
        Field ring = FieldPreset.SAVE_THE_SINGLE.field(InningsPhase.DEATH_OVERS, BowlingStyle.FAST);
        int set = FieldChooser.SET_IN_LIMITED_OVERS;
        assertEquals(FieldReading.TAKE_ON, FieldReader.read(ring, death, MatchType.TWENTY_OVER, NEUTRAL,
                set, BATTING, QUICK));
        assertEquals(FieldReading.TAKE_ON, FieldReader.read(ring, death, MatchType.TWENTY_OVER, ATTACK,
                NEW, BATTING, QUICK));
        assertEquals(FieldReading.NONE, FieldReader.read(ring, death, MatchType.TWENTY_OVER, NEUTRAL,
                NEW, BATTING, QUICK));
        assertEquals(FieldReading.NONE, FieldReader.read(ring, death, MatchType.TWENTY_OVER, DEFEND,
                set, BATTING, QUICK));
    }

    @Test
    void aBatterIsSetSoonerInLimitedOvers() {
        Field standard = FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST);
        Field attacking = test(FieldPreset.ATTACKING);
        int set = FieldChooser.SET_IN_LIMITED_OVERS;
        assertEquals(FieldReading.TAKE_ON, FieldReader.read(attacking, standard, MatchType.FIFTY_OVER, NEUTRAL,
                set, BATTING, QUICK));
        assertEquals(FieldReading.SOFT_HANDS, FieldReader.read(attacking, standard, MatchType.TEST, NEUTRAL,
                set, BATTING, QUICK));
    }

    @Test
    void oneExtraCatcherOrBoundaryRiderGoesUnnoticed() {
        // The short-ball trap has one more catcher and one more man back than the standard Test field, and a medium
        // pacer can't bowl short to it
        Field trap = test(FieldPreset.SHORT_BALL_TRAP);
        for (BattingAggression instruction : BattingAggression.values()) {
            assertEquals(FieldReading.NONE, FieldReader.read(trap, test(FieldPreset.STANDARD), MatchType.TEST,
                    instruction, SET_IN_A_TEST, BATTING, QUICK - 1));
        }
    }

    @Test
    void theShortBallTrapIsHookedByThoseGoodAgainstItAndDuckedByTheRest() {
        Field trap = test(FieldPreset.SHORT_BALL_TRAP);
        Field standard = test(FieldPreset.STANDARD);
        BattingAttributes weak = new BattingAttributes(70, 70, 70, 70, 70, BattingHand.RIGHT, 70, 70, 50);
        assertEquals(FieldReading.HOOK, inATest(FieldPreset.SHORT_BALL_TRAP, NEUTRAL, NEW));
        assertEquals(FieldReading.DUCK, FieldReader.read(trap, standard, MatchType.TEST, NEUTRAL, NEW, weak, QUICK));
        assertEquals(FieldReading.HOOK, FieldReader.read(trap, standard, MatchType.TEST, ATTACK, NEW, weak, QUICK));
        assertEquals(FieldReading.DUCK, inATest(FieldPreset.SHORT_BALL_TRAP, DEFEND, SET_IN_A_TEST));
    }

    @Test
    void theShortBallTrapComesBeforeTheCatchers() {
        // In the middle overs the trap has three more catchers than the standard field
        Field trap = FieldPreset.SHORT_BALL_TRAP.field(InningsPhase.MIDDLE_OVERS, BowlingStyle.FAST);
        Field standard = FieldPreset.STANDARD.field(InningsPhase.MIDDLE_OVERS, BowlingStyle.FAST);
        assertEquals(FieldReading.HOOK, FieldReader.read(trap, standard, MatchType.FIFTY_OVER, NEUTRAL, NEW,
                BATTING, QUICK));
        assertEquals(FieldReading.SOFT_HANDS, FieldReader.read(trap, standard, MatchType.FIFTY_OVER, NEUTRAL, NEW,
                BATTING, QUICK - 1));
    }

    @Test
    void aPackedSideIsPlayedIntoTheOtherUnlessToldToDefend() {
        Field standard = test(FieldPreset.STANDARD);
        Field offSide = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY, Position.POINT,
                Position.COVER, Position.EXTRA_COVER, Position.MID_OFF, Position.MID_ON, Position.LONG_LEG);
        Field legSide = Field.of(Position.FIRST_SLIP, Position.GULLY, Position.MID_OFF, Position.MID_ON,
                Position.MIDWICKET, Position.SQUARE_LEG, Position.SHORT_FINE_LEG, Position.LONG_LEG,
                Position.DEEP_MIDWICKET);
        assertEquals(FieldReading.INTO_THE_LEG_SIDE, FieldReader.read(offSide, standard, MatchType.TEST, NEUTRAL,
                NEW, BATTING, QUICK));
        assertEquals(FieldReading.INTO_THE_OFF_SIDE, FieldReader.read(legSide, standard, MatchType.TEST, ATTACK,
                NEW, BATTING, QUICK));
        assertEquals(FieldReading.NONE, FieldReader.read(legSide, standard, MatchType.TEST, DEFEND, NEW, BATTING,
                QUICK));
        // A side packed as much as the standard field's is nothing to read
        assertEquals(FieldReading.NONE, FieldReader.read(offSide, offSide, MatchType.TEST, NEUTRAL, NEW, BATTING,
                QUICK));
    }

    @Test
    void needsAFieldToRead() {
        Field standard = test(FieldPreset.STANDARD);
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(null, standard, MatchType.TEST, NEUTRAL, NEW, BATTING, QUICK));
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(standard, null, MatchType.TEST, NEUTRAL, NEW, BATTING, QUICK));
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(standard, standard, MatchType.TEST, null, NEW, BATTING, QUICK));
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(standard, standard, null, NEUTRAL, NEW, BATTING, QUICK));
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(standard, standard, MatchType.TEST, NEUTRAL, NEW, null, QUICK));
    }
}
