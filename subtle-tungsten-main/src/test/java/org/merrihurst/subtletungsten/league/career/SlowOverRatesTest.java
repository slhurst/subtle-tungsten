package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.WeeklyOverRates;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.league.cricket.FixturePlayer;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A Championship side that bowls its overs too slowly is docked a point for each over it was short.
 */
class SlowOverRatesTest {

    /**
     * Quick fixtures, in which every Championship home side is two overs short and every away side keeps up.
     */
    private static final class SlowHosts implements FixturePlayer {
        private final QuickFixtures quick = new QuickFixtures();

        @Override
        public PlayedFixture play(FixtureSetup setup) {
            PlayedFixture quick = this.quick.play(setup);
            if (!CricketFormats.FOUR_DAY.equals(setup.fixture().format()) || setup.fixture().isCup()) {
                return quick;
            }
            FixtureResult r = quick.result();
            ScoreSummary card = ScoreSummary.of(r);
            return new PlayedFixture(new FixtureResult(r.fixtureId(), r.classification(), r.performances(), r.summary(),
                    r.daysPlayed(), new ScoreSummary(card.home(), card.away(), card.innings(), 2, 0)), quick.injured());
        }
    }

    @Test
    void aSlowSideIsDockedAPointForEachOverItWasShort() {
        CareerEngine engine = Worlds.over(new SlowHosts());
        Career career = Worlds.founded();
        int season = career.season();
        while (career.competition().deductions().stream()
                .noneMatch(d -> WeeklyOverRates.REASON.equals(d.deduction().reason()))) {
            Advance advance = engine.advance(career, _ -> Optional.empty(), 1);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = engine.simulateOwn(career, own.fixture().id());
            }
            assertEquals(season, career.season(), "a season without a slow over rate");
        }
        List<SeasonDeduction> docked = career.competition().deductions().stream()
                .filter(d -> WeeklyOverRates.REASON.equals(d.deduction().reason())).toList();
        Career played = career;
        docked.forEach(d -> {
            assertEquals(season, d.season());
            assertEquals(2, d.deduction().points());
            // Only the home sides were slow
            assertTrue(played.competition().fixtures().stream().anyMatch(f -> Sides.home(f) == d.deduction().clubId()
                    && CricketFormats.FOUR_DAY.equals(f.format())));
        });
        assertTrue(career.news().stream().anyMatch(n -> n.text().endsWith("docked 2 points for a slow over rate")));
    }

    @Test
    void aSideThatKeptUpLosesNothing() {
        assertEquals(0, new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of()).homeOversShort());
        assertThrows(IllegalArgumentException.class,
                () -> new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(), -1, 0));
    }
}
