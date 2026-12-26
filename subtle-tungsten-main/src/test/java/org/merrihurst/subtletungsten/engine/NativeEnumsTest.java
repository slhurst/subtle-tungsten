package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NativeEnumsTest {

    /** The enums as the port has them, for a change to one to be caught where the library hasn't been built too. */
    private static final String ENUMS = """
            PitchType BALANCED GREEN_SEAMER DUSTBOWL ROAD
            TimeOfYear UNKNOWN APRIL MAY JUNE JULY AUGUST SEPTEMBER
            Difficulty EASY NORMAL HARD
            Sky CLEAR CLOUDY OVERCAST
            Cause RAIN BAD_LIGHT
            End A B
            InningsStatus NEW IN_PROGRESS COMPLETE
            BattingAggression ATTACK NEUTRAL DEFEND
            Roller NONE LIGHT HEAVY
            Position FIRST_SLIP SECOND_SLIP THIRD_SLIP FOURTH_SLIP GULLY LEG_SLIP LEG_GULLY SHORT_LEG SILLY_POINT \
            SILLY_MID_OFF SILLY_MID_ON POINT COVER_POINT COVER EXTRA_COVER MID_OFF MID_ON MIDWICKET SQUARE_LEG \
            SHORT_FINE_LEG SHORT_THIRD_MAN LONG_LEG DEEP_THIRD_MAN DEEP_POINT DEEP_COVER LONG_OFF LONG_ON COW_CORNER \
            DEEP_MIDWICKET DEEP_SQUARE_LEG
            FieldPreset ATTACKING STANDARD DEFENSIVE SHORT_BALL_TRAP SPIN_ATTACKING SPIN_DEFENSIVE POWERPLAY DEATH \
            SAVE_THE_SINGLE
            WicketType BOWLED CAUGHT LBW RUN_OUT STUMPED RETIRED_OUT HIT_THE_BALL_TWICE HIT_WICKET \
            OBSTRUCTING_THE_FIELD TIMED_OUT
            Extra WIDE NO_BALL BYE LEG_BYE
            Appeal.Status PENDING NOT_REVIEWED UPHELD OVERTURNED
            Angle OVER_THE_WICKET ROUND_THE_WICKET WIDE_OVER_THE_WICKET WIDE_ROUND_THE_WICKET
            Bounce KEPT_LOW TRUE STEEP
            Variation.Kind STOCK GOOGLY TOP_SPINNER ARM_BALL SLOWER_BALL CUTTER
            ShotKind ORTHODOX RAMP REVERSE_SWEEP SWITCH_HIT
            Injury KNOCK SERIOUS CONCUSSION
            Fumble.Kind MISFIELD OVERTHROW
            RareCall SHORT_RUN HELMET_STRUCK FIELDER_ON_PITCH DELIBERATE_SHORT_RUN BATTER_ON_PITCH
            """;

    @Test
    void everyEnumIsInThePortsOrder() {
        assertDoesNotThrow(() -> NativeEnums.check(ENUMS));
        assertThrows(IllegalStateException.class,
                () -> NativeEnums.check(ENUMS.replace("CLEAR CLOUDY", "CLOUDY CLEAR")));
        assertThrows(IllegalStateException.class, () -> NativeEnums.check("End A B\n"));
    }
}
