package org.merrihurst.subtletungsten.web.controller;

import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.league.cricket.records.Records;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerRecordsControllerTest {

    @Test
    void theRecordsAndTheClubsLeadersAreShown() {
        Career career = Worlds.withRecordsFromFigures(Worlds.endOfFirstSeason());
        CareerRecordsController.RecordsPage page = CareerRecordsController.page(career, Worlds.CLUBS, "MEN", "T20",
                null);

        assertFalse(page.runs().isEmpty());
        assertFalse(page.wickets().isEmpty());
        assertFalse(page.bests().getFirst().figure().isEmpty());
        String html = render(page);
        assertTrue(html.contains(page.runs().getFirst().name()), html);
        assertTrue(html.contains(page.bests().getFirst().who()), html);
    }

    @Test
    void aSidesRecordsItsRecordAgainstAnotherAndACompetitionsAreShown() {
        Career founded = Worlds.founded();
        Fixture fixture = founded.competition().fixtures().stream()
                .filter(f -> f.format().equals(CricketFormats.T20) && f.division() != null).findFirst().orElseThrow();
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        LeaguePlayer batter = founded.market().players().getFirst();
        InningsScore innings = new InningsScore(home, 201, 4, 120, false,
                List.of(new InningsScore.Batting(batter.id(), batter.name(), 101, 60, true)), List.of(),
                List.of(new InningsScore.Partnership(2, 150, batter.id(), batter.name(), 0, "Someone", false)));
        Career career = Records.after(founded, List.of(fixture), Map.of(fixture.id(), new FixtureResult(fixture.id(),
                Outcome.DRAW.classify(fixture), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings)))));

        CareerRecordsController.RecordsPage page = CareerRecordsController.page(career, Worlds.CLUBS, "MEN", "T20",
                home, away, null);

        assertEquals("101*", page.clubBests().stream().filter(b -> b.heading().equals("Highest scores")).findFirst()
                .orElseThrow().rows().getFirst().figure());
        assertEquals(batter.name(), page.seasonBests().getFirst().rows().getFirst().who());
        assertEquals("201 for 4, " + fixture.season(), page.fixture().getFirst().ours());
        assertEquals("–", page.fixture().getFirst().theirs());
        assertEquals(fixture.division().name(), page.competitionKey());
        assertTrue(page.competitionBests().stream().anyMatch(b -> !b.rows().isEmpty()));
        String html = render(page);
        assertTrue(html.contains("2nd wicket, v "), html);
        assertTrue(html.contains("id=\"fixtureRecords\""), html);
    }

    @Test
    void aNewCareerHasNoRecordsYet() {
        CareerRecordsController.RecordsPage page = CareerRecordsController.page(Worlds.founded(), Worlds.CLUBS, null,
                null, null);

        assertFalse(page.anyLeaders());
        assertFalse(page.anyChases());
        assertTrue(render(page).contains("Nobody has won batting last yet"));
    }

    @Test
    void anUnknownFormatIsRefused() {
        Career career = Worlds.founded();
        assertThrows(ResponseStatusException.class,
                () -> CareerRecordsController.page(career, Worlds.CLUBS, null, "T10", null));
    }

    private static String render(CareerRecordsController.RecordsPage page) {
        return Mustache.compiler().defaultValue("").withLoader(CareerRecordsControllerTest::template)
                .loadTemplate("careerRecords").execute(PageModel.of(page));
    }

    private static Reader template(String name) {
        InputStream in = Objects.requireNonNull(
                CareerRecordsControllerTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }
}
