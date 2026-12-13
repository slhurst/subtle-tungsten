package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.DEFEND;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.NEUTRAL;

class FieldReaderTest {

    private static final int NEW = 0;
    private static final int SET_IN_A_TEST = FieldChooser.SET_IN_MULTI_DAY;

    private static Field test(FieldPreset preset) {
        return preset.field(InningsPhase.NONE, BowlingStyle.FAST);
    }

    private static FieldReading inATest(FieldPreset preset, BattingAggression instruction, int ballsFaced) {
        return FieldReader.read(test(preset), test(FieldPreset.STANDARD), MatchType.TEST, instruction, ballsFaced);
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
        assertEquals(FieldReading.TAKE_ON, FieldReader.read(ring, death, MatchType.TWENTY_OVER, NEUTRAL, set));
        assertEquals(FieldReading.TAKE_ON, FieldReader.read(ring, death, MatchType.TWENTY_OVER, ATTACK, NEW));
        assertEquals(FieldReading.NONE, FieldReader.read(ring, death, MatchType.TWENTY_OVER, NEUTRAL, NEW));
        assertEquals(FieldReading.NONE, FieldReader.read(ring, death, MatchType.TWENTY_OVER, DEFEND, set));
    }

    @Test
    void aBatterIsSetSoonerInLimitedOvers() {
        Field standard = FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST);
        Field attacking = test(FieldPreset.ATTACKING);
        int set = FieldChooser.SET_IN_LIMITED_OVERS;
        assertEquals(FieldReading.TAKE_ON, FieldReader.read(attacking, standard, MatchType.FIFTY_OVER, NEUTRAL, set));
        assertEquals(FieldReading.SOFT_HANDS, FieldReader.read(attacking, standard, MatchType.TEST, NEUTRAL, set));
    }

    @Test
    void oneExtraCatcherOrBoundaryRiderGoesUnnoticed() {
        // The short-ball trap has one more catcher and one more man back than the standard Test field
        for (BattingAggression instruction : BattingAggression.values()) {
            assertEquals(FieldReading.NONE, inATest(FieldPreset.SHORT_BALL_TRAP, instruction, SET_IN_A_TEST));
        }
    }

    @Test
    void needsAFieldToRead() {
        Field standard = test(FieldPreset.STANDARD);
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(null, standard, MatchType.TEST, NEUTRAL, NEW));
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(standard, null, MatchType.TEST, NEUTRAL, NEW));
        assertThrows(NullPointerException.class,
                () -> FieldReader.read(standard, standard, MatchType.TEST, null, NEW));
        assertThrows(NullPointerException.class, () -> FieldReader.read(standard, standard, null, NEUTRAL, NEW));
    }
}
