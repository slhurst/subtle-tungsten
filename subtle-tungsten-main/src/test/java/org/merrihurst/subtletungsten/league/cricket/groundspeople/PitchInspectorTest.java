package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.league.cricket.rules.Rule;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PitchInspectorTest {

    private static Fixture fixture(CompetitionFormat format) {
        return new Fixture(1, 1990, 5, format, CountyPyramid.ONE, 0, 7, 8, false);
    }

    private static FixtureResult result(Outcome outcome, int days, InningsScore... innings) {
        return new FixtureResult(1, outcome.between(7, 8), List.of(), "", days,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings)));
    }

    private static InningsScore innings(int runs, int wickets) {
        return new InningsScore(7, runs, wickets, 200, false, List.of(), List.of());
    }

    @Test
    void aFourDayMatchWonInsideTwoDaysOnAPreparedPitchCostsTheHomeClub() {
        assertEquals(Optional.of(new PointsDeduction(7, PitchInspector.FOUR_DAY_POINTS, PitchInspector.REASON)),
                PitchInspector.inspect(fixture(CricketFormats.FOUR_DAY), result(Outcome.AWAY_WIN, 2),
                        PitchType.DUSTBOWL, 0));
        assertEquals(Optional.empty(), PitchInspector.inspect(fixture(CricketFormats.FOUR_DAY),
                result(Outcome.HOME_WIN, 3), PitchType.DUSTBOWL, 0));
        // A washout isn't the pitch's fault
        assertEquals(Optional.empty(), PitchInspector.inspect(fixture(CricketFormats.FOUR_DAY),
                result(Outcome.DRAW, 1), PitchType.GREEN_SEAMER, 0));
    }

    @Test
    void aSecondOffenceCostsTwiceAsMuch() {
        assertEquals(2 * PitchInspector.FOUR_DAY_POINTS, PitchInspector.inspect(fixture(CricketFormats.FOUR_DAY),
                result(Outcome.HOME_WIN, 2), PitchType.GREEN_SEAMER, 1).orElseThrow().points());
        assertEquals(2 * PitchInspector.LIMITED_OVERS_POINTS, PitchInspector.inspect(fixture(CricketFormats.T20),
                result(Outcome.HOME_WIN, 1, innings(80, 10)), PitchType.ROAD, 3).orElseThrow().points());
    }

    @Test
    void aLimitedOversFirstInningsBowledOutCheaplyIsLookedAt() {
        assertEquals(PitchInspector.LIMITED_OVERS_POINTS, PitchInspector.inspect(fixture(CricketFormats.ONE_DAY),
                result(Outcome.HOME_WIN, 1, innings(140, 10)), PitchType.DUSTBOWL, 0).orElseThrow().points());
        assertEquals(Optional.empty(), PitchInspector.inspect(fixture(CricketFormats.ONE_DAY),
                result(Outcome.HOME_WIN, 1, innings(140, 9)), PitchType.DUSTBOWL, 0));
        assertEquals(Optional.empty(), PitchInspector.inspect(fixture(CricketFormats.T20),
                result(Outcome.HOME_WIN, 1, innings(120, 10)), PitchType.DUSTBOWL, 0));
        assertEquals(Optional.empty(), PitchInspector.inspect(fixture(CricketFormats.T20),
                result(Outcome.HOME_WIN, 1), PitchType.DUSTBOWL, 0));
    }

    @Test
    void theLeaguesRulesSayHowManyPointsAPoorPitchCosts() {
        SeasonRules harsh = SeasonRules.STANDARD.with(Rule.PITCH_PENALTY, 12);
        assertEquals(12, PitchInspector.inspect(fixture(CricketFormats.FOUR_DAY), result(Outcome.HOME_WIN, 2),
                PitchType.GREEN_SEAMER, 0, harsh).orElseThrow().points());
        assertEquals(6, PitchInspector.inspect(fixture(CricketFormats.T20),
                result(Outcome.HOME_WIN, 1, innings(80, 10)), PitchType.ROAD, 1, harsh).orElseThrow().points());
    }

    @Test
    void aBalancedPitchAndACupTieAreNeverMarkedDown() {
        assertEquals(Optional.empty(), PitchInspector.inspect(fixture(CricketFormats.FOUR_DAY),
                result(Outcome.AWAY_WIN, 1), PitchType.BALANCED, 0));
        Fixture cup = new Fixture(2, 1990, 5, CricketFormats.ONE_DAY, null, 1, 7, 8, false);
        assertEquals(Optional.empty(), PitchInspector.inspect(cup, result(Outcome.HOME_WIN, 1, innings(60, 10)),
                PitchType.DUSTBOWL, 0));
    }
}
