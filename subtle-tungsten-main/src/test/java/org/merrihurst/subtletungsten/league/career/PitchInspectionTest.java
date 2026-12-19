package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Groundspeople;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.FixturePlayer;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.PitchInspector;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Asking for dustbowls every week isn't free: on fixtures where the match is over too soon, the inspector docks points.
 */
class PitchInspectionTest {

    /**
     * Quick fixtures, but on a dustbowl the home side's spinners win a four-day match in two days and bowl the first
     * innings of a limited-overs one out cheaply.
     */
    private static final class Dustbowls implements FixturePlayer {
        private final QuickFixtures quick = new QuickFixtures();

        @Override
        public PlayedFixture play(FixtureSetup setup) {
            PlayedFixture quick = this.quick.play(setup);
            PitchType pitch = FixtureSimulator.surfaceOf(setup.pitchLeaning(), setup.groundkeeping(),
                    setup.pitchRequest(), setup.groundsperson(), setup.seed()).type();
            if (pitch != PitchType.DUSTBOWL) {
                return quick;
            }
            FixtureResult result = quick.result();
            boolean fourDay = CricketFormats.FOUR_DAY.equals(setup.fixture().format());
            InningsScore collapse = new InningsScore(Sides.away(setup.fixture()), 90, 10, 150, false, List.of(),
                    List.of());
            return new PlayedFixture(new FixtureResult(result.fixtureId(), Outcome.HOME_WIN.classify(setup.fixture()),
                    result.performances(), "Spun out", fourDay ? 2 : 1,
                    new ScoreSummary(ScoreSummary.of(result).home(), ScoreSummary.of(result).away(),
                            List.of(collapse))),
                    quick.injured());
        }
    }

    @Test
    void aSeasonOfRequestedDustbowlsCostsPoints() {
        CareerEngine engine = Worlds.over(new Dustbowls());
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        for (CompetitionFormat format : CricketFormats.ALL) {
            career = Groundspeople.askStanding(career, club, format, PitchType.DUSTBOWL);
        }
        int season = career.season();
        while (career.week() < Weekly.SEASON_WEEKS) {
            Advance advance = engine.advance(career, UserEvents.NONE, 1);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = engine.simulateOwn(career, own.fixture().id());
            }
        }

        List<SeasonDeduction> docked = career.competition().deductions().stream()
                .filter(d -> d.season() == season && d.deduction().clubId() == club).toList();
        assertTrue(docked.size() >= 2, docked.toString());
        docked.forEach(d -> assertEquals(PitchInspector.REASON, d.deduction().reason()));
        // The first offence costs the least; the rest twice as much
        int first = docked.getFirst().deduction().points();
        assertTrue(first == PitchInspector.FOUR_DAY_POINTS || first == PitchInspector.LIMITED_OVERS_POINTS);
        docked.subList(1, docked.size()).forEach(d -> assertTrue(d.deduction().points() == 2
                * PitchInspector.FOUR_DAY_POINTS || d.deduction().points() == 2 * PitchInspector.LIMITED_OVERS_POINTS));
        int total = docked.stream().mapToInt(d -> d.deduction().points()).sum();
        // And the table takes them off
        assertEquals(total, Tables.of(career, career.competition().divisions().get(club)).standings().stream()
                .filter(s -> s.clubId() == club).findFirst().orElseThrow().deducted());
        assertTrue(career.news().stream().anyMatch(n -> n.text().contains("pitch inspector")), "it's news");
    }
}
