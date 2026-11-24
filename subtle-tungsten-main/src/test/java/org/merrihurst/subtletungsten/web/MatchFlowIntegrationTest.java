package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.io.IOException;
import java.lang.reflect.Type;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Drives a match end to end against a running server, the way the browser pages do: HTML form posts over HTTP,
 * then bowling overs as STOMP messages over a WebSocket that shares the HTTP session.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MatchFlowIntegrationTest {

    private static final Pattern BOWLER_OPTION = Pattern.compile("<option value=\"([^\"]+)\">");

    @LocalServerPort
    int port;

    private final List<StompSession> stompSessions = new ArrayList<>();

    @AfterEach
    void disconnect() {
        stompSessions.forEach(StompSession::disconnect);
    }

    @Test
    void playsAnInningsAndKeepsSessionsApart() throws Exception {
        Browser alice = new Browser();
        Browser bob = new Browser();

        assertEquals(200, alice.get("/").statusCode());
        assertTrue(alice.get("/teams").body().contains("<option value=\"1\">"), "teams page should list teams");

        HttpResponse<String> newMatch = alice.post("/teams", "team1=1&team2=2&type=TWENTY_OVER");
        assertEquals(200, newMatch.statusCode());
        assertTrue(newMatch.body().contains("bob(1, 1, 2, false)"), "new match page should offer to start match 1");
        String home = alice.get("/").body();
        assertTrue(home.contains("eng2016") && home.contains("sa2016"), "home page should name the teams in match 1");

        HttpResponse<String> innings = alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2&autoBowler=false");
        assertEquals(200, innings.statusCode());
        assertTrue(innings.body().contains("data-match-id=\"1\""));
        List<String> bowlers = bowlerNames(innings.body());
        assertTrue(bowlers.size() >= 2, "innings page should list the bowling side");

        Stomp aliceStomp = alice.connectStomp();

        MatchState firstOver = aliceStomp.bowl(1L, bowlers.get(0));
        assertNull(firstOver.getError());
        assertEquals(1, firstOver.getOvers());
        assertFalse(firstOver.isInningsComplete());

        MatchState sameBowlerAgain = aliceStomp.bowl(1L, bowlers.get(0));
        assertNotNull(sameBowlerAgain.getError(), "a bowler can't bowl consecutive overs");

        assertNotNull(aliceStomp.bowl(1L, "Nobody").getError(), "unknown bowlers are rejected");

        // Bob is a different session, so Alice's match 1 doesn't exist for him
        bob.get("/");
        Stomp bobStomp = bob.connectStomp();
        assertNotNull(bobStomp.bowl(1L, bowlers.get(1)).getError());
        assertEquals(404, bob.post("/afterInnings", "matchId=1").statusCode());

        // A T20 innings ends within 20 overs, whoever is out
        MatchState state = firstOver;
        for (int over = 2; over <= 20 && !state.isInningsComplete(); over++) {
            state = aliceStomp.bowl(1L, bowlers.get((over - 1) % 2));
            assertNull(state.getError(), "over " + over);
        }
        assertTrue(state.isInningsComplete());
        assertEquals(1L, state.getMatchId());

        HttpResponse<String> afterInnings = alice.post("/afterInnings", "matchId=1");
        assertEquals(200, afterInnings.statusCode());
        assertTrue(afterInnings.body().contains("Innings end"));
        assertTrue(afterInnings.body().contains("to win"), "the chasing side should be told what it needs");

        // The player's side then bats against an automatic bowler, and the match is over
        HttpResponse<String> result = alice.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1&autoBowler=true");
        assertEquals(200, result.statusCode());
        assertTrue(result.body().contains("Match end"), "the match should be over");
        assertTrue(result.body().contains("won by") || result.body().contains("tie"), "the result should be shown");
        assertTrue(afterInnings.body().contains("Batter") && afterInnings.body().contains("Bowler"), "scorecard should be shown");
    }

    private static List<String> bowlerNames(String html) {
        Matcher matcher = BOWLER_OPTION.matcher(html);
        return matcher.results().map(m -> m.group(1)).collect(Collectors.toList());
    }

    /** An HTTP client with its own cookie jar, i.e. its own server session. */
    private class Browser {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

        HttpResponse<String> get(String path) throws IOException, InterruptedException {
            return http.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(uri(path))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        }

        Stomp connectStomp() throws Exception {
            WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
            client.setMessageConverter(new JacksonJsonMessageConverter());

            WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders();
            handshakeHeaders.add("Cookie", cookies.getCookieStore().getCookies().stream()
                    .map(HttpCookie::toString)
                    .collect(Collectors.joining("; ")));

            StompSession session = client.connectAsync("ws://localhost:" + port + "/match-websocket", handshakeHeaders,
                    new StompSessionHandlerAdapter() {
                    }).get(5, TimeUnit.SECONDS);
            stompSessions.add(session);
            return new Stomp(session);
        }

        private URI uri(String path) {
            return URI.create("http://localhost:" + port + path);
        }
    }

    private static class Stomp {
        private final StompSession session;
        private final BlockingQueue<MatchState> replies = new LinkedBlockingQueue<>();

        Stomp(StompSession session) {
            this.session = session;
            session.subscribe("/user/queue/state", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return MatchState.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    replies.add((MatchState) payload);
                }
            });
        }

        MatchState bowl(Long matchId, String bowlerName) throws InterruptedException {
            NextOver nextOver = new NextOver();
            nextOver.matchId = matchId;
            nextOver.bowlerName = bowlerName;
            session.send("/match/bowler", nextOver);
            MatchState reply = replies.poll(5, TimeUnit.SECONDS);
            assertNotNull(reply, "no reply to bowling " + bowlerName);
            return reply;
        }
    }
}
