package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void batsFirstOnABalancedPitch() {
        for (MatchType type : MatchType.values()) {
            assertTrue(batsFirst(type, PitchType.BALANCED), type.getLabel());
        }
    }

    @Test
    void batsFirstInAT20UnlessDewIsExpected() {
        // A green seamer is left out: it's worth bowling on in any format (bowlsFirstOnAGreenSeamer)
        for (PitchType pitch : List.of(PitchType.BALANCED, PitchType.DUSTBOWL, PitchType.ROAD)) {
            assertTrue(batsFirst(MatchType.TWENTY_OVER, pitch), pitch.label());
            assertFalse(TossChooser.batsFirst(MatchType.TWENTY_OVER, pitch, DEW), pitch.label());
        }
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
    void anOvercastSkyIsNoReasonToBowlOnADustbowlOrARoad() {
        for (PitchType pitch : List.of(PitchType.DUSTBOWL, PitchType.ROAD)) {
            assertTrue(TossChooser.batsFirst(MatchType.TEST, pitch, OVERCAST), pitch.label());
            assertTrue(TossChooser.batsFirst(MatchType.FIFTY_OVER, pitch, OVERCAST), pitch.label());
        }
    }

    @Test
    void theHomeSideAndANeutralGroundReadThePitchRight() {
        Team home = Teams.numbered("Home", 1, "Home", (_, b) -> b);
        Team away = Teams.numbered("Away", 2, "Away", (_, b) -> b);
        MatchGround ground = new MatchGround("Home's ground", Boundary.REFERENCE, OptionalLong.of(1));
        for (PitchType pitch : PitchType.values()) {
            assertEquals(pitch, TossChooser.pitchAsRead(pitch, ground, home), pitch.label());
            assertEquals(pitch, TossChooser.pitchAsRead(pitch, MatchGround.NEUTRAL, away), pitch.label());
        }
    }

    @Test
    void visitorsCanOnlyTellAGreenSeamerFromABalancedPitch() {
        Team away = Teams.numbered("Away", 2, "Away", (_, b) -> b);
        MatchGround ground = new MatchGround("Home's ground", Boundary.REFERENCE, OptionalLong.of(1));

        assertEquals(PitchType.GREEN_SEAMER, TossChooser.pitchAsRead(PitchType.GREEN_SEAMER, ground, away));
        assertEquals(PitchType.BALANCED, TossChooser.pitchAsRead(PitchType.DUSTBOWL, ground, away));
        assertEquals(PitchType.BALANCED, TossChooser.pitchAsRead(PitchType.ROAD, ground, away));
    }

    @Test
    void cloudIsNoReasonToBowlInADayNightMatch() {
        assertTrue(TossChooser.batsFirst(MatchType.TEST, PitchType.BALANCED, OVERCAST, true));
        assertFalse(TossChooser.batsFirst(MatchType.TEST, PitchType.BALANCED, OVERCAST, false));
        assertFalse(TossChooser.batsFirst(MatchType.TEST, PitchType.GREEN_SEAMER, OVERCAST, true));
    }
}
