package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.MatchCommand;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.persistence.SqliteMatchStore;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.web.controller.MainController;
import org.merrihurst.subtletungsten.web.controller.SingleMatchMode;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * The pages of a match that can't be saved warn the user.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "subtletungsten.save-failure-alert-threshold=1")
// Single matches are only offered under their profile
@ActiveProfiles(SingleMatchMode.PROFILE)
class SaveWarningPagesTest {

    // The warning as it appears in a page, where the apostrophe is escaped
    private static final String WARNING = "being saved, so recent play will be lost if the app restarts";
    private static final String HIDDEN = "<div id=\"saveWarning\" class=\"alert alert-warning hidden\"";
    private static final String SHOWN = "<div id=\"saveWarning\" class=\"alert alert-warning\"";

    @TempDir
    static Path directory;

    @DynamicPropertySource
    static void matchesDatabase(DynamicPropertyRegistry registry) {
        registry.add("subtletungsten.matches-db", () -> directory.resolve("matches.db").toString());
    }

    /**
     * Saves on the thread that asks for them, so that none is left waiting when a test moves the file. The app's
     * workers would otherwise go on writing after a test has finished, and one that ran while the file was being put
     * back would open a new, empty database where it belongs, which the next test can't load its client from.
     * <p>
     * The app's own saver is still created, but sits idle as long as everything that saves takes a {@code MatchSaver}
     * by type, as {@code MatchService} and {@code IdleClientEvictor} do, and so gets this one.
     */
    @TestConfiguration
    static class SavesAsTheyHappen {
        @Bean
        @Primary
        MatchSaver savesOnTheCallersThread(MatchStore store,
                                           @Value("${subtletungsten.save-failure-alert-threshold}") int alertThreshold) {
            return new MatchSaver(store, alertThreshold, Runnable::run);
        }
    }

    @MockitoBean
    CoinToss coin;

    @Autowired
    SqliteMatchStore store;

    @BeforeEach
    void fixTheCoin() {
        when(coin.flip()).thenReturn(Toss.Coin.HEADS);
    }

    private static Path file() {
        return directory.resolve("matches.db");
    }

    private static Path putAside() {
        return directory.resolve("matches.db.aside");
    }

    /**
     * Puts a directory where the database was, so that nothing can be written to it. It's done once the client's
     * matches have been loaded, as a client whose matches can't be loaded can't play at all. A bean that failed instead
     * would be picked up by the other tests' applications, which scan the test classes too. The store is closed first,
     * as its open connection would otherwise carry on writing to the file that was moved.
     */
    private void breakTheDatabase() throws IOException {
        store.close();
        Files.move(file(), putAside());
        Files.createDirectory(file());
    }

    /**
     * Puts the database back, as the tests share the application, and the next test's client must be loaded from it.
     */
    @AfterEach
    void mendTheDatabase() throws IOException {
        if (Files.isDirectory(file())) {
            store.close();
            Files.delete(file());
            Files.move(putAside(), file());
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    TeamRepository teamRepository;

    @Autowired
    MatchService matchService;

    @Autowired
    MatchSetup matchSetup;

    @Autowired
    MainController controller;

    private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private String send(HttpRequest.Builder request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private String get(String path) throws IOException, InterruptedException {
        return send(request(path));
    }

    private String post(String path, String form) throws IOException, InterruptedException {
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    @Test
    void thePagesOfAMatchThatIsntBeingSavedSaySo() throws Exception {
        assertFalse(get("/").contains(WARNING), "there's no match to warn about");
        breakTheDatabase();

        String players = teamRepository.getSquadById(1).defaultTeam().players().stream().map(Player::name)
                .map(name -> "&players=" + URLEncoder.encode(name, StandardCharsets.UTF_8))
                .collect(Collectors.joining());
        String tossPage = post("/selectXI", "team1=1&team2=2&type=TEST" + players);
        assertTrue(tossPage.contains(SHOWN) && tossPage.contains(WARNING), tossPage);

        String toss = post("/toss", "matchId=1&call=heads");
        assertTrue(toss.contains("\"saveWarning\":\"This match isn't being saved"), toss);

        String innings = post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1");
        assertTrue(innings.contains(SHOWN) && innings.contains(WARNING), innings);

        String menu = get("/");
        assertTrue(menu.contains("<strong><a class=\"alert-link\" href=\"/match?matchId=1\">"
                + "England 2016 v South Africa 2016</a>:</strong>") && menu.contains(WARNING),
                menu);
        assertFalse(menu.contains(HIDDEN));
    }

    @Test
    void thePagesAfterAnInningsCarryTheWarning() throws IOException {
        UUID client = UUID.randomUUID();
        matchService.matches(client);
        breakTheDatabase();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        request.setCookies(new Cookie(ClientSession.CLIENT_ID_COOKIE, client.toString()));
        Match match = matchSetup.createMatch(client, teamRepository.getTeamByName("eng2016"),
                teamRepository.getTeamByName("sa2016"), MatchType.TWENTY_OVER);
        long id = match.id();
        matchSetup.toss(client, id, Toss.Coin.HEADS);
        long you = match.playerTeam().id();
        long them = match.opposingTeam().id();

        playOut(client, id, you, them);
        Map<String, Object> between = new HashMap<>();
        assertEquals("betweenInnings", controller.showAfterInnings(id, false, request, new MockHttpServletResponse(), between).getViewName());
        assertNotNull(between.get("saveWarning"));

        playOut(client, id, them, you);
        Map<String, Object> result = new HashMap<>();
        assertEquals("endMatch", controller.showAfterInnings(id, false, request, new MockHttpServletResponse(), result).getViewName());
        assertNotNull(result.get("saveWarning"));

        Map<String, Object> menu = new HashMap<>();
        controller.home(request, new MockHttpServletResponse(), menu);
        assertEquals(1, ((List<?>) menu.get("unsaved")).size(), "finished matches are warned about too");
    }

    /**
     * Plays a T20 innings to its end, whichever side the user's is on.
     */
    private void playOut(UUID client, long id, long battingTeamId, long bowlingTeamId) {
        matchSetup.startInnings(client, id, battingTeamId, bowlingTeamId);
        MatchService.Reply reply = matchService.handle(client, id, null, new MatchCommand.State());
        for (int turn = 0; turn < 100 && reply instanceof MatchService.Reply.InPlay inPlay; turn++) {
            var view = inPlay.view();
            if (!view.batterChoices().isEmpty()) {
                reply = matchService.handle(client, id, view.position(), new MatchCommand.NextBatter(view.batterChoices().getFirst().name(), null));
            } else if (view.playerBatting()) {
                reply = matchService.handle(client, id, view.position(), new MatchCommand.NextOver());
            } else {
                reply = matchService.handle(client, id, view.position(), new MatchCommand.Bowl(view.controls().suggestedBowler()));
            }
        }
        assertInstanceOf(MatchService.Reply.InningsComplete.class, reply);
    }
}
