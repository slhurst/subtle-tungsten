package org.merrihurst.subtletungsten.web.controller;

import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Records;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerRecordsControllerTest {

    @Test
    void theRecordsAndTheClubsLeadersAreShown() {
        Career career = Records.found(Worlds.endOfFirstSeason());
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
