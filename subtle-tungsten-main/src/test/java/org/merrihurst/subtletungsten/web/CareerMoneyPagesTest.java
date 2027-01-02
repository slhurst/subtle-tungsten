package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.Concessions;
import org.merrihurst.career.finance.SponsorProfile;
import org.merrihurst.subtletungsten.league.cricket.CricketGlossary;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The money pages of a career (finances, ticket prices, sponsors and the stadium), and the staff page, whose budget is
 * the board's too.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerMoneyPagesTest {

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

    private static String first(String html, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(html);
        assertTrue(m.find(), regex + " in " + html);
        return m.group(1);
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    @Test
    void theMoneyPagesAreReadAndTheUsersChoicesMade() throws Exception {
        get("/");
        for (String page : new String[]{"/career/finances", "/career/tickets", "/career/staff", "/career/sponsors",
                "/career/stadium"}) {
            assertTrue(get(page).contains("Start a career"), page);
        }
        post("/career/new", "name=Sam&club=18&seed=42");

        String finances = get("/career/finances");
        assertTrue(finances.contains("Bank balance") && finances.contains("Forecast"), finances);
        assertEquals(409, post("/career/finances/repay", "loan=5&owing=1").statusCode());

        // Staff: each line with what it does, set within the board's budget
        String staff = get("/career/staff");
        assertTrue(staff.contains("href=\"/career/staff\" aria-current=\"page\"")
                && staff.contains("href=\"/career/squad\"") && !staff.contains("href=\"/career/sponsors\""),
                "it's one of the club's pages");
        assertTrue(staff.contains("id=\"groundStaff\"") && staff.contains("effects-medical"), staff);
        assertTrue(staff.contains("at this level. The batting and bowling coaches bring on what they coach, and the head"
                + " coach the fielding and keeping, and the side&#39;s form in every match. Staff can"), "the sport's words read as"
                + " the page's own did");
        long ground = Long.parseLong(first(staff, "id=\"groundStaff\" name=\"groundStaff\"[^>]*value=\"(\\d+)\""));
        long coaching = Long.parseLong(first(staff, "id=\"coaching\" name=\"coaching\"[^>]*value=\"(\\d+)\""));
        long medical = Long.parseLong(first(staff, "id=\"medical\" name=\"medical\"[^>]*value=\"(\\d+)\""));
        long youth = Long.parseLong(first(staff, "id=\"youth\" name=\"youth\"[^>]*value=\"(\\d+)\""));
        HttpResponse<String> setStaff = post("/career/staff", "coaching=" + (coaching / 2) + "&medical=" + medical
                + "&youth=" + youth + "&groundStaff=" + (ground * 3 / 2));
        assertEquals(200, setStaff.statusCode(), setStaff::body);
        assertTrue(setStaff.body().contains("id=\"done\"") && setStaff.body().contains("Staff budgets saved."),
                "the page the form returns to says what it did");
        assertFalse(get("/career/staff?done=NOPE").contains("id=\"done\""), "only what a form did is said");
        // Coaching is what the coaches are paid, which the form doesn't change
        assertEquals(String.valueOf(coaching),
                first(setStaff.body(), "id=\"coaching\" name=\"coaching\"[^>]*value=\"(\\d+)\""));
        assertTrue(setStaff.body().contains("value=\"" + (ground * 3 / 2) + "\""), setStaff.body());
        assertEquals(409, post("/career/staff", "coaching=" + coaching + "&medical=" + (medical * 3)
                + "&youth=" + youth + "&groundStaff=" + ground).statusCode());

        // Coaches: each role's coach and a pool to hire from, on the staff page
        assertTrue(staff.contains("id=\"coach-batting\"") && staff.contains("id=\"pool-bowling\"")
                && staff.contains("readonly"), staff);
        String pool = staff.substring(staff.indexOf("id=\"pool-batting\""));
        String coachId = first(pool, "name=\"id\" value=\"(\\d+)\"");
        long coachWants = Long.parseLong(first(pool, "name=\"wage\" value=\"(\\d+)\""));
        assertEquals(409, post("/career/staff/coach", "id=" + coachId + "&wage=" + (coachWants - 1)
                + "&seasons=2").statusCode());
        HttpResponse<String> coached = post("/career/staff/coach", "id=" + coachId + "&wage=" + coachWants
                + "&seasons=2");
        assertEquals(200, coached.statusCode(), coached::body);
        assertTrue(get("/career").contains("is your new batting coach"));

        // Sponsors: offers wait at the start, and the hub points to them
        assertTrue(get("/career").contains("/career/sponsors"));
        // The main shirt's sponsor, with its badge, is on the hub once signed
        Matcher shirt = Pattern.compile("name=\"offer\" value=\"(SHIRT\\|\\|([^\"]+))\"")
                .matcher(get("/career/sponsors"));
        assertTrue(shirt.find(), "the main shirt is offered at the start");
        assertFalse(get("/career").contains("Shirt sponsor"));
        assertEquals(200, post("/career/sponsors/accept", "offer=" + enc(shirt.group(1).replace("&#39;", "'")))
                .statusCode());
        String sponsored = get("/career");
        assertTrue(sponsored.contains("Shirt sponsor") && sponsored.contains(shirt.group(2))
                && sponsored.contains("st-sponsor-badge"), sponsored);
        String sponsors = get("/career/sponsors");
        String offer = first(sponsors, "name=\"offer\" value=\"([^\"]+)\"").replace("&#39;", "'");
        String sponsor = offer.substring(offer.lastIndexOf('|') + 1);
        assertTrue(sponsors.contains((SponsorProfile.of(sponsor).description(CricketGlossary.GLOSSARY.sponsorLines()) + ".").replace("'", "&#39;")), sponsors);
        assertTrue(sponsors.contains("class=\"st-sponsor-badge"), sponsors);
        // A sponsor that would sell its food or drink at the ground says so
        assertTrue(!Concessions.caterer(sponsor) || sponsors.contains("more on food and drink"), sponsors);
        assertEquals(409, post("/career/sponsors/accept", "offer=nonsense").statusCode());
        assertEquals(200, post("/career/sponsors/negotiate", "offer=" + enc(offer)).statusCode());
        assertEquals(409, post("/career/sponsors/negotiate", "offer=" + enc(offer)).statusCode());
        String after = get("/career/sponsors");
        if (after.contains("name=\"offer\" value=\"" + offer + "\"")) {
            assertEquals(200, post("/career/sponsors/accept", "offer=" + enc(offer)).statusCode());
            assertTrue(get("/career/sponsors").contains("id=\"deals\""));
        }
        String again = get("/career/sponsors");
        if (again.contains("name=\"offer\"")) {
            String next = first(again, "name=\"offer\" value=\"([^\"]+)\"").replace("&#39;", "'");
            assertEquals(200, post("/career/sponsors/decline", "offer=" + enc(next)).statusCode());
        }

        // Ticket prices
        String tickets = get("/career/tickets");
        assertTrue(tickets.contains("T20: what a price would draw") && tickets.contains("id=\"projections-fourDay\""),
                tickets);
        assertEquals(409, post("/career/tickets", "fourDay=100000&oneDay=20&t20=20").statusCode());
        String priced = post("/career/tickets", "fourDay=17&oneDay=24&t20=31").body();
        assertTrue(priced.contains("id=\"price-fourDay\">£17") && priced.contains("id=\"price-oneDay\">£24")
                && priced.contains("id=\"price-t20\">£31"), priced);
        // The prices are shown where the money is managed, and on the hub
        assertTrue(get("/career/finances").contains("Four-day £17, One-day £24, T20 £31"));
        assertTrue(get("/career").contains("Four-day £17, One-day £24, T20 £31"));
        assertEquals(200, post("/career/tickets/reset", "").statusCode());

        // The stadium
        String stadium = get("/career/stadium");
        assertTrue(stadium.contains("Ground grading"), stadium);
        // The rope and the pitches the ground leans to
        assertTrue(stadium.matches("(?s).*id=\"boundary\">\\d+ m [a-z].*"), stadium);
        assertTrue(stadium.matches("(?s).*id=\"leaning\">Tends to produce [a-z]+.*"), stadium);
        // The head groundsperson, and the free ones who'd come for what they want and not a penny less
        assertTrue(stadium.contains("id=\"groundsperson\"") && stadium.contains("id=\"groundspeople\""), stadium);
        String hireable = first(stadium, "name=\"id\" value=\"(\\d+)\"");
        String wants = first(stadium, "name=\"wage\" value=\"(\\d+)\"");
        assertEquals(409, post("/career/stadium/groundsperson", "id=" + hireable + "&wage="
                + (Long.parseLong(wants) - 1) + "&seasons=2").statusCode());
        HttpResponse<String> hired = post("/career/stadium/groundsperson", "id=" + hireable + "&wage=" + wants
                + "&seasons=2");
        assertEquals(200, hired.statusCode(), hired::body);
        assertTrue(get("/career").contains("is your new head groundsperson"));
        // Asking for pitches: standing ones for each format, and one for a single home fixture
        assertEquals(400, post("/career/stadium/pitches", "FOUR_DAY=SWAMP").statusCode());
        String asked = post("/career/stadium/pitches", "FOUR_DAY=DUSTBOWL&ONE_DAY=&T20=ROAD").body();
        assertTrue(asked.contains("<option value=\"DUSTBOWL\" selected>") && asked.contains(
                "<option value=\"ROAD\" selected>"), asked);
        String fixtures = get("/career/fixtures?club=mine");
        String fixture = first(fixtures, "name=\"fixtureId\" value=\"(\\d+)\"");
        assertEquals(409, post("/career/fixtures/pitch", "fixtureId=-1&type=ROAD").statusCode());
        String single = post("/career/fixtures/pitch", "fixtureId=" + fixture + "&type=GREEN_SEAMER").body();
        assertTrue(single.contains("<option value=\"GREEN_SEAMER\" selected>"), single);
        String project = first(stadium, "name=\"project\">\\s*<option value=\"([^\"]+)\">").replace("&#39;", "'");
        assertEquals(400, post("/career/stadium/build", "project=" + enc(project) + "&funding=NOPE").statusCode());
        assertEquals(409, post("/career/stadium/build", "project=nothing&funding=CASH").statusCode());
        HttpResponse<String> built = post("/career/stadium/build", "project=" + enc(project) + "&funding=LOAN");
        assertEquals(200, built.statusCode(), built::body);
        assertTrue(get("/career/stadium").contains("Under way"));
        String borrowed = get("/career/finances");
        assertTrue(borrowed.contains("12% interest") && borrowed.contains("id=\"profitAndLoss\"")
                && borrowed.contains("id=\"upcoming\"") && borrowed.contains("id=\"history\"")
                && borrowed.contains("Lowest expected balance"), borrowed);

        // Carrying on settles offers left alone, and results show crowds once a home fixture is played
        String hub = post("/career/continue", "").body();
        assertTrue(hub.contains("Your fixture"), hub);
    }
}
