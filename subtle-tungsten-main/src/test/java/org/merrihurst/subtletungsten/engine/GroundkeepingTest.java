package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class GroundkeepingTest {

    private static final MatchWeather RAINY = new MatchWeather(List.of(Weather.Sky.CLOUDY), false).withStoppages(
            List.of(new Stoppage(Stoppage.Cause.RAIN, 10, 20), new Stoppage(Stoppage.Cause.BAD_LIGHT, 40, 6),
                    new Stoppage(Stoppage.Cause.RAIN, 50, 2)));

    @Test
    void theStandardKeepsTheTypesFeaturesAndDrawsNothing() {
        SplittableRandom random = new SplittableRandom(3);
        SplittableRandom untouched = new SplittableRandom(3);
        for (PitchType type : PitchType.values()) {
            assertEquals(new Groundkeeping.Features(type.cracks(), type.lowPatches(), type.highSpots()),
                    Groundkeeping.STANDARD.features(type, random));
        }
        assertEquals(untouched.nextLong(), random.nextLong());
    }

    @Test
    void underspendingMayAddOneCrackOrPatch() {
        Groundkeeping none = Groundkeeping.of(0);
        SplittableRandom random = new SplittableRandom(5);
        int cracks = 0;
        int patches = 0;
        for (int i = 0; i < 200; i++) {
            Groundkeeping.Features features = none.features(PitchType.BALANCED, random);
            int extra = features.cracks() + features.lowPatches() - 2;
            assertEquals(1, extra, "with nothing spent an extra one always comes");
            assertEquals(1, features.highSpots());
            cracks += features.cracks() - 1;
            patches += features.lowPatches() - 1;
        }
        assertTrue(cracks > 50 && patches > 50, cracks + " cracks, " + patches + " patches");
    }

    @Test
    void overspendingMaySmoothOneAway() {
        Groundkeeping most = Groundkeeping.of(5);
        assertEquals(Groundkeeping.MOST, most.reliability());
        SplittableRandom random = new SplittableRandom(5);
        assertEquals(new Groundkeeping.Features(2, 2, 1), most.features(PitchType.DUSTBOWL, random));
        assertEquals(new Groundkeeping.Features(0, 0, 1), most.features(PitchType.GREEN_SEAMER, random));
        Groundkeeping.Features flat = new Groundkeeping.Features(0, 0, 0);
        assertEquals(flat, most.features(PitchType.ROAD, random), "a road has nothing more to smooth away");
    }

    @Test
    void aLittleOverspendingUsuallyChangesNothing() {
        Groundkeeping little = Groundkeeping.of(1.1);
        SplittableRandom random = new SplittableRandom(9);
        int smoothed = 0;
        for (int i = 0; i < 1_000; i++) {
            Groundkeeping.Features features = little.features(PitchType.BALANCED, random);
            if (features.cracks() == 0) {
                smoothed++;
            }
        }
        assertTrue(smoothed > 60 && smoothed < 140, smoothed + " smoothed");
    }

    @Test
    void theStandardLeavesTheWeatherAlone() {
        assertSame(RAINY, Groundkeeping.STANDARD.weather(RAINY));
        assertSame(MatchWeather.NEUTRAL, Groundkeeping.of(2).weather(MatchWeather.NEUTRAL));
    }

    @Test
    void spendingShortensRainButNotBadLight() {
        MatchWeather kept = Groundkeeping.of(2).weather(RAINY);
        assertEquals(List.of(new Stoppage(Stoppage.Cause.RAIN, 10, 14), new Stoppage(Stoppage.Cause.BAD_LIGHT, 40, 6),
                new Stoppage(Stoppage.Cause.RAIN, 50, 1)), kept.stoppages());
        assertEquals(RAINY.skies(), kept.skies());
    }

    @Test
    void neglectLengthensRainUpToTheNextStoppage() {
        MatchWeather kept = Groundkeeping.of(0).weather(RAINY);
        assertEquals(List.of(new Stoppage(Stoppage.Cause.RAIN, 10, 26), new Stoppage(Stoppage.Cause.BAD_LIGHT, 40, 6),
                new Stoppage(Stoppage.Cause.RAIN, 50, 3)), kept.stoppages());
        MatchWeather close = new MatchWeather(List.of(Weather.Sky.CLOUDY), false).withStoppages(
                List.of(new Stoppage(Stoppage.Cause.RAIN, 0, 10), new Stoppage(Stoppage.Cause.RAIN, 11, 4)));
        assertEquals(List.of(new Stoppage(Stoppage.Cause.RAIN, 0, 11), new Stoppage(Stoppage.Cause.RAIN, 11, 5)),
                Groundkeeping.of(0).weather(close).stoppages());
    }

    @Test
    void aShowerStillCostsAnOver() {
        MatchWeather shower = new MatchWeather(List.of(Weather.Sky.CLOUDY), false).withStoppages(
                List.of(new Stoppage(Stoppage.Cause.RAIN, 4, 1)));
        assertEquals(shower.stoppages(), Groundkeeping.of(2).weather(shower).stoppages());
    }

    @Test
    void reliabilityIsWithinItsRange() {
        assertThrows(IllegalArgumentException.class, () -> new Groundkeeping(-0.1));
        assertThrows(IllegalArgumentException.class, () -> new Groundkeeping(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new Groundkeeping(2.1));
        assertSame(Groundkeeping.STANDARD, Groundkeeping.of(1));
        assertEquals(0, Groundkeeping.of(-3).reliability());
        assertThrows(IllegalArgumentException.class, () -> new Groundkeeping.Features(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Groundkeeping.Features(0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Groundkeeping.Features(0, 0, -1));
    }
}
