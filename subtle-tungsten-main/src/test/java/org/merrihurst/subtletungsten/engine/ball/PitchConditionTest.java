package org.merrihurst.subtletungsten.engine.ball;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;

import static org.junit.jupiter.api.Assertions.*;

class PitchConditionTest {

    @Test
    void aFreshPitchHelpsTheSeamers() {
        assertEquals(new PitchCondition("Fresh pitch", "Movement for the seamers, little turn, true bounce."),
                PitchCondition.of(PitchAttributes.FRESH));
    }

    @Test
    void aWornPitchTurnsAndBouncesUnevenly() {
        assertEquals(new PitchCondition("Worn pitch", "Little seam movement, turn for the spinners, uneven bounce."),
                PitchCondition.of(PitchAttributes.WORN));
    }

    @Test
    void aMidwayPitchOffersNothingMuch() {
        assertEquals(new PitchCondition("Used pitch", "Nothing much either way for bat or ball."),
                PitchCondition.of(PitchAttributes.MIDWAY));
    }

    @Test
    void aBalancedPitchWithoutCracksReadsAsBefore() {
        assertEquals(PitchCondition.of(PitchAttributes.FRESH),
                PitchCondition.of(PitchSurface.NEUTRAL, PitchAttributes.FRESH, 0));
        assertEquals("", PitchCondition.report(PitchType.BALANCED));
    }

    @Test
    void theTypeIsNamedAndWearIsJudgedAgainstIt() {
        PitchSurface road = new PitchSurface(PitchType.ROAD, List.of());

        PitchCondition condition = PitchCondition.of(road, PitchType.ROAD.at(1, 5), 1);

        assertEquals("Worn pitch", condition.name());
        assertTrue(condition.detail().startsWith("A road. "), condition.detail());
        assertEquals(" The pitch is a road.", PitchCondition.report(PitchType.ROAD));
    }

    @Test
    void cracksAreDescribedOnceTheyOpen() {
        PitchArea area = new PitchArea(new PitchSpot(6, 0), 1, 5);
        PitchFeature atA = new PitchFeature.Crack(End.A, area);
        PitchSurface one = new PitchSurface(PitchType.BALANCED,
                List.of(atA, new PitchFeature.LowPatch(End.B, area)));
        PitchSurface two = new PitchSurface(PitchType.BALANCED,
                List.of(atA, new PitchFeature.Crack(End.B, area)));

        assertFalse(PitchCondition.of(one, PitchAttributes.FRESH, 0).detail().contains("crack"));
        assertTrue(PitchCondition.of(one, PitchAttributes.WORN, 0.8).detail()
                .endsWith(" A crack has opened up at one end."));
        assertTrue(PitchCondition.of(two, PitchAttributes.WORN, 0.8).detail()
                .endsWith(" Cracks have opened up at both ends."));
    }

    @Test
    void aPreviewSaysWhatThePitchOffersAtFirstAndAsItWears() {
        assertEquals("A green seamer. Expect movement for the seamers, little turn and true bounce at first, then"
                        + " uneven bounce as it wears.",
                PitchCondition.preview(new PitchSurface(PitchType.GREEN_SEAMER, List.of()), MatchType.TEST.getDays()));
    }

    @Test
    void aBalancedPitchInADayOffersLittleEitherWay() {
        assertEquals("A good, even pitch. Expect nothing much either way for bat or ball.",
                PitchCondition.preview(PitchSurface.NEUTRAL, 1));
    }

    @Test
    void aPreviewWarnsOfCracksToCome() {
        PitchArea area = new PitchArea(new PitchSpot(6, 0), 1, 5);
        PitchFeature crack = new PitchFeature.Crack(End.A, area);
        PitchFeature patch = new PitchFeature.LowPatch(End.B, area);

        assertTrue(PitchCondition.preview(new PitchSurface(PitchType.DUSTBOWL, List.of(crack, crack, patch)), 4)
                .endsWith(" Cracks are likely to open as it dries."));
        assertTrue(PitchCondition.preview(new PitchSurface(PitchType.ROAD, List.of(crack, patch)), 4)
                .endsWith(" A crack is likely to open as it dries."));
        assertFalse(PitchCondition.preview(new PitchSurface(PitchType.BALANCED, List.of(patch)), 4).contains("rack"),
                "a low patch can't be seen, so isn't mentioned");
    }
}
