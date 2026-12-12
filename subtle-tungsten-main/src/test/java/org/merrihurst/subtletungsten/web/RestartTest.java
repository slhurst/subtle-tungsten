package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.Application;
import org.merrihurst.subtletungsten.match.InningsView;
import org.merrihurst.subtletungsten.match.MatchCommand;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A browser gets back to its match after the app restarts, even part way through an over.
 */
class RestartTest {

    @TempDir
    Path directory;

    private ConfigurableApplicationContext start() {
        return SpringApplication.run(Application.class, "--server.port=0",
                "--subtletungsten.matches-db=" + directory.resolve("matches.db"));
    }

    private static String mainMenu(ConfigurableApplicationContext app, UUID client)
            throws IOException, InterruptedException {
        String port = app.getEnvironment().getProperty("local.server.port");
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/"))
                .header("Cookie", ClientSession.CLIENT_ID_COOKIE + "=" + client)
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body();
    }

    /**
     * @return a Test in which the user's side is batting, which the toss only allows if the user wins it or the
     * opposition chooses to bowl
     */
    private static long matchWithTheUserBatting(MatchSetup setup, TeamRepository teams, UUID client) {
        Team you = teams.getTeamByName("eng2016");
        Team them = teams.getTeamByName("sa2016");
        for (int attempt = 0; attempt < 100; attempt++) {
            Match match = setup.createMatch(client, you, them, MatchType.TEST);
            Toss toss = setup.toss(client, match.id(), Toss.Coin.HEADS).toss();
            if (toss.battingFirst() == null || toss.battingFirst().equals(you)) {
                setup.startInnings(client, match.id(), you.id(), them.id());
                return match.id();
            }
        }
        return fail("The user's side never got to bat");
    }

    private static InningsView view(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply).view();
    }

    @Test
    void aPartOverCanBeCarriedOnAfterARestart() throws Exception {
        UUID client = UUID.randomUUID();
        long id;
        InningsView before;
        try (ConfigurableApplicationContext app = start()) {
            MatchService service = app.getBean(MatchService.class);
            id = matchWithTheUserBatting(app.getBean(MatchSetup.class), app.getBean(TeamRepository.class), client);
            before = view(service.handle(client, id, null, new MatchCommand.State()));
            // A wicket stops the over until the user chooses who goes in
            for (int over = 0; over < 400 && before.batterChoices().isEmpty(); over++) {
                before = view(service.handle(client, id, before.position(), new MatchCommand.NextOver()));
            }
            assertFalse(before.batterChoices().isEmpty(), "a wicket should have fallen");
        }

        try (ConfigurableApplicationContext app = start()) {
            MatchService service = app.getBean(MatchService.class);
            assertTrue(mainMenu(app, client).contains("England 2016"), "the main menu should list the match");

            InningsView after = view(service.handle(client, id, null, new MatchCommand.State()));
            assertEquals(before.position(), after.position());
            assertEquals(before.scorecard(), after.scorecard());
            assertEquals(before.thisOver(), after.thisOver());
            assertEquals(before.batterChoices(), after.batterChoices());

            MatchService.Reply reply = service.handle(client, id, after.position(), new MatchCommand.NextBatter(after.batterChoices().getFirst().name(), null));
            assertTrue(view(reply).position().ball() >= after.position().ball());
        }
    }
}
