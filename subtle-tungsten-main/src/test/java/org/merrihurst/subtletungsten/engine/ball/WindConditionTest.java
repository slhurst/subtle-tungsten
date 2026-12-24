package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WindConditionTest {

    private static String detail(Wind wind, End towards, BattingHand hand) {
        return WindCondition.of(wind, towards, hand).detail();
    }

    @Test
    void nothingIsSaidOfACalm() {
        assertNull(WindCondition.of(Wind.CALM, End.A, BattingHand.RIGHT));
    }

    @Test
    void theWindIsNamedByItsStrength() {
        assertEquals("Light breeze", WindCondition.of(new Wind(5, 0), End.A, BattingHand.RIGHT).name());
        assertEquals("Breeze", WindCondition.of(new Wind(8, 0), End.A, BattingHand.RIGHT).name());
        assertEquals("Fresh breeze", WindCondition.of(new Wind(14, 0), End.A, BattingHand.RIGHT).name());
        assertEquals("Strong wind", WindCondition.of(new Wind(20, 0), End.A, BattingHand.RIGHT).name());
    }

    @Test
    void downThePitchItIsBehindTheBowlerFromOneEndAndInTheirFaceFromTheOther() {
        assertEquals("A breeze of 9 mph, blowing from behind the bowler. From this end the quicks are a little quicker"
                + " and tire less, but the spinners get no drift. Hits back over the bowler are held up.",
                detail(new Wind(9, 0), End.A, BattingHand.RIGHT));
        assertEquals("A strong wind of 22 mph, blowing into the bowler's face. From this end the spinners find drift, but"
                + " the quicks tire sooner. Hits back over the bowler carry. High catches are harder to judge.",
                detail(new Wind(22, 0), End.B, BattingHand.RIGHT));
    }

    @Test
    void acrossThePitchTheSideFollowsTheBattersHand() {
        Wind across = new Wind(9, 90);
        assertEquals("A breeze of 9 mph, blowing across towards the right-hander's off side. Hits to that side carry and"
                + " those to the other are held up, and it helps a right-armer swing the ball.",
                detail(across, End.A, BattingHand.RIGHT));
        assertTrue(detail(across, End.A, BattingHand.LEFT).contains("left-hander's leg side"));
        assertTrue(detail(across, End.B, BattingHand.RIGHT).contains("right-hander's leg side"));
        assertTrue(detail(across, End.B, BattingHand.LEFT).contains("helps a left-armer"));
        assertTrue(detail(new Wind(9, 45), End.A, BattingHand.RIGHT)
                .contains("from behind the bowler and across towards the right-hander's off side."));
    }

    @Test
    void theWordsFollowWhatTheWindDoes() {
        for (int towards = 0; towards < 360; towards += 15) {
            Wind wind = new Wind(12, towards);
            for (End end : End.values()) {
                String detail = detail(wind, end, BattingHand.RIGHT);
                GroundEffect ground = new GroundEffect(org.merrihurst.subtletungsten.model.ground.Boundary.REFERENCE,
                        end);
                double toOff = WindOdds.carryM(wind, ground, 90, BattingHand.RIGHT);
                assertTrue(!detail.contains("off side") || toOff > 0, detail);
                assertTrue(!detail.contains("leg side") || toOff < 0, detail);
                Breeze breeze = Breeze.of(wind, end);
                assertTrue(!detail.contains("right-armer") || breeze.across() < 0, detail);
                assertTrue(!detail.contains("bowler's face") || breeze.behind() < 0, detail);
                assertTrue(!detail.contains("from behind") || breeze.behind() > 0, detail);
            }
        }
    }

    @Test
    void theArrowPointsTheWayItBlowsOnThePicture() {
        // The bowler's end is at the top, so a wind behind them blows down the picture
        assertEquals(180, WindCondition.bearing(new Wind(9, 0), End.A));
        assertEquals(0, WindCondition.bearing(new Wind(9, 0), End.B));
        // And a right-hander's off side is on the right
        assertEquals(90, WindCondition.bearing(new Wind(9, 90), End.A));
        assertEquals(270, WindCondition.bearing(new Wind(9, 90), End.B));
    }

    @Test
    void theForecastGivesTheWindIfThereIsAny() {
        assertEquals("Forecast: cloudy. Wind: a breeze down the pitch, 9 mph.",
                WeatherCondition.forecast(MatchWeather.NEUTRAL.withWinds(List.of(new Wind(9, 170)))));
        assertEquals("Forecast: cloudy. Wind: a fresh breeze across the pitch, 12 to 16 mph.",
                WeatherCondition.forecast(MatchWeather.NEUTRAL.withWinds(
                        List.of(new Wind(16, 80), new Wind(12, 90)))));
    }
}
