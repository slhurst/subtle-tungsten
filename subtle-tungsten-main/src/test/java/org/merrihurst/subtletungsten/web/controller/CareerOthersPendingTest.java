package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Mustache shows nothing for a missing key, so each page that says results are still coming in is checked to be told.
 */
class CareerOthersPendingTest {

    private final UUID client = UUID.randomUUID();
    private final ClientSession session = mock(ClientSession.class);
    private final CareerService careers = mock(CareerService.class);

    private void results(Career career) {
        when(session.clientId(any(), any())).thenReturn(client);
        when(careers.career(client)).thenReturn(Optional.of(career));
        when(careers.pending(client)).thenReturn(Optional.empty());
        when(careers.othersPending(client)).thenReturn(true);
    }

    private static void assertSaysSo(ModelAndView page) throws IOException {
        assertEquals(true, page.getModel().get("othersPending"), page.getViewName());
        try (InputStream template = Objects.requireNonNull(CareerOthersPendingTest.class
                .getResourceAsStream("/templates/" + page.getViewName() + ".mustache"))) {
            assertTrue(new String(template.readAllBytes(), StandardCharsets.UTF_8)
                    .contains("{{> partials/othersPending}}"), page.getViewName());
        }
    }

    @Test
    void theHubTablesAndFixturesSayWhenResultsAreStillComingIn() throws IOException {
        results(Worlds.founded());

        assertSaysSo(new CareerHubController(session, careers, Worlds.CLUBS, new org.merrihurst.subtletungsten.league.career.SquadDesk(Worlds.CLUBS)).hub(null, null, null));
        assertSaysSo(new CareerTablesController(session, careers, Worlds.CLUBS).tables(null, null, null));
        assertSaysSo(new CareerFixturesController(session, careers, Worlds.CLUBS, null).fixtures(null, null, null, null));
    }
}
