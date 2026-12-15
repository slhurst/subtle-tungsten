package org.merrihurst.subtletungsten.model.field;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.model.field.Position.*;

class FieldRestrictionsTest {

    @Test
    void onlyTwoMayBeBehindSquareOnTheLegSide() {
        Field field = Field.of(FIRST_SLIP, GULLY, POINT, COVER, MID_OFF, MID_ON, LEG_SLIP, LEG_GULLY, LONG_LEG);

        for (MatchType type : MatchType.values()) {
            assertTrue(FieldRestrictions.check(field, type, InningsPhase.NONE).orElseThrow().contains("behind square"));
        }
    }

    @Test
    void onlyFiveMayBeOnTheLegSideInLimitedOvers() {
        Field field = Field.of(FIRST_SLIP, POINT, COVER, SILLY_MID_ON, MID_ON, MIDWICKET, SQUARE_LEG, SHORT_LEG,
                LEG_SLIP);

        assertTrue(FieldRestrictions.check(field, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS).isPresent());
        assertTrue(FieldRestrictions.check(field, MatchType.TEST, InningsPhase.NONE).isEmpty());
    }

    @Test
    void theCircleDependsOnFormatAndPhase() {
        assertEquals(2, FieldRestrictions.maxOutsideCircle(MatchType.TWENTY_OVER, InningsPhase.POWERPLAY));
        assertEquals(4, FieldRestrictions.maxOutsideCircle(MatchType.FIFTY_OVER, InningsPhase.MIDDLE_OVERS));
        assertEquals(5, FieldRestrictions.maxOutsideCircle(MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS));
        assertEquals(5, FieldRestrictions.maxOutsideCircle(MatchType.FIFTY_OVER, InningsPhase.DEATH_OVERS));
        assertEquals(9, FieldRestrictions.maxOutsideCircle(MatchType.FIFTY_OVER, InningsPhase.NONE));
        assertEquals(9, FieldRestrictions.maxOutsideCircle(MatchType.TEST, InningsPhase.NONE));
    }

    @Test
    void tooManyOutsideTheCircleIsRefused() {
        Field field = Field.of(FIRST_SLIP, POINT, COVER, MID_OFF, MID_ON, MIDWICKET, DEEP_POINT, LONG_OFF, LONG_ON);

        assertTrue(FieldRestrictions.check(field, MatchType.FIFTY_OVER, InningsPhase.POWERPLAY)
                .orElseThrow().contains("circle"));
        assertTrue(FieldRestrictions.check(field, MatchType.FIFTY_OVER, InningsPhase.MIDDLE_OVERS).isEmpty());
    }

    @Test
    void aSideBehindTheOverRateHasOneFewerOutsideTheCircle() {
        assertEquals(4, FieldRestrictions.maxOutsideCircle(MatchType.TWENTY_OVER, InningsPhase.DEATH_OVERS, true));
        assertEquals(5, FieldRestrictions.maxOutsideCircle(MatchType.TWENTY_OVER, InningsPhase.DEATH_OVERS, false));
        assertEquals(9, FieldRestrictions.maxOutsideCircle(MatchType.TEST, InningsPhase.NONE, true));
        Field field = Field.of(FIRST_SLIP, POINT, COVER, MID_OFF, DEEP_POINT, LONG_OFF, LONG_ON, COW_CORNER,
                DEEP_SQUARE_LEG);
        assertTrue(FieldRestrictions.check(field, MatchType.TWENTY_OVER, InningsPhase.DEATH_OVERS).isEmpty());
        assertEquals("No more than 4 fielders may be outside the circle now, as you're behind the over rate.",
                FieldRestrictions.check(field, MatchType.TWENTY_OVER, InningsPhase.DEATH_OVERS, true).orElseThrow());
    }
}
