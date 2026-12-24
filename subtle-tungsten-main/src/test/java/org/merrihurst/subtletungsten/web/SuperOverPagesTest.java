package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pages that take a tied match on to its super overs and back.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SuperOverPagesTest {

    @LocalServerPort
    int port;

    @Autowired
    MatchRepository matches;

    private final UUID client = UUID.randomUUID();
    private final Team you = Teams.numbered("You", 1, "You", (i, b) -> b.keeper(i == 1));
    private final Team them = Teams.numbered("Them", 2, "Them", (i, b) -> b.keeper(i == 1));

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        CookieManager cookies = new CookieManager();
        HttpCookie cookie = new HttpCookie(ClientSession.CLIENT_ID_COOKIE, client.toString());
        cookie.setPath("/");
        cookie.setVersion(0);
        cookies.getCookieStore().add(URI.create("http://localhost:" + port), cookie);
        return HttpClient.newBuilder().cookieHandler(cookies).followRedirects(HttpClient.Redirect.NORMAL).build()
                .send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)));
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    private long tied(TieBreak.Rule rule) {
        long id = matches.createMatch(client, you, them, MatchType.TWENTY_OVER).id();
        matches.update(client, id, match -> match.withTieBreak(new TieBreak(rule, null))
                .withInnings(innings(them, you)).withInnings(innings(you, them)));
        return id;
    }

    private static Innings innings(Team batting, Team bowling) {
        return InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).runs(120).wickets(5).overs(20).build();
    }

    private static String batters(Collection<Player> players) {
        return players.stream().map(p -> "&batters=" + URLEncoder.encode(p.name(), StandardCharsets.UTF_8))
                .collect(Collectors.joining());
    }

    private Match superOverOf(long id) {
        return SuperOvers.of(matches.getMatch(client, id), matches.getMatches(client)).played().getLast();
    }

    @Test
    void aTiedMatchLeadsThroughItsSuperOverToItsWinner() throws Exception {
        long id = tied(TieBreak.Rule.MUST_BE_SETTLED);
        String end = get("/match?matchId=" + id);
        assertTrue(end.contains("It&#39;s a tie!"), end);
        assertTrue(end.contains("The tie has to have a winner"));
        assertTrue(get("/").contains("Match tied, super over to come"));

        String naming = post("/superOver", "matchId=" + id).body();
        assertTrue(naming.contains("You bat first, then Them chase."), naming);
        assertTrue(naming.contains("Start the super over"));
        long superOver = superOverOf(id).id();
        assertTrue(get("/match?matchId=" + id).contains("Start the super over"), "the match leads to its super over");

        String refused = post("/superOver/start", "matchId=" + superOver
                + batters(java.util.List.of(you.players().get(2), you.players().get(2), you.players().get(3)))).body();
        assertTrue(refused.contains("id=\"superOverError\""), refused);
        String innings = post("/superOver/start", "matchId=" + superOver + batters(you.players().subList(2, 5))).body();
        assertTrue(innings.contains("Super over"), innings);
        assertTrue(innings.contains(you.players().get(2).name()));

        String over = post("/playOut", "matchId=" + superOver).body();
        assertTrue(over.contains("See the tied match"), over);
        assertFalse(over.contains("id=\"playerOfMatch\""), "nobody is the player of a super over");

        String settled = post("/superOver/simulate", "matchId=" + superOver).body();
        SuperOvers superOvers = SuperOvers.of(matches.getMatch(client, id), matches.getMatches(client));
        assertFalse(superOvers.due());
        assertTrue(settled.contains(superOvers.summary()), settled);
        String result = get("/afterInnings?matchId=" + id);
        assertTrue(result.contains(superOvers.winner().isEmpty() ? "bowl-out settles it" : superOvers.summary()), result);
        assertEquals(superOvers.winner().isEmpty(), result.contains("id=\"superOverNote\""),
                "a winner is in the headline, so it isn't said twice");
        assertTrue(get("/").contains(superOvers.summary()));
        assertEquals(409, post("/superOver", "matchId=" + id).statusCode());
    }

    @Test
    void aTieThatStandsOffersNoSuperOver() throws Exception {
        String end = get("/afterInnings?matchId=" + tied(TieBreak.Rule.STANDS));
        assertFalse(end.contains("id=\"superOvers\""), end);
        assertEquals(404, post("/superOver", "matchId=99").statusCode());
        assertEquals(404, post("/superOver/start", "matchId=99").statusCode());
    }

    @Test
    void aMatchOutsideACareerMayBeLeftTied() throws Exception {
        long id = tied(TieBreak.Rule.MAY_BE_SETTLED);
        assertTrue(get("/afterInnings?matchId=" + id).contains("You can settle it with a super over."));
        assertTrue(get("/").contains("Match tied"));
        assertFalse(get("/").contains("super over to come"));
    }
}
