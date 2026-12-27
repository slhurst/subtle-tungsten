package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The squad and market pages of a career, used as the user would.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClubPagesTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send(request(path));
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    private HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    private static String first(String page, String pattern) {
        Matcher matcher = Pattern.compile(pattern).matcher(page);
        assertTrue(matcher.find(), pattern + " in " + page);
        return matcher.group(1);
    }

    /**
     * Asserts that a wide table's first row has a cell under each of its headings: a column added or taken away on
     * one side alone would shift every figure after it under the wrong heading.
     */
    private static void columnsAgree(String page, String table) {
        String head = first(page, "(?s)" + table + ".*?<thead>(.*?)</thead>");
        String[] rows = head.split("<tr>");
        String headings = rows[rows.length - 1];
        String row = first(page, "(?s)" + table + ".*?<tbody>\\s*<tr[^>]*>(.*?)</tr>");
        assertEquals(Pattern.compile("<th[ >]").matcher(headings).results().count(),
                Pattern.compile("<td[ >]").matcher(row).results().count(), table + ": " + headings + " over " + row);
    }

    /** Some players won't re-sign at any wage, so this offers each a little too little until one haggles. */
    private void assertACounterFillsTheForm() throws Exception {
        Matcher players = Pattern.compile("/career/squad/player\\?id=(\\d+)").matcher(get("/career/squad"));
        while (players.find()) {
            String id = players.group(1);
            long asked = Long.parseLong(first(get("/career/squad/player?id=" + id), "name=\"wage\" value=\"(\\d+)\""));
            String reply = post("/career/squad/renew", "id=" + id + "&wage=" + asked * 8 / 10
                    + "&seasons=1&fullTime=true").body();
            if (reply.contains("changed to match")) {
                long counter = Long.parseLong(first(reply, "name=\"wage\" value=\"(\\d+)\""));
                assertTrue(counter > asked * 8 / 10 && counter <= asked, "the counter is in the form: " + counter);
                String signed = post("/career/squad/renew", "id=" + id + "&wage=" + counter
                        + "&seasons=1&fullTime=true").body();
                assertFalse(signed.contains("changed to match"), "sending the counter back isn't countered again");
                return;
            }
        }
        fail("no player countered");
    }

    @Test
    void theSquadAndTheMarketAreUsedThroughTheirPages() throws Exception {
        get("/");
        // Without a career the pages send the browser to start one
        for (String page : new String[]{"/career/squad", "/career/market", "/career/squad/pick"}) {
            assertTrue(get(page).contains("Start a career"), page);
        }
        post("/career/new", "name=Sam&club=18&seed=42");

        String hub = get("/career");
        assertTrue(hub.contains("Your club's business"), "the window is open in the pre-season");

        String squad = get("/career/squad");
        assertTrue(squad.contains("Injury risk") && squad.contains("Wage bill"), squad);
        assertTrue(squad.contains("title=\"Batting rating, best first\"") && squad.contains("title=\"Bowling rating, best first\""),
                "the two disciplines are shown apart");
        assertTrue(Pattern.compile("<abbr title=\"(Right|Left)-handed batter, [^\"]+\">[RL]HB [A-Z]+</abbr>")
                .matcher(squad).find(), "each player's batting hand and bowling are shown");
        assertTrue(get("/career/squad?sort=BOWLING").contains("Players best bowling first"), "a rating orders the squad");
        assertTrue(squad.contains("aria-sort=\"descending\"><a href=\"/career/squad?sort=ABILITY\"")
                && get("/career/squad?sort=AGE").contains("aria-sort=\"ascending\"><a href=\"/career/squad?sort=AGE\""),
                "the heading the squad is sorted by is marked");
        assertTrue(squad.contains("<dt>Risk</dt> <dd>Injury risk</dd>") && squad.contains("<dt>SLA</dt> <dd>Left-arm finger spin</dd>"),
                "what a pointer shows is in the key too");
        String player = first(squad, "href=\"(/career/squad/player\\?id=\\d+)\"");
        String page = get(player);
        assertTrue(page.contains("Career figures") && page.contains("Offer a new contract"), page);
        assertTrue(page.contains(">Role</dt>"), page);
        assertTrue(Pattern.compile(">\\d+ \\(batting \\d+, bowling \\d+, [^,()<]+(, keeping \\d+)?\\)</dd>")
                .matcher(page).find(), "the sport's summary of the player reads as it did");
        assertTrue(Pattern.compile("id=\"confidence\">(Confident|Steady|Out of touch)<").matcher(page).find(),
                "the player's confidence is shown in words");
        assertTrue(page.contains("id=\"playerDetails\"") && page.contains(">Against spin</dt>")
                && page.contains(">Under pressure</dt>"), "every rating, folded away");
        assertTrue(page.contains("in severance"), "the cost of a release is shown before it's made");
        assertTrue(page.contains("id=\"headToHead\""), "who has got them out, and whom they've got out");
        assertEquals(404, send(request("/career/squad/player?id=999999")).statusCode());
        String id = first(player, "id=(\\d+)");
        assertTrue(post("/career/squad/lend", "id=" + id + "&club=18&wageShare=100&until=24").body()
                .contains("no such club"), "not to yourself");
        assertEquals(409, post("/career/squad/lend", "id=" + id + "&club=1&wageShare=100&until=99").statusCode());
        String lowball = post("/career/squad/renew", "id=" + id + "&wage=1&seasons=1&fullTime=true").body();
        assertTrue(lowball.contains("id=\"message\""), "a refused renewal says why");
        assertTrue(lowball.contains("name=\"wage\" value=\"1\""), "with no counter, the form keeps what was offered");
        assertACounterFillsTheForm();
        // A post is answered by a redirect, even when refused, so that a refresh doesn't send the form again
        HttpClient plain = HttpClient.newBuilder().cookieHandler(http.cookieHandler().orElseThrow()).build();
        HttpResponse<String> lent = plain.send(request("/career/squad/lend").header("Content-Type",
                "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(
                "id=" + id + "&club=18&wageShare=100&until=24")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(302, lent.statusCode());
        assertTrue(lent.headers().firstValue("Location").orElseThrow().contains("/career/squad/player?id=" + id
                + "&notice="), lent.headers().toString());
        HttpResponse<String> cheap = plain.send(request("/career/market/offer").header("Content-Type",
                "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(
                "id=" + id + "&wage=1&seasons=1&fullTime=true")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(302, cheap.statusCode());

        // The first fixture: pick the side
        String next = post("/career/continue", "").body();
        assertTrue(next.contains("Pick your side"), next);
        assertTrue(Pattern.compile("id=\"expiringContracts\">[^<]* out at the end of the season: <a href=\"/career/squad/player\\?id")
                .matcher(next).find(), "the hub names the players whose contracts run out");
        String fixture = first(next, "pick\\?fixtureId=(\\d+)");
        // Nothing is played until the user has confirmed a side: playing it from the hub goes to the team sheet
        String unpicked = post("/career/play", "fixtureId=" + fixture).body();
        assertTrue(unpicked.contains("id=\"startFrom\"") && unpicked.contains("id=\"pickForm\""), unpicked);
        assertTrue(post("/career/simulate", "fixtureId=" + fixture).body().contains("id=\"pickForm\""),
                "nor simulated");
        String pick = get("/career/squad/pick?fixtureId=" + fixture);
        columnsAgree(pick, "<table class=\"table table-sm align-middle st-rows\">");
        assertTrue(pick.contains("id=\"fromSelectors\" class=\"btn btn-primary\" aria-pressed=\"true\""),
                "the sheet starts from the selectors' side");
        assertTrue(pick.contains("name=\"slot_") && pick.contains("id=\"playWithSide\"")
                && pick.contains("id=\"simulateWithSide\""), "the sheet is filled in, to confirm or change");
        assertTrue(pick.contains("id=\"seasonReport\">April is "), pick);
        assertTrue(pick.contains("id=\"pitchReport\">A ") && pick.contains("id=\"weatherReport\">Forecast: "),
                "the pick is made knowing the pitch and the weather");
        assertTrue(pick.contains("title=\"Batting rating\"") && pick.contains("Career, ")
                && pick.contains("HB, "), "the pick shows what each player is and has done");
        assertTrue(Pattern.compile("<td class=\"text-end st-mark st-captain\"><span class=\"small text-body-secondary\""
                        + " title=\"[^\"]+\">[^<]+</span> ").matcher(pick).find(),
                "how well each would captain comes before the captain's mark, so the mark doesn't push it along");
        assertTrue(Pattern.compile("<th class=\"text-end\" title=\"[^\"]+\">(Defence|Attack|Stamina|Death)</th>")
                .matcher(pick).find(), "the ratings the format asks most of are shown");
        assertTrue(Pattern.compile("type=\"radio\" name=\"captain\" value=\"\\d+\" checked").matcher(pick).find(),
                "the user starts from the selectors' captain, and can choose another");
        assertTrue(pick.contains("<script src=\"/teamSheet.js\">"), "the sheet says how the side stands as it changes");
        String refused = post("/career/squad/pick", "fixtureId=" + fixture + "&action=save&keeper=0").body();
        assertTrue(refused.contains("id=\"message\""), "an XI of nobody isn't an XI");
        assertEquals(400, post("/career/squad/pick", "fixtureId=" + fixture + "&action=dance").statusCode());
        assertEquals(400, post("/career/squad/pick", "fixtureId=" + fixture + "&action=start&from=X").statusCode());
        assertEquals(400, post("/career/squad/pick", "fixtureId=" + fixture + "&action=save&slot_1=x").statusCode());
        assertEquals(404, send(request("/career/squad/pick?fixtureId=" + ("1".equals(fixture) ? "2" : "1"))).statusCode());
        String fromLast = post("/career/squad/pick", "fixtureId=" + fixture + "&action=start&from=LAST_SIDE").body();
        assertTrue(fromLast.contains("starts from your last side") && fromLast.contains("You haven't picked a"),
                "with no side in the format yet, the last side is the selectors'");
        assertTrue(post("/career/squad/pick", "fixtureId=" + fixture + "&action=start&from=SELECTORS").body()
                .contains("starts from the selectors' side"));
        // Confirming the side saves it, and the hub can then play or simulate the match
        assertTrue(post("/career/squad/pick", TeamSheets.form(pick, fixture, "save")).body().contains("Your side is saved"));
        String ready = get("/career");
        assertTrue(ready.contains("id=\"sidePicked\"") && ready.contains("id=\"playFixture\""), ready);
        assertTrue(post("/career/play", "fixtureId=" + fixture).statusCode() == 200);

        // The market
        String market = get("/career/market");
        columnsAgree(market, "id=\"results\"");
        columnsAgree(get("/career/squad"), "id=\"squad\"");
        assertTrue(market.contains("Transfer market") && market.contains("Free agents"), market);
        assertTrue(market.contains("Batting, best first") && market.contains("Potential, best first"),
                "every ability is listed, not only the overall one");
        assertTrue(market.contains("title=\"Management/tactics\">Captain</th>") && market.contains("Management "),
                "each player's captaincy is listed, since it adds to their worth");
        assertTrue(market.contains("<select class=\"form-select\" id=\"bowls\" name=\"bowls\">")
                && market.contains("<option value=\"WRIST_SPIN\">Wrist spin</option>")
                && market.contains("id=\"bats\"") && market.contains("id=\"batting\""),
                "the market can be searched by how a player bowls and bats");
        String spinners = get("/career/market?bowls=SPIN&bats=LEFT&search=1");
        assertTrue(spinners.contains("<option value=\"SPIN\" selected>Spin</option>")
                && spinners.contains("<input type=\"hidden\" name=\"bowls\" value=\"SPIN\">"),
                "a search by how a player bowls is shown and can be saved");
        assertTrue(Pattern.compile("<abbr title=\"[^\"]+\">LHB (OB|SLA|LB|LWS)</abbr>").matcher(spinners).find()
                && !Pattern.compile(">(RHB [A-Z]+|LHB [LR](F|FM|MF|M))</abbr>").matcher(spinners).find(), spinners);
        assertEquals(400, send(request("/career/market?bowls=GOOGLY&search=1")).statusCode(),
                "a kind of bowling the sport doesn't have is refused");
        String keeper = get(first(get("/career/market?role=KEEPER&search=1"),
                "href=\"(/career/market/player\\?id=\\d+)\""));
        assertTrue(keeper.matches("(?s).*, keeping \\d+\\).*"), "a keeper's page shows his keeping");
        assertTrue(keeper.matches("(?s).*id=\"captaincy\">Management \\d+, tactics \\d+; .*"),
                "a player's page shows how they'd captain");
        String keepers = get("/career/market?minKeeping=60&sort=KEEPING");
        assertTrue(keepers.contains("<label class=\"form-label\" for=\"minKeeping\">Keeping at least</label>")
                && keepers.contains("id=\"minKeeping\" name=\"minKeeping\" value=\"60\"")
                && keepers.contains("title=\"Wicketkeeping, best first\">Keep</a>")
                && keepers.contains("<option value=\"CLOSE_CATCHING\">Close catching</option>"), keepers);
        assertTrue(keepers.contains("Players found") && keepers.contains("value=\"KEEPING\" selected"), keepers);
        assertTrue(keepers.contains("sort=BATTING") && keepers.contains("minKeeping=60"),
                "a column's heading keeps the search as it orders it");
        columnsAgree(keepers, "id=\"results\"");
        assertEquals(1, keepers.split("aria-sort=", -1).length - 1, "keeping has a column of its own, the one marked");
        String slips = get("/career/market?sort=CLOSE_CATCHING");
        assertTrue(slips.contains("value=\"CLOSE_CATCHING\" selected")
                && slips.contains("<th class=\"text-end\" aria-sort=\"descending\">Close catching</th>"),
                "a finer rating gets a column when the results are in its order");
        columnsAgree(slips, "id=\"results\"");
        assertEquals(400, send(request("/career/market?sort=NOPE")).statusCode());
        assertEquals(400, send(request("/career/market?minBatting=lots")).statusCode());
        String keen = get("/career/market?interest=KEEN");
        assertTrue(keen.contains("value=\"KEEN\" selected") && keen.contains("interest=KEEN"), keen);
        assertFalse(keen.contains("<td>Unlikely</td>") || keen.contains("<td>Might listen</td>"),
                "only those the scouts think keen");
        assertEquals(400, send(request("/career/market?interest=NOPE")).statusCode());
        assertTrue(get("/career/market?q=a&role=PACE&maxAge=30&search=1").contains("Players found"));
        assertEquals(400, send(request("/career/market?role=NOPE")).statusCode());
        assertTrue(market.contains("value=\"TRUE_ALL_ROUNDER\">All-rounder") && market.contains("Batting all-rounder")
                && market.contains("Bowling all-rounder"), "all-rounders can be searched for");
        String agent = first(market, "href=\"(/career/market/player\\?id=\\d+)\"");
        String offer = get(agent);
        assertTrue(offer.contains("Sign them"), offer);
        assertTrue(offer.contains("your scouts think") && !offer.contains("Won't join"),
                "whether he'd join is a scout's impression, not a fact");
        String agentId = first(agent, "id=(\\d+)");
        assertEquals(200, post("/career/market/offer", "id=" + agentId + "&wage=1&seasons=1&fullTime=true")
                .statusCode());
        assertEquals(404, send(request("/career/market/player?id=999999")).statusCode());
        assertEquals(409, post("/career/market/approach", "id=" + agentId + "&action=accept").statusCode());
        assertEquals(400, post("/career/market/approach", "id=" + agentId + "&action=dance").statusCode());
        assertTrue(post("/career/market/borrow", "id=" + agentId + "&wageShare=100&until=24").body()
                .contains("another club"));

        // A player of another club can be bid for, or borrowed
        String club = get("/career/market?q=&search=1");
        String other = first(club, "href=\"(/career/market/player\\?id=\\d+)\"");
        String otherPage = get(other);
        assertTrue(otherPage.contains("Make an offer") && otherPage.contains("Borrow them"), otherPage);
    }

    @Test
    void aMarketSearchIsRememberedAndCanBeSavedByName() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        assertFalse(get("/career/market").contains("id=\"saveFilter\""), "nothing has been searched for yet");

        String searched = get("/career/market?search=1&q=&role=PACE&maxWage=30000");
        assertTrue(searched.contains("id=\"saveFilter\"") && searched.contains("value=\"30000\""), searched);
        String back = get("/career/market");
        assertTrue(back.contains("Players found") && back.contains("value=\"PACE\" selected")
                && back.contains("value=\"30000\""), "the last search is still there");

        String saved = post("/career/market/filters", "filterName=+Cheap+%26+quick+&search=1&role=PACE&maxWage=30000")
                .body();
        assertTrue(saved.contains(">Cheap &amp; quick</a>"), saved);
        String cleared = get("/career/market?clear=1");
        assertTrue(cleared.contains("Free agents") && !cleared.contains("value=\"PACE\" selected"), cleared);
        assertFalse(get("/career/market").contains("Players found"), "clearing forgets the last search");
        String link = first(cleared, "href=\"(/career/market\\?search=1[^\"]*)\">Cheap");
        assertTrue(get(link).contains("value=\"PACE\" selected"), "a saved filter is run again by its name");

        for (int i = 1; i < 20; i++) {
            post("/career/market/filters", "filterName=f" + i + "&search=1");
        }
        assertTrue(post("/career/market/filters", "filterName=more&search=1").body().contains("id=\"filtersFull\""));
        assertFalse(post("/career/market/filters", "filterName=cheap+%26+quick&search=1&role=SPIN").body()
                .contains("id=\"filtersFull\""), "one of the same name is replaced");
        assertFalse(post("/career/market/filters/delete", "filterName=cheap+%26+quick").body()
                .contains(">cheap &amp; quick</a>"));
        assertEquals(400, post("/career/market/filters", "filterName=+&search=1").statusCode());
        assertEquals(400, post("/career/market/filters", "filterName=x&role=NOPE").statusCode());
        assertEquals(400, send(request("/career/market?maxWage=lots")).statusCode());

        post("/career/new", "name=Sam&club=18&seed=43&replace=yes");
        assertFalse(get("/career/market").contains("Players found"), "a new career starts without the last search");
    }

    @Test
    void aClubCaptainIsAppointedFromTheSquadPage() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        String squad = get("/career/squad");
        assertTrue(squad.contains("There's no club captain"), squad);
        String id = first(squad, "id=\"clubCaptainChoice\">\\s*<option value=\"\" selected>[^<]*</option>\\s*"
                + "<option value=\"(\\d+)\"");
        String appointed = post("/career/squad/captain", "id=" + id).body();
        assertTrue(appointed.contains("is club captain, and will captain whenever they play"), appointed);
        assertTrue(appointed.contains("<option value=\"" + id + "\" selected>"), "the appointment is shown");

        String next = post("/career/continue", "").body();
        String fixture = first(next, "pick\\?fixtureId=(\\d+)");
        assertTrue(get("/career/squad/pick?fixtureId=" + fixture).contains("id=\"clubCaptain\""),
                "the team sheet says what the club captain means for the side");

        assertEquals(400, post("/career/squad/captain", "id=999999").statusCode());
        assertTrue(post("/career/squad/captain", "id=").body().contains("no club captain now"));
        post("/career/squad/captain", "id=" + id);
        assertTrue(post("/career/squad/captain", "").body().contains("no club captain now"),
                "leaving the choice out ends the appointment too");
    }

    @Test
    void aTeamSheetNamingAnotherOverTheClubCaptainIsRefusedWithAMessage() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        String fixture = first(post("/career/continue", "").body(), "pick\\?fixtureId=(\\d+)");
        // The form as the user had it before appointing anyone, with the selectors' captain chosen
        String sheet = get("/career/squad/pick?fixtureId=" + fixture);
        String form = TeamSheets.form(sheet, fixture, "save");
        java.util.List<String> xi = new java.util.ArrayList<>();
        Matcher batting = Pattern.compile("slot_(\\d+)=\\d+").matcher(form);
        while (batting.find()) {
            xi.add(batting.group(1));
        }
        String captain = first(sheet, "name=\"captain\" value=\"(\\d+)\" checked");
        assertEquals(11, xi.size(), sheet);
        String clubCaptain = xi.stream().filter(p -> !p.equals(captain)).findFirst().orElseThrow();
        post("/career/squad/captain", "id=" + clubCaptain);

        HttpResponse<String> refused = post("/career/squad/pick", form);
        assertEquals(200, refused.statusCode());
        assertTrue(refused.body().contains("id=\"message\"") && refused.body().contains("is club captain"),
                refused.body());
        // The club captain is shown leading the side, and with them chosen the side saves
        assertTrue(refused.body().contains("name=\"captain\" value=\"" + clubCaptain + "\" checked"),
                "the sheet starts from the club captain");
        String saved = post("/career/squad/pick", form.replace("&captain=" + captain,
                "&captain=" + clubCaptain)).body();
        assertTrue(saved.contains("Your side is saved"), saved);
    }

    @Test
    void aLaterMatchsSideCanOnlyBeSaved() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        // In the pre-season Continue isn't waiting on any match, so the first one's sheet only saves
        String sheet = get("/career/squad/pick");
        assertTrue(sheet.contains("id=\"savePick\"") && !sheet.contains("id=\"playWithSide\""), sheet);
        String fixture = first(sheet, "name=\"fixtureId\" value=\"(\\d+)\"");
        String refused = post("/career/squad/pick", TeamSheets.form(sheet, fixture, "play")).body();
        assertTrue(refused.contains("t the match to play next, so its side can only be saved"), refused);
        assertFalse(refused.contains("This is the side you saved"), "nothing was saved");
        String saved = post("/career/squad/pick", TeamSheets.form(sheet, fixture, "save")).body();
        assertTrue(saved.contains("This is the side you saved"), saved);
    }

    @Test
    void aClubCaptainWhoIsReleasedIsNoLongerClubCaptain() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        String id = first(get("/career/squad"), "id=\"clubCaptainChoice\">\\s*<option value=\"\" selected>[^<]*"
                + "</option>\\s*<option value=\"(\\d+)\"");
        post("/career/squad/captain", "id=" + id);
        post("/career/squad/release", "id=" + id);
        String squad = get("/career/squad");
        assertFalse(squad.contains("/career/squad/player?id=" + id + "\""), "they've gone");
        assertTrue(squad.contains("There's no club captain"), squad);
    }

    @Test
    void aManagerWithoutAClubHasNoSquadOrMarket() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        post("/career/job", "action=resign");
        for (String page : new String[]{"/career/squad", "/career/market", "/career/squad/pick"}) {
            assertTrue(get(page).contains("without a club"), page);
        }
    }

    @Test
    void youngstersArePromotedAndLetGoFromTheAcademyPage() throws Exception {
        get("/");
        assertTrue(get("/career/academy").contains("Start a career"));
        post("/career/new", "name=Sam&club=18&seed=43");
        assertTrue(get("/career/squad").contains("href=\"/career/academy\""));
        String academy = get("/career/academy");
        assertTrue(academy.contains("Potential") && academy.contains("Promote"), academy);
        assertTrue(academy.contains("<th class=\"text-end\" title=\"Batting rating\">Bat</th>")
                && academy.contains("<th class=\"text-end\" title=\"Bowling rating\">Bowl</th>"), academy);
        String first = first(academy, "name=\"id\" value=\"(\\d+)\"");
        HttpResponse<String> promoted = post("/career/academy/promote", "id=" + first);
        assertEquals(200, promoted.statusCode());
        assertFalse(promoted.body().contains("value=\"" + first + "\""), "he's left the academy");
        assertTrue(get("/career/squad").contains("/career/squad/player?id=" + first), "and joined the squad");
        String second = first(promoted.body(), "name=\"id\" value=\"(\\d+)\"");
        assertFalse(post("/career/academy/release", "id=" + second).body().contains("value=\"" + second + "\""));
        // Nobody can be promoted twice, or from outside the academy
        assertTrue(post("/career/academy/promote", "id=" + first).body().contains("in your academy"));
        assertTrue(post("/career/academy/release", "id=" + first).body().contains("in your academy"));
    }

    @Test
    void theSecondElevenHasAPageOfItsOwn() throws Exception {
        get("/");
        assertTrue(get("/career/seconds").contains("Start a career"));
        post("/career/new", "name=Sam&club=18&seed=44");
        assertTrue(get("/career/squad").contains("href=\"/career/seconds\""));
        String seconds = get("/career/seconds");
        assertTrue(seconds.contains("2nd XI table") && seconds.contains("id=\"secondElevenMatches\"")
                && seconds.contains("To be played") && seconds.contains("id=\"noPlayers\""), seconds);
        assertTrue(seconds.contains("class=\"table-active fw-semibold\""), "the user's own side is marked");
    }
}
