package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HighlightChoiceTest {

    private final Player batter = new Player("Batter", new BattingAttributes(50), new BowlingAttributes(50), false);

    private static final Moment RESULT = new Moment(Moment.Kind.RESULT, 90);

    @Test
    void whatThePageCannotSayIsTheDefault() {
        assertEquals(HighlightChoice.DEFAULT, HighlightChoice.parse(null, null, null));
        assertEquals(HighlightChoice.DEFAULT, HighlightChoice.parse("OFF", "EVERYTHING", "0"));
        assertEquals(HighlightChoice.DEFAULT, HighlightChoice.parse("x", "", "-1"));
        assertEquals(HighlightChoice.DEFAULT, HighlightChoice.parse(null, null, "999"));
        assertEquals(new HighlightChoice(MomentThreshold.EVERY_WICKET_AND_SIX, HighlightChoice.Kinds.BOUNDARIES, 2),
                HighlightChoice.parse("EVERY_WICKET_AND_SIX", "BOUNDARIES", "2"));
        assertEquals(HighlightChoice.DEFAULT, HighlightChoice.parse(null, null, null, " ", "ENDLESS"));
        assertEquals(new HighlightChoice(HighlightChoice.Size.BIGGEST, HighlightChoice.Kinds.TURNING_POINTS, null,
                "Batter", HighlightChoice.Length.LONG), HighlightChoice.parse("BIGGEST", "TURNING_POINTS", null,
                "Batter", "LONG"));
    }

    @Test
    void theInningsPagesSettingIsASizeOfReel() {
        assertEquals(HighlightChoice.Size.BIG_MOMENTS, HighlightChoice.Size.of(MomentThreshold.OFF));
        assertEquals(HighlightChoice.Size.BIG_MOMENTS, HighlightChoice.Size.of(null));
        assertEquals(HighlightChoice.Size.EVERY_WICKET_AND_SIX,
                HighlightChoice.Size.of(MomentThreshold.EVERY_WICKET_AND_SIX));
        assertTrue(HighlightChoice.parse("BIGGEST", null, null).lets(RESULT));
        assertFalse(HighlightChoice.parse("BIGGEST", null, null).lets(new Moment(Moment.Kind.MILESTONE, 75)),
                "a fifty isn't one of the biggest");
    }

    @Test
    void aPlayerChosenIsInEveryMomentOfTheirs() {
        Player bowler = new Player("Bowler", new BattingAttributes(50), new BowlingAttributes(50), false);
        Player fielder = new Player("Fielder", new BattingAttributes(50), new BowlingAttributes(50), false);
        BallResult caught = new BallResult(0, true, batter, WicketType.CAUGHT, fielder, null);
        BallResult six = new BallResult(6, false, batter, null);
        for (String name : new String[]{"Batter", "Bowler", "Fielder"}) {
            assertTrue(HighlightChoice.parse(null, null, null, name, null).takes(1, RESULT, caught, bowler), name);
        }
        assertFalse(HighlightChoice.parse(null, null, null, "Fielder", null).takes(1, RESULT, six, bowler));
        assertTrue(HighlightChoice.Kinds.TURNING_POINTS.takes(new Moment(Moment.Kind.SWING, 75), six));
        assertFalse(HighlightChoice.Kinds.TURNING_POINTS.takes(new Moment(Moment.Kind.SIX, 45), six));
    }

    @Test
    void aChoiceMadeInCodeIsTidiedAsOneFromThePage() {
        assertEquals(HighlightChoice.DEFAULT, new HighlightChoice(null, null, 0));
        assertEquals(HighlightChoice.DEFAULT, new HighlightChoice(MomentThreshold.OFF, HighlightChoice.Kinds.ALL, null));
    }

    @Test
    void aKindIsJudgedByTheBallAsWellAsItsMoment() {
        BallResult winningSix = new BallResult(6, false, batter, null);
        BallResult lastWicket = new BallResult(0, true, batter, WicketType.BOWLED);
        BallResult wide = BallResult.extra(Extra.WIDE, 4, batter);
        assertTrue(HighlightChoice.Kinds.BOUNDARIES.takes(RESULT, winningSix));
        assertFalse(HighlightChoice.Kinds.BOUNDARIES.takes(RESULT, wide), "four wides weren't hit");
        assertTrue(HighlightChoice.Kinds.WICKETS.takes(RESULT, lastWicket));
        assertFalse(HighlightChoice.Kinds.WICKETS.takes(RESULT, winningSix));
        assertTrue(HighlightChoice.Kinds.WICKETS.takes(new Moment(Moment.Kind.REVIEW, 70), winningSix),
                "a review is a chance of a wicket, whatever came of it");
        assertTrue(HighlightChoice.Kinds.MILESTONES.takes(RESULT, lastWicket));
        assertTrue(HighlightChoice.Kinds.MILESTONES.takes(new Moment(Moment.Kind.MILESTONE, 75), winningSix));
        assertFalse(HighlightChoice.Kinds.MILESTONES.takes(new Moment(Moment.Kind.SIX, 45), winningSix));
        assertTrue(HighlightChoice.Kinds.ALL.takes(new Moment(Moment.Kind.DROPPED, 45), winningSix));
    }

    @Test
    void anInningsChosenLeavesOutTheOthers() {
        BallResult six = new BallResult(6, false, batter, null);
        HighlightChoice second = new HighlightChoice(MomentThreshold.BIG_MOMENTS, HighlightChoice.Kinds.ALL, 2);
        assertTrue(second.takes(2, RESULT, six, batter));
        assertFalse(second.takes(1, RESULT, six, batter));
        assertTrue(HighlightChoice.DEFAULT.takes(1, RESULT, six, batter));
    }
}
