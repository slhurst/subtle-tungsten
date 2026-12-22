package org.merrihurst.subtletungsten.league.cricket.records;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class SplitsTest {

    private static final Fixture FOUR_DAY = new Fixture(1, 2030, 1, CricketFormats.FOUR_DAY, CountyPyramid.ONE, 0,
            3, 4, false);
    private static final Fixture T20 = new Fixture(2, 2030, 1, CricketFormats.T20, CountyPyramid.ONE, 0, 3, 4, false);

    private static FixtureResult result(Fixture fixture, PlayerPerformance... performances) {
        return new FixtureResult(fixture.id(), Outcome.DRAW.between(3, 4), List.of(performances), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
    }

    /** Opened in the first innings and came in at three in the third; bowled in the second. */
    private static final CricketFigures TEST_MATCH = new CricketFigures(2, 1, 130, 200, 90, 60, 35, 2, 2, 0, 0, 35,
            List.of(new CricketFigures.Knock(1, 1, 90, 140, true), new CricketFigures.Knock(3, 3, 40, 60, false)),
            List.of(new CricketFigures.Spell(2, 60, 35, 2)), PitchType.DUSTBOWL);

    private static final Splits SPLITS = Splits.EMPTY.after(List.of(FOUR_DAY, T20), Map.of(
            1L, result(FOUR_DAY, new PlayerPerformance(7, 3, TEST_MATCH)),
            2L, result(T20, new PlayerPerformance(7, 3, new CricketFigures(1, 1, 20, 12, 20, 0, 0, 0, 0, 0, 0, null,
                    List.of(new CricketFigures.Knock(1, 1, 20, 12, true)), List.of(), PitchType.ROAD)))));

    @Test
    void eachInningsIsCountedAtItsPlaceAndInItsInningsOfTheMatch() {
        List<Splits.Line> positions = SPLITS.of(7, CricketFormats.FOUR_DAY, Splits.Kind.POSITION);
        assertEquals(List.of(1, 3), positions.stream().map(Splits.Line::index).toList());
        assertEquals(90.0, positions.getFirst().battingAverage());
        assertNull(positions.get(1).battingAverage(), "not out");
        List<Splits.Line> innings = SPLITS.of(7, CricketFormats.FOUR_DAY, Splits.Kind.INNINGS);
        assertEquals(List.of(1, 2, 3), innings.stream().map(Splits.Line::index).toList());
        assertEquals(60, innings.get(1).ballsBowled());
        assertEquals(0, innings.get(1).innings(), "the second innings was only bowled in");
        assertEquals(17.5, innings.get(1).bowlingAverage());
        assertEquals(3.5, innings.get(1).economy());
    }

    @Test
    void theWholeMatchIsCountedOnItsPitch() {
        Splits.Line pitch = SPLITS.of(7, CricketFormats.FOUR_DAY, Splits.Kind.PITCH).getFirst();
        assertEquals(PitchType.DUSTBOWL, pitch.pitch());
        assertEquals(new Splits.Line(CricketFormats.FOUR_DAY, Splits.Kind.PITCH, PitchType.DUSTBOWL.ordinal(), 2, 1,
                130, 200, 90, 60, 35, 2), pitch);
        assertEquals(65.0, pitch.strikeRate());
    }

    @Test
    void anotherMatchAddsToTheSameLines() {
        Splits twice = SPLITS.after(List.of(FOUR_DAY), Map.of(1L, result(FOUR_DAY,
                new PlayerPerformance(7, 3, TEST_MATCH))));
        Splits.Line opening = twice.of(7, CricketFormats.FOUR_DAY, Splits.Kind.POSITION).getFirst();
        assertEquals(2, opening.innings());
        assertEquals(180, opening.runs());
        assertEquals(90, opening.highScore());
        assertEquals(List.of(1, 3), twice.of(7, CricketFormats.FOUR_DAY, Splits.Kind.POSITION).stream()
                .map(Splits.Line::index).toList());
    }

    @Test
    void theFormatsAreKeptApartAndInOrder() {
        assertEquals(List.of(CricketFormats.FOUR_DAY, CricketFormats.T20), SPLITS.formats(7));
        assertEquals(20, SPLITS.of(7, CricketFormats.T20, Splits.Kind.POSITION).getFirst().runs());
        assertEquals(List.of(), SPLITS.formats(8));
    }

    @Test
    void figuresWithoutTheirInningsAddNothing() {
        // As a fixture of the pre-history, or a test's stand-in for the cricket, gives
        Splits same = SPLITS.after(List.of(FOUR_DAY, T20), Map.of(1L, result(FOUR_DAY,
                new PlayerPerformance(7, 3, new CricketFigures(1, 0, 50, 60, 50, 0, 0, 0, 0, 0, 0)))));
        assertSame(SPLITS, same);
        assertSame(SPLITS, SPLITS.after(List.of(FOUR_DAY), Map.of()));
    }

    @Test
    void thoseWhoHaveGoneAreDropped() {
        assertSame(SPLITS, SPLITS.among(Set.of(7, 8)));
        assertEquals(Splits.EMPTY, SPLITS.among(Set.of(8)));
    }

    @Test
    void aCareerSplitsEachDaysResultsAndForgetsThoseWhoHaveGone() {
        Career career = Worlds.founded();
        int player = career.market().players().getFirst().id();
        Career played = Records.after(career, List.of(FOUR_DAY),
                Map.of(1L, result(FOUR_DAY, new PlayerPerformance(player, 3, TEST_MATCH))));
        assertEquals(List.of(CricketFormats.FOUR_DAY), played.extension(Splits.EXTENSION).formats(player));

        Career gone = played.withExtension(Splits.EXTENSION, new Splits(Map.of(-1, List.of(
                SPLITS.of(7, CricketFormats.T20, Splits.Kind.POSITION).getFirst()))));
        assertEquals(Splits.EMPTY, Records.remembering(gone, gone).extension(Splits.EXTENSION));
    }

    @Test
    void thePitchTypesKeepTheOrderTheirSplitsAreSavedIn() {
        assertEquals(List.of(PitchType.BALANCED, PitchType.GREEN_SEAMER, PitchType.DUSTBOWL, PitchType.ROAD),
                List.of(PitchType.values()));
    }
}
