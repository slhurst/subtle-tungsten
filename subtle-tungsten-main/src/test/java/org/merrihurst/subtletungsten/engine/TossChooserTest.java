package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TossChooserTest {

    private static final MatchWeather OVERCAST =
            new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR), false);
    private static final MatchWeather DEW = new MatchWeather(List.of(Weather.Sky.CLEAR), true);

    private static boolean batsFirst(MatchType type, PitchType pitch) {
        return TossChooser.batsFirst(type, pitch, MatchWeather.NEUTRAL);
    }

    @Test
    void batsFirstOnABalancedPitchInLongerMatches() {
        assertTrue(batsFirst(MatchType.TEST, PitchType.BALANCED));
        assertTrue(batsFirst(MatchType.FIFTY_OVER, PitchType.BALANCED));
    }

    @Test
    void chasesInAT20() {
        assertFalse(batsFirst(MatchType.TWENTY_OVER, PitchType.BALANCED));
        assertFalse(batsFirst(MatchType.TWENTY_OVER, PitchType.ROAD));
    }

    @Test
    void bowlsFirstOnAGreenSeamer() {
        for (MatchType type : MatchType.values()) {
            assertFalse(batsFirst(type, PitchType.GREEN_SEAMER), type.getLabel());
        }
    }

    @Test
    void bowlsFirstUnderAnOvercastSky() {
        for (MatchType type : MatchType.values()) {
            assertFalse(TossChooser.batsFirst(type, PitchType.BALANCED, OVERCAST), type.getLabel());
        }
    }

    @Test
    void anOvercastSecondDayIsNoReasonToBowl() {
        MatchWeather overcastLater = new MatchWeather(List.of(Weather.Sky.CLEAR, Weather.Sky.OVERCAST), false);
        assertTrue(TossChooser.batsFirst(MatchType.TEST, PitchType.BALANCED, overcastLater));
    }

    @Test
    void chasesWhenDewIsExpectedWhateverThePitch() {
        for (PitchType pitch : PitchType.values()) {
            assertFalse(TossChooser.batsFirst(MatchType.FIFTY_OVER, pitch, DEW), pitch.label());
        }
    }

    @Test
    void batsFirstOnADustbowlWhateverTheSky() {
        for (MatchType type : MatchType.values()) {
            assertTrue(batsFirst(type, PitchType.DUSTBOWL), type.getLabel());
            assertTrue(TossChooser.batsFirst(type, PitchType.DUSTBOWL, OVERCAST), type.getLabel());
        }
    }

    @Test
    void anOvercastSkyIsNoReasonToBowlOnARoad() {
        assertTrue(TossChooser.batsFirst(MatchType.TEST, PitchType.ROAD, OVERCAST));
    }
}
