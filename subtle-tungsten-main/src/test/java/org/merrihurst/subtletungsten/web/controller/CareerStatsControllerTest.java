package org.merrihurst.subtletungsten.web.controller;

import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerStatsControllerTest {

    private static final SquadDesk SQUAD = new SquadDesk(Worlds.CLUBS);

    private static CareerStatsController.StatsPage page(Career career, String competition, String format) {
        return CareerStatsController.page(career, Worlds.CLUBS, SQUAD, competition, format);
    }

    @Test
    void aPlayedSeasonShowsTheSquadAndItsDivisionsLeaders() {
        Career career = Worlds.endOfFirstSeason();
        CareerStatsController.StatsPage page = page(career, null, null);

        assertTrue(page.squad().anyBatters());
        assertTrue(page.squad().anyBowlers());
        assertEquals(career.competition().divisions().get(career.userClub().orElseThrow()).label(),
                page.competition());
        assertEquals("Most runs", page.boards().getFirst().title());
        assertEquals(CareerStatsController.LEADERS, page.boards().getFirst().leaders().size());

        String html = render(page);
        assertTrue(html.contains(page.squad().batters().getFirst().name()), html);
        assertTrue(html.contains(page.squad().clubName() + " in " + career.season()), html);
        assertTrue(html.contains(page.boards().getFirst().leaders().getFirst().value()), html);
        assertFalse(html.contains("No matches played yet"), html);
    }

    @Test
    void theCupAndAFormatCanBeChosen() {
        CareerStatsController.StatsPage page = page(Worlds.endOfFirstSeason(), "CUP", "T20");

        assertEquals("Challenge Cup", page.competition());
        assertEquals("/career/stats?competition=CUP&format=T20",
                page.formats().stream().filter(CareerStatsController.Choice::selected).findFirst().orElseThrow()
                        .href());
    }

    @Test
    void aNewCareerHasNothingToShowYet() {
        CareerStatsController.StatsPage page = page(Worlds.founded(), "ONE", "");

        assertFalse(page.squad().anyBatters());
        assertTrue(page.boards().stream().allMatch(CareerStatsController.LeaderBoard::empty));
        assertTrue(render(page).contains("No matches played yet"));
    }

    @Test
    void anUnknownCompetitionOrFormatIsRefused() {
        Career career = Worlds.founded();
        assertThrows(ResponseStatusException.class, () -> page(career, "SIX", null));
        assertThrows(ResponseStatusException.class, () -> page(career, null, "T10"));
    }

    private static String render(CareerStatsController.StatsPage page) {
        Mustache.Compiler compiler = Mustache.compiler().defaultValue("")
                .withLoader(CareerStatsControllerTest::template);
        return compiler.loadTemplate("careerStats").execute(PageModel.of(page));
    }

    private static Reader template(String name) {
        InputStream in = Objects.requireNonNull(
                CareerStatsControllerTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }
}
