package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchState;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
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

    @Autowired
    PlayerRepository playerRepository;

    private final List<StompSession> stompSessions = new ArrayList<>();

    @AfterEach
    void disconnect() {
        stompSessions.forEach(StompSession::disconnect);
    }

    @Test
    void loadsBowlingTypesFromTheDatabase() {
        BowlingAttributes elgar = playerRepository.getPlayerByName("D Elgar").bowlingAttributes();
        assertEquals(BowlingArm.LEFT, elgar.arm());
        assertEquals(BowlingStyle.FINGER_SPIN, elgar.style());
        assertEquals(BowlingStyle.FINGER_SPIN.typicalSpeedInMph(), elgar.speedInMph());
        assertEquals(BowlingStyle.WRIST_SPIN, playerRepository.getPlayerByName("F du Plessis").bowlingAttributes().style());
    }

    @Test
    void loadsBattingHandsFromTheDatabase() {
        assertEquals(BattingHand.LEFT, playerRepository.getPlayerByName("AN Cook").battingAttributes().hand());
        assertEquals(BattingHand.RIGHT, playerRepository.getPlayerByName("JE Root").battingAttributes().hand());
    }

    @Test
    void playsAnInningsAndKeepsSessionsApart() throws Exception {
        Browser alice = new Browser();
        Browser bob = new Browser();

        assertEquals(200, alice.get("/").statusCode());
        assertTrue(alice.get("/teams").body().contains("<option value=\"1\">"), "teams page should list teams");

        HttpResponse<String> newMatch = alice.startMatch("TWENTY_OVER");
        assertEquals(200, newMatch.statusCode());
        assertTrue(newMatch.body().contains("startInnings(1, 1, 2, false)"), "new match page should offer to start match 1");
        String home = alice.get("/").body();
        assertTrue(home.contains("England 2016") && home.contains("South Africa 2016"), "home page should name the teams in match 1");

        HttpResponse<String> innings = alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2&autoBowler=false");
        assertEquals(200, innings.statusCode());
        assertTrue(innings.body().contains("data-match-id=\"1\""));
        List<String> bowlers = bowlerNames(innings.body());
        assertTrue(bowlers.size() >= 2, "innings page should list the bowling side");
        assertTrue(innings.body().contains("SCJ Broad (Right-arm fast-medium)"), "bowler options should show bowling types");
        assertTrue(innings.body().contains("<span id=\"strikerHand\" class=\"small text-body-secondary\">Left-handed</span>"),
                "the opening striker (S van Zyl) should be shown as left-handed");
        assertTrue(innings.body().contains("<span id=\"nonStrikerHand\" class=\"small text-body-secondary\">Left-handed</span>"),
                "the opening non-striker (D Elgar) should be shown as left-handed");

        Stomp aliceStomp = alice.connectStomp();

        MatchState firstOver = aliceStomp.bowl(1L, bowlers.get(0));
        assertNull(firstOver.getError());
        assertEquals(1, firstOver.getOvers());
        assertNotNull(firstOver.getStrikerHand(), "batting hands should be sent with each over");
        assertNotNull(firstOver.getNonStrikerHand());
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
        assertEquals(409, alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2&autoBowler=true").statusCode(),
                "a finished match can't have another innings");
    }

    private static final Pattern NEXT_INNINGS = Pattern.compile("startInnings\\((\\d+), (\\d+), (\\d+), (true|false)\\)");

    @Test
    void testMatchBreaksForLunchTeaAndStumpsEach30Overs() throws Exception {
        Browser carol = new Browser();
        carol.get("/");
        carol.startMatch("TEST");

        // Carol bats first, and every innings is bowled automatically, so play only stops for breaks and innings ends
        HttpResponse<String> page = carol.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1&autoBowler=true");
        List<String> breaks = new ArrayList<>();
        Pattern interval = Pattern.compile("(Lunch|Tea|Stumps) on day (\\d+)");
        while (!page.body().contains("Match end")) {
            assertEquals(200, page.statusCode());
            Matcher shown = interval.matcher(page.body());
            if (shown.find()) {
                breaks.add(shown.group());
                int day = Integer.parseInt(shown.group(2));
                String resume = shown.group(1).equals("Stumps") ? "Start day " + (day + 1) : "Resume play";
                assertTrue(page.body().contains(resume), shown.group() + " should offer: " + resume);
            }
            Matcher next = NEXT_INNINGS.matcher(page.body());
            if (next.find()) {
                page = carol.post("/startInnings", "matchId=" + next.group(1) + "&bowlingTeamId=" + next.group(2)
                        + "&battingTeamId=" + next.group(3) + "&autoBowler=true");
            } else {
                assertTrue(page.body().contains("/continueInnings"), "a mid-innings break should let play resume");
                page = carol.post("/continueInnings", "matchId=1&oversElapsed=" + oversElapsed(page.body()));
            }
        }
        assertFalse(breaks.isEmpty(), "a Test should last past lunch on the first day");
        List<String> kinds = List.of("Lunch", "Tea", "Stumps");
        for (int i = 0; i < breaks.size(); i++) {
            assertEquals(kinds.get(i % 3) + " on day " + (i / 3 + 1), breaks.get(i), "breaks come in order, once each");
        }
        assertTrue(breaks.size() <= 14, "play ends at the close of the fifth day, with no stumps");
        assertTrue(page.body().contains("won by") || page.body().contains("tie") || page.body().contains("Match drawn"));
    }

    private static final Pattern OVERS_ELAPSED = Pattern.compile("name=\"oversElapsed\" value=\"(\\d+)\"");
    private static final Pattern HEADING = Pattern.compile("<h1[^>]*>([^<]*)</h1>");

    private static String oversElapsed(String html) {
        Matcher matcher = OVERS_ELAPSED.matcher(html);
        assertTrue(matcher.find(), "the break should say when it was taken");
        return matcher.group(1);
    }

    private static String heading(String html) {
        Matcher matcher = HEADING.matcher(html);
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    @Test
    void resumingTheSameBreakTwiceOnlyPlaysOneSession() throws Exception {
        Browser dave = new Browser();
        dave.get("/");
        dave.startMatch("TEST");
        HttpResponse<String> page = dave.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1&autoBowler=true");
        // Play on until a break falls mid-innings (an innings could end before lunch)
        while (!page.body().contains("/continueInnings")) {
            assertFalse(page.body().contains("Match end"), "a Test shouldn't be over before its first mid-innings break");
            Matcher next = NEXT_INNINGS.matcher(page.body());
            assertTrue(next.find());
            page = dave.post("/startInnings", "matchId=1&bowlingTeamId=" + next.group(2) + "&battingTeamId=" + next.group(3)
                    + "&autoBowler=true");
        }
        String resume = "matchId=1&oversElapsed=" + oversElapsed(page.body());

        HttpResponse<String> first = dave.post("/continueInnings", resume);
        HttpResponse<String> again = dave.post("/continueInnings", resume);
        assertEquals(200, again.statusCode());
        assertEquals(heading(first.body()), heading(again.body()), "the repeat should show where play got to, not play on");
    }

    @Test
    void rejectsRequestsThatDontFitTheStateOfPlay() throws Exception {
        Browser erin = new Browser();
        erin.get("/");
        erin.startMatch("TWENTY_OVER");
        assertEquals(409, erin.post("/afterInnings", "matchId=1").statusCode(), "no innings has been played yet");

        erin.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2&autoBowler=false");
        assertEquals(409, erin.post("/afterInnings", "matchId=1").statusCode(), "the innings is still in progress");
        assertEquals(409, erin.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1&autoBowler=true").statusCode(),
                "one innings at a time");
        assertEquals(409, erin.post("/continueInnings", "matchId=1&oversElapsed=0").statusCode(), "play isn't at a break");
    }

    private static final Pattern PICKED = Pattern.compile("name=\"players\" value=\"([^\"]+)\"[^>]*data-selected>");
    private static final Pattern SQUAD_MEMBER = Pattern.compile("name=\"players\" value=\"([^\"]+)\"");

    private static List<String> picked(String html) {
        return PICKED.matcher(html).results().map(m -> m.group(1)).toList();
    }

    private static String xiForm(String type, List<String> players) {
        return "team1=1&team2=2&type=" + type + players.stream()
                .map(p -> "&players=" + URLEncoder.encode(p, StandardCharsets.UTF_8))
                .collect(Collectors.joining());
    }

    @Test
    void picksAnXiFromTheSquad() throws Exception {
        Browser frank = new Browser();
        frank.get("/");
        String selection = frank.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body();
        assertTrue(selection.contains("Pick your XI"));
        List<String> squad = SQUAD_MEMBER.matcher(selection).results().map(m -> m.group(1)).toList();
        assertEquals(16, squad.size(), "the whole England squad should be offered");
        assertTrue(selection.contains("Right-arm fast-medium") && selection.contains("Left-handed"),
                "batting and bowling attributes should be shown");
        List<String> defaultXi = picked(selection);
        assertEquals(11, defaultXi.size(), "the default XI should be ticked");
        assertTrue(defaultXi.contains("ST Finn") && !defaultXi.contains("JM Anderson"));

        // Not enough players, or no wicketkeeper, and the page comes back with the reason
        String tooFew = frank.post("/selectXI", xiForm("TWENTY_OVER", defaultXi.subList(0, 10))).body();
        assertTrue(tooFew.contains("Pick 11 players, not 10"));
        assertEquals(defaultXi.subList(0, 10), picked(tooFew), "the selection should be kept");
        List<String> noKeeper = new ArrayList<>(defaultXi);
        noKeeper.set(noKeeper.indexOf("JM Bairstow"), "SR Patel");
        assertTrue(frank.post("/selectXI", xiForm("TWENTY_OVER", noKeeper)).body().contains("Pick a wicketkeeper"));
        assertFalse(frank.get("/").body().contains("England 2016"), "no match should have been started");

        // Anderson in for Finn, Buttler keeping instead of Bairstow
        List<String> xi = new ArrayList<>(defaultXi);
        xi.set(xi.indexOf("ST Finn"), "JM Anderson");
        xi.set(xi.indexOf("JM Bairstow"), "JC Buttler");
        assertTrue(frank.post("/selectXI", xiForm("TWENTY_OVER", xi)).body().contains("startInnings(1, 1, 2, false)"));
        List<String> bowlers = bowlerNames(frank.post("/startInnings",
                "matchId=1&bowlingTeamId=1&battingTeamId=2&autoBowler=false").body());
        assertTrue(bowlers.contains("JM Anderson"), "the picked XI should take the field");
        assertFalse(bowlers.contains("ST Finn"), "a dropped player shouldn't bowl");
        assertFalse(bowlers.contains("JC Buttler"), "the wicketkeeper doesn't bowl");
        Stomp stomp = frank.connectStomp();
        assertNotNull(stomp.bowl(1L, "ST Finn").getError(), "a dropped player can't be sent on to bowl");
        assertNotNull(stomp.bowl(1L, "HM Amla").getError(), "nor can a batting-side player");
        assertNull(stomp.bowl(1L, "JM Anderson").getError());
    }

    @Test
    void onlyTheKeeperOfTwoPickedKeepersCantBowl() throws Exception {
        Browser hal = new Browser();
        List<String> xi = new ArrayList<>(picked(hal.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body()));
        xi.remove("JWA Taylor");
        xi.add("JC Buttler");
        hal.post("/selectXI", xiForm("TWENTY_OVER", xi));
        List<String> bowlers = bowlerNames(hal.post("/startInnings",
                "matchId=1&bowlingTeamId=1&battingTeamId=2&autoBowler=false").body());
        assertFalse(bowlers.contains("JM Bairstow"), "Bairstow is higher in the order, so keeps");
        assertTrue(bowlers.contains("JC Buttler"), "Buttler plays as a batter, so can bowl");
    }

    @Test
    void theSubmittedBattingOrderIsKept() throws Exception {
        Browser ivy = new Browser();
        List<String> xi = new ArrayList<>(picked(ivy.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body()));
        Collections.reverse(xi);
        String body = ivy.post("/selectXI", xiForm("TWENTY_OVER", xi)).body();
        assertTrue(body.contains("startInnings("), "the reordered XI should be accepted");
        String batting = ivy.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1&autoBowler=false").body();
        assertTrue(batting.contains("id=\"striker\" class=\"fw-semibold\">" + xi.get(0) + "<"), "the first in the new order should open");
    }

    @Test
    void rejectsATeamPlayingItself() throws Exception {
        Browser gina = new Browser();
        assertEquals(400, gina.post("/teams", "team1=1&team2=1&type=TEST").statusCode());
    }

    @Test
    void rejectsBadMatchFormsAsBadRequests() throws Exception {
        Browser ivy = new Browser();
        for (String path : List.of("/teams", "/selectXI")) {
            for (String form : List.of("team2=2&type=TEST", "team1=1&type=TEST", "team1=x&team2=2&type=TEST",
                    "team1=1&team2=99&type=TEST", "team1=1&team2=2&type=CRICKET", "team1=1&team2=2")) {
                assertEquals(400, ivy.post(path, form).statusCode(), path + " " + form);
            }
        }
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

        /** Chooses England against South Africa and plays the default XI. */
        HttpResponse<String> startMatch(String type) throws IOException, InterruptedException {
            HttpResponse<String> selection = post("/teams", "team1=1&team2=2&type=" + type);
            assertEquals(200, selection.statusCode());
            return post("/selectXI", xiForm(type, picked(selection.body())));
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
