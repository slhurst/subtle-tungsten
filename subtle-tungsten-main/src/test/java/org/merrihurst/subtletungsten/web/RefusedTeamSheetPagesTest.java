package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A team sheet that's refused comes back with why, and with every choice as the user sent it, whichever rule refused it.
 * What can't be shown any more, of a player who has left or can't play now, is left out and the rest kept.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RefusedTeamSheetPagesTest {

    private static final int CLUB = 18;
    private static final String AS_SENT = "This is the side as you sent it, which hasn't been saved.";
    /** The first match of the season, which the pre-season isn't waiting on, so its side can only be saved. */
    private static final Career FOUNDED = Worlds.ENGINE.found("Sam", OptionalInt.of(CLUB), 42);

    @LocalServerPort
    int port;

    @Autowired
    CareerRepository careers;

    @Autowired
    SquadDesk desk;

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    private final UUID client = UUID.randomUUID();
    private Fixture fixture;
    /** The sheet as it opens, which each test changes as the user would before sending it. */
    private Sheet sheet;

    /**
     * The choices on a team sheet.
     *
     * @param places  each player's place, by their id: a number in the order, or "R" for a reserve
     * @param keeper  who is marked to keep, or {@code null}
     * @param captain who is marked to captain, or {@code null}
     */
    private record Sheet(Map<Integer, String> places, Integer keeper, Integer captain) {

        private static final Pattern PLACES = Pattern.compile("name=\"slot_(\\d+)\"[^>]*>(.*?)</select>", Pattern.DOTALL);
        private static final Pattern CHOSEN = Pattern.compile("<option value=\"([^\"]*)\" selected>");

        static Sheet on(String page) {
            Map<Integer, String> places = new TreeMap<>();
            Matcher selects = PLACES.matcher(page);
            while (selects.find()) {
                List<String> chosen = CHOSEN.matcher(selects.group(2)).results().map(m -> m.group(1)).toList();
                assertEquals(1, chosen.size(), selects.group());
                if (!chosen.getFirst().isEmpty()) {
                    places.put(Integer.parseInt(selects.group(1)), chosen.getFirst());
                }
            }
            return new Sheet(places, marked(page, "keeper"), marked(page, "captain"));
        }

        private static Integer marked(String page, String name) {
            List<String> marked = Pattern.compile("name=\"" + name + "\" value=\"(\\d+)\" checked").matcher(page).results()
                    .map(m -> m.group(1)).toList();
            assertTrue(marked.size() <= 1, name + ": " + marked);
            return marked.isEmpty() ? null : Integer.valueOf(marked.getFirst());
        }

        Sheet with(int player, String place) {
            Map<Integer, String> changed = new TreeMap<>(places);
            if (place == null) {
                changed.remove(player);
            } else {
                changed.put(player, place);
            }
            return new Sheet(changed, keeper, captain);
        }

        Sheet without(Collection<Integer> players) {
            Sheet left = this;
            for (int player : players) {
                left = left.with(player, null);
            }
            return new Sheet(left.places, players.contains(keeper) ? null : keeper,
                    players.contains(captain) ? null : captain);
        }

        Sheet keptBy(Integer player) {
            return new Sheet(places, player, captain);
        }

        Sheet captainedBy(Integer player) {
            return new Sheet(places, keeper, player);
        }

        /** Who bats at a place. */
        int at(int place) {
            return places.entrySet().stream().filter(e -> e.getValue().equals(String.valueOf(place)))
                    .mapToInt(Map.Entry::getKey).findFirst().orElseThrow();
        }

        /** Somebody in the XI who neither keeps nor captains. */
        int another() {
            return places.entrySet().stream().filter(e -> !e.getValue().equals("R")).map(Map.Entry::getKey)
                    .filter(id -> !id.equals(keeper) && !id.equals(captain)).findFirst().orElseThrow();
        }

        String form(long fixtureId, String action) {
            StringBuilder form = new StringBuilder("fixtureId=" + fixtureId + "&action=" + action);
            places.forEach((id, place) -> form.append("&slot_").append(id).append('=').append(place));
            return form.append(keeper == null ? "" : "&keeper=" + keeper)
                    .append(captain == null ? "" : "&captain=" + captain).toString();
        }
    }

    @BeforeEach
    void openTheSheet() throws Exception {
        careers.start(client, FOUNDED);
        fixture = desk.nextFixture(FOUNDED).orElseThrow();
        Sheet opened = Sheet.on(get());
        // In an order nobody but the user would choose, so that no default could pass for it
        int first = opened.at(1);
        int last = opened.at(11);
        sheet = opened.with(first, "11").with(last, "1");
        sheet = sheet.captainedBy(sheet.another());
    }

    @Test
    void aCaptainWhoIsNotInTheSide() throws Exception {
        refused(sheet.captainedBy(leftOut()), "The captain must be in the side");
        int reserve = sheet.places().entrySet().stream().filter(e -> e.getValue().equals("R"))
                .mapToInt(Map.Entry::getKey).findFirst().orElseThrow();
        refused(sheet.captainedBy(reserve), "The captain must be in the side");
    }

    @Test
    void noCaptainIsKeptAsNone() throws Exception {
        refused(sheet.captainedBy(null).keptBy(null), "An XI needs a wicketkeeper");
    }

    @Test
    void anotherCaptainThanTheClubCaptain() throws Exception {
        change(career -> desk.appoint(career, sheet.at(5)));
        Sheet sent = sheet.captainedBy(sheet.at(6));
        String page = refused(sent, " is club captain, and captains whenever they play");
        assertTrue(page.contains("data-club-captain=\"" + sheet.at(5) + "\""), "so the sheet says so as it's changed");
        refused(sent.captainedBy(leftOut()), "The captain must be in the side");
    }

    @Test
    void noKeeperOrOneWhoIsNotInTheSide() throws Exception {
        refused(sheet.keptBy(null), "An XI needs a wicketkeeper");
        int keeper = sheet.keeper();
        int place = Integer.parseInt(sheet.places().get(keeper));
        refused(sheet.with(keeper, "R").with(leftOut(), String.valueOf(place)), "An XI needs a wicketkeeper");
    }

    @Test
    void aKeeperWhoDoesNotKeep() throws Exception {
        // The sheet has no mark for them to keep, so only the rest can come back
        int batter = roster().stream().filter(c -> sheet.places().containsKey(c.player().id())
                && !sheet.places().get(c.player().id()).equals("R") && !Cricketer.player(c.player()).wicketkeeper())
                .mapToInt(c -> c.player().id()).findFirst().orElseThrow();
        refused(sheet.keptBy(batter), sheet.keptBy(null), " isn&#39;t a wicketkeeper");
    }

    @Test
    void twoInTheSamePlace() throws Exception {
        refused(sheet.with(sheet.at(4), "7"), "Two players are set to bat in the same place");
    }

    @Test
    void tooFewOrNobody() throws Exception {
        refused(sheet.with(sheet.another(), null).captainedBy(null), "An XI is eleven different players");
        refused(new Sheet(Map.of(), null, null), "An XI is eleven different players");
    }

    @Test
    void tooManyFromOverseas() throws Exception {
        List<Integer> xi = List.of(sheet.at(2), sheet.at(3), sheet.at(4), sheet.at(5));
        change(career -> career.withMarket(career.market().withPlayers(career.market().players().stream()
                .map(p -> xi.contains(p.id()) ? new LeaguePlayer(p.id(), p.athlete(), p.age(), p.nationality(), true,
                        p.potential(), p.category(), p.acclaim()) : p).toList())));
        refused(sheet, "An XI has at most ");
    }

    @Test
    void somebodyInjuredSinceTheSheetWasOpened() throws Exception {
        int hurt = sheet.another();
        injure(List.of(hurt));
        refused(sheet, sheet.without(List.of(hurt)), " is injured");
        injure(List.of(sheet.captain()));
        refused(sheet, sheet.without(List.of(hurt, sheet.captain())), " is injured");
    }

    @Test
    void somebodyAtWorkSinceTheSheetWasOpened() throws Exception {
        // With only part-time contracts somebody is at work in one of the season's matches
        change(career -> career.withMarket(career.market().withContracts(career.market().contracts().stream()
                .map(c -> c.clubId() == CLUB 
                        ? new Contract(c.playerId(), CLUB, c.annualWage(), c.expirySeason(), false) : c).toList())));
        Career career = careers.get(client).orElseThrow();
        for (Fixture each : career.competition().fixtures().stream().filter(f -> f.involves(CLUB)).toList()) {
            List<Integer> working = desk.candidates(career, each).stream().filter(c -> !c.available())
                    .map(c -> c.player().id()).toList();
            List<Integer> missing = working.stream()
                    .filter(id -> !sheet.places().getOrDefault(id, "R").equals("R")).toList();
            if (!missing.isEmpty() && desk.candidates(career, each).size() - working.size() >= 11) {
                fixture = each;
                refused(sheet, sheet.without(working), " can&#39;t get the time off work");
                return;
            }
        }
        throw new AssertionError("nobody was ever at work");
    }

    @Test
    void somebodyWhoHasLeftTheClub() throws Exception {
        int gone = sheet.another();
        int stranger = 999_999;
        Sheet sent = sheet.with(stranger, sheet.places().get(gone)).with(gone, null);
        refused(sent, sent.without(List.of(stranger)), "A player picked has left the club");
        refused(sent.captainedBy(stranger).keptBy(stranger), sent.without(List.of(stranger)).captainedBy(null)
                .keptBy(null), "A player picked has left the club");
    }

    @Test
    void moreThanCanPlayNow() throws Exception {
        // All but nine are hurt, so the last places in the order aren't there to choose any more, but still show
        List<Integer> fit = new ArrayList<>(List.of(sheet.keeper(), sheet.captain()));
        for (int place : new int[]{11, 10, 1, 2, 3, 4, 5, 6, 7, 8, 9}) {
            if (fit.size() < 9 && !fit.contains(sheet.at(place))) {
                fit.add(sheet.at(place));
            }
        }
        List<Integer> hurt = roster().stream().map(c -> c.player().id()).filter(id -> !fit.contains(id)).toList();
        injure(hurt);
        Sheet left = sheet.without(hurt);
        refused(sheet, left, " is injured");
        refused(left.with(left.another(), null), "You can only field 9 players, so pick 9 different ones");
    }

    @Test
    void aMatchThatIsNotNext() throws Exception {
        for (String action : List.of("play", "simulate")) {
            String page = post(sheet.form(fixture.id(), action));
            assertTrue(page.contains("so its side can only be saved"), page);
            assertEquals(sheet, Sheet.on(page));
        }
    }

    @Test
    void theSideSavedBeforeStillStands() throws Exception {
        assertTrue(post(sheet.form(fixture.id(), "save")).contains("This is the side you saved for this match"));
        String page = refused(sheet.with(sheet.at(4), "7"), "Two players are set to bat in the same place");
        assertTrue(page.contains("The one you saved before still stands."), page);
        assertEquals(sheet, Sheet.on(get()));
    }

    @Test
    void whatNoSheetOffersIsNotASide() throws Exception {
        for (String field : List.of("slot_1=x", "slot_x=1", "slot_1=0", "slot_1=12", "captain=x", "keeper=x")) {
            assertEquals(400, send(request().header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("fixtureId=" + fixture.id() + "&action=save&" + field)))
                    .statusCode(), field);
        }
        // The same player twice over is one player, in one place
        String twice = post(sheet.form(fixture.id(), "save") + "&slot_0" + sheet.at(4) + "=7");
        assertTrue(twice.contains("id=\"message\""), twice);
    }

    private String refused(Sheet sent, String why) throws Exception {
        return refused(sent, sent, why);
    }

    /**
     * Sends a sheet that's to be refused.
     *
     * @param shown what of it can still be shown
     */
    private String refused(Sheet sent, Sheet shown, String why) throws Exception {
        String page = post(sent.form(fixture.id(), "save"));
        Matcher message = Pattern.compile("id=\"message\">([^<]*)<").matcher(page);
        assertTrue(message.find(), page);
        assertTrue(message.group(1).contains(why), message.group(1));
        assertEquals(shown, Sheet.on(page));
        assertTrue(page.contains(AS_SENT), page);
        assertFalse(page.contains("aria-pressed=\"true\""), "it's neither of the sides a sheet starts from");
        return page;
    }

    /** Somebody who could play but is in neither the XI nor the reserves. */
    private int leftOut() {
        return roster().stream().filter(Candidate::available).mapToInt(c -> c.player().id())
                .filter(id -> !sheet.places().containsKey(id)).findFirst().orElseThrow();
    }

    private List<Candidate> roster() {
        return desk.candidates(careers.get(client).orElseThrow(), fixture);
    }

    private void injure(Collection<Integer> players) {
        change(career -> {
            Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
            players.forEach(id -> conditions.put(id, new PlayerCondition(0, 0, 0, 10_000, 0)));
            return career.withSquads(career.squads().withConditions(conditions));
        });
    }

    private void change(UnaryOperator<Career> change) {
        careers.update(client, career -> CareerRepository.Change.of(change.apply(career.orElseThrow()), null));
    }

    private String get() throws IOException, InterruptedException {
        return body(send(request()));
    }

    private String post(String form) throws IOException, InterruptedException {
        return body(send(request().header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))));
    }

    private static String body(HttpResponse<String> response) {
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/career/squad/pick"))
                .header("Cookie", ClientSession.CLIENT_ID_COOKIE + "=" + client);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
