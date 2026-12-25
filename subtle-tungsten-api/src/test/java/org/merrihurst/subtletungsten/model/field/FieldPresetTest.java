package org.merrihurst.subtletungsten.model.field;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class FieldPresetTest {

    private static List<InningsPhase> phases(MatchType type) {
        return type.isMultiDay() ? List.of(InningsPhase.NONE)
                : List.of(InningsPhase.POWERPLAY, InningsPhase.MIDDLE_OVERS, InningsPhase.DEATH_OVERS);
    }

    @Test
    void theStandardFieldIsLegalAndOfferedEverywhere() {
        for (MatchType type : MatchType.values()) {
            for (InningsPhase phase : phases(type)) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    Field field = FieldPreset.STANDARD.field(phase, style);
                    assertEquals(Optional.empty(), FieldRestrictions.check(field, type, phase),
                            type + " " + phase + " " + style);
                    assertTrue(FieldPreset.suiting(type, phase, style).contains(FieldPreset.STANDARD));
                }
            }
        }
    }

    /**
     * Only the circle may rule out a preset meant for the occasion, and only for the defensive ones in a powerplay, so a
     * preset can't quietly vanish because it was drawn up wrongly.
     */
    @Test
    void presetsAreLegalWhereverTheyAreMeantFor() {
        for (MatchType type : MatchType.values()) {
            for (InningsPhase phase : phases(type)) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    for (FieldPreset preset : FieldPreset.values()) {
                        boolean tooDefensive = phase == InningsPhase.POWERPLAY
                                && (preset == FieldPreset.DEFENSIVE || preset == FieldPreset.SPIN_DEFENSIVE);
                        assertEquals(preset.isFor(phase, style) && !tooDefensive, preset.suits(type, phase, style),
                                preset + " " + type + " " + phase + " " + style);
                    }
                }
            }
        }
    }

    @Test
    void aShortSideCanSetAnyPresetWithTheFieldersItHas() {
        for (MatchType type : MatchType.values()) {
            for (InningsPhase phase : phases(type)) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    for (FieldPreset preset : FieldPreset.suiting(type, phase, style)) {
                        Field full = preset.field(phase, style);
                        assertSame(full, full.thinnedTo(Field.SIZE));
                        for (int fielders = Field.FEWEST; fielders < Field.SIZE; fielders++) {
                            Field thin = full.thinnedTo(fielders);
                            assertEquals(fielders, thin.positions().size());
                            assertTrue(full.positions().containsAll(thin.positions()));
                            assertEquals(Optional.empty(), FieldRestrictions.check(thin, type, phase));
                        }
                    }
                }
            }
        }
    }

    @Test
    void aShortSideGivesUpItsExtraCatchersFirst() {
        Field attacking = FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST);
        Field thin = attacking.thinnedTo(Field.FEWEST);
        assertTrue(thin.positions().contains(Position.FIRST_SLIP));
        assertFalse(thin.positions().contains(Position.THIRD_SLIP));
    }

    @Test
    void offersPaceAndSpinTheirOwnPresets() {
        assertEquals(List.of(FieldPreset.ATTACKING, FieldPreset.STANDARD, FieldPreset.DEFENSIVE,
                        FieldPreset.SHORT_BALL_TRAP, FieldPreset.SAVE_THE_SINGLE),
                FieldPreset.suiting(MatchType.TEST, InningsPhase.NONE, BowlingStyle.FAST));
        assertEquals(List.of(FieldPreset.STANDARD, FieldPreset.SPIN_ATTACKING, FieldPreset.POWERPLAY,
                        FieldPreset.SAVE_THE_SINGLE),
                FieldPreset.suiting(MatchType.TWENTY_OVER, InningsPhase.POWERPLAY, BowlingStyle.WRIST_SPIN));
        assertTrue(FieldPreset.suiting(MatchType.FIFTY_OVER, InningsPhase.DEATH_OVERS, BowlingStyle.MEDIUM)
                .contains(FieldPreset.DEATH));
    }

    @Test
    void everyPresetIsNamedAndDescribed() {
        for (FieldPreset preset : FieldPreset.values()) {
            assertFalse(preset.label().isBlank());
            assertTrue(preset.description().endsWith("."));
        }
    }

    /** The page offers presets by this alone. */
    @Test
    void presetsOnlyTellSeamFromSpin() {
        for (InningsPhase phase : InningsPhase.values()) {
            for (BowlingStyle style : BowlingStyle.values()) {
                BowlingStyle alike = style.isSpin() ? BowlingStyle.FINGER_SPIN : BowlingStyle.FAST;
                for (FieldPreset preset : FieldPreset.values()) {
                    assertEquals(preset.field(phase, alike), preset.field(phase, style));
                    assertEquals(preset.isFor(phase, alike), preset.isFor(phase, style));
                }
            }
        }
    }

    @Test
    void aPresetsFieldIsTheOnePlacedForItsOwnPhaseAndStyle() {
        for (FieldPreset preset : FieldPreset.values()) {
            for (InningsPhase phase : InningsPhase.values()) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    Field field = preset.field(phase, style);

                    assertEquals(preset.place(phase, style), field, preset + " " + phase + " " + style);
                    // Kept once placed, as it's asked for on every ball
                    assertSame(field, preset.field(phase, style));
                }
            }
        }
    }
}
