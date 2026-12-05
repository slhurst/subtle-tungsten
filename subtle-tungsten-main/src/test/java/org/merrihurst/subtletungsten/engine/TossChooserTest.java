package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TossChooserTest {

    private static final PitchAttributes GREEN = new PitchAttributes(TossChooser.GREEN_SEAM, 10, 10);

    @Test
    void batsFirstOnAnOrdinaryPitchInLongerMatches() {
        assertTrue(TossChooser.batsFirst(MatchType.TEST, PitchAttributes.FRESH));
        assertTrue(TossChooser.batsFirst(MatchType.FIFTY_OVER, PitchAttributes.FRESH));
    }

    @Test
    void chasesInAT20() {
        assertFalse(TossChooser.batsFirst(MatchType.TWENTY_OVER, PitchAttributes.FRESH));
    }

    @Test
    void bowlsFirstOnAGreenPitch() {
        for (MatchType type : MatchType.values()) {
            assertFalse(TossChooser.batsFirst(type, GREEN), type.getLabel());
        }
    }

    @Test
    void bowlsFirstUnderAnOvercastSky() {
        MatchWeather overcastFirstDay = new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR), false);
        for (MatchType type : MatchType.values()) {
            assertFalse(TossChooser.batsFirst(type, PitchAttributes.FRESH, overcastFirstDay), type.getLabel());
        }
    }

    @Test
    void anOvercastSecondDayIsNoReasonToBowl() {
        MatchWeather overcastLater = new MatchWeather(List.of(Weather.Sky.CLEAR, Weather.Sky.OVERCAST), false);
        assertTrue(TossChooser.batsFirst(MatchType.TEST, PitchAttributes.FRESH, overcastLater));
    }

    @Test
    void chasesWhenDewIsExpected() {
        MatchWeather dew = new MatchWeather(List.of(Weather.Sky.CLEAR), true);
        assertFalse(TossChooser.batsFirst(MatchType.FIFTY_OVER, PitchAttributes.FRESH, dew));
        assertTrue(TossChooser.batsFirst(MatchType.FIFTY_OVER, PitchAttributes.FRESH,
                new MatchWeather(List.of(Weather.Sky.CLEAR), false)));
    }
}
