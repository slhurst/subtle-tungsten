package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a team sheet starts from: the selectors' side, the side the user saved, or their last side in the format with
 * whoever can't play replaced.
 */
class TeamSheetTest {

    private static final SquadDesk DESK = new SquadDesk(Worlds.CLUBS);

    private final Career career = Worlds.founded();
    private final Fixture fixture = DESK.nextFixture(career).orElseThrow();

    @Test
    void aSheetStartsFromTheSelectorsSideUntilTheUserSavesOne() {
        SquadDesk.TeamSheet sheet = DESK.sheet(career, fixture);
        assertEquals(DESK.suggest(career, fixture), sheet.side());
        assertFalse(sheet.saved());
        assertFalse(sheet.lastSideKnown(), "nothing has been played");
        assertEquals(Desk.Start.SELECTORS, sheet.from());

        Selection suggested = sheet.side();
        Career picked = DESK.pick(career, fixture.id(), suggested.xi().reversed(), Set.of(), suggested.specialistId());
        SquadDesk.TeamSheet saved = DESK.sheet(picked, fixture);
        assertTrue(saved.saved());
        assertEquals(suggested.xi().reversed(), saved.side().xi());
    }

    @Test
    void aPlayedPickIsTheLastSideOfItsFormat() {
        Career played = lastSide(career, DESK.suggest(career, fixture).xi().reversed());
        Desk desk = played.squads().desk();
        assertTrue(desk.picks().isEmpty(), "the pick was for the fixture played");
        assertEquals(DESK.suggest(career, fixture).xi().reversed(),
                desk.lastSides().get(fixture.format().name()).xi());
        assertEquals(Desk.Start.LAST_SIDE, desk.startFrom());
        assertEquals(Desk.Start.LAST_SIDE, desk.forNewClub().startFrom(), "how the user likes to start goes with them");
        assertTrue(desk.forNewClub().lastSides().isEmpty(), "the old club's sides don't");
    }

    @Test
    void theLastSideIsStartedFromWhenTheUserPrefersIt() {
        List<Integer> order = DESK.suggest(career, fixture).xi().reversed();
        Career played = lastSide(career, order);
        SquadDesk.TeamSheet sheet = DESK.sheet(played, fixture);
        assertFalse(sheet.saved());
        assertTrue(sheet.lastSideKnown());
        assertEquals(order, sheet.side().xi());
        assertEquals(List.of(), sheet.changes());

        SquadDesk.TeamSheet selectors = DESK.sheet(DESK.startFrom(played, fixture.id(), Desk.Start.SELECTORS),
                fixture);
        assertEquals(DESK.suggest(career, fixture), selectors.side());
        assertTrue(selectors.lastSideKnown());
    }

    @Test
    void whoeverOfTheLastSideCantPlayIsReplacedInTheirPlace() {
        Selection suggested = DESK.suggest(career, fixture);
        List<Integer> order = suggested.xi().reversed();
        Career played = lastSide(career, order);
        int keeper = suggested.specialistId();
        int batter = order.stream().filter(id -> id != keeper).findFirst().orElseThrow();
        Career hurt = injure(played, Set.of(keeper, batter));

        SquadDesk.TeamSheet sheet = DESK.sheet(hurt, fixture);
        List<Integer> xi = sheet.side().xi();
        assertFalse(xi.contains(keeper) || xi.contains(batter), xi.toString());
        assertEquals(order.indexOf(batter), xi.indexOf(firstNewcomer(order, xi, order.indexOf(batter))));
        Map<Integer, Candidate> roster = byId(DESK.candidates(hurt, fixture));
        assertNotNull(sheet.side().specialistId());
        assertTrue(Cricketer.player(roster.get(sheet.side().specialistId()).player()).wicketkeeper(),
                "another keeper keeps");
        assertEquals(2, sheet.changes().size());
        assertTrue(sheet.changes().stream().allMatch(c -> c.contains(" is injured: ") && c.endsWith(" comes in")),
                sheet.changes().toString());
        assertNull(sheet.note());
        // As a starting point it's a side the user could save
        assertTrue(SquadDesk.chosen(hurt.withSquads(hurt.squads().withDesk(hurt.squads().desk()
                .withPick(fixture.id(), sheet.side()))), fixture, DESK.candidates(hurt, fixture)).isPresent());
    }

    @Test
    void theLastSideStillStandsWhenSomebodyMustStandInForItsKeeper() {
        Selection suggested = DESK.suggest(career, fixture);
        Career played = lastSide(career, suggested.xi().reversed());
        List<Candidate> roster = DESK.candidates(played, fixture).stream().map(c -> Cricketer.player(c.player())
                .wicketkeeper() ? new Candidate(c.player(), c.condition(), false) : c).toList();
        SquadDesk.TeamSheet sheet = DESK.sheet(played, fixture, roster);
        assertNull(sheet.note());
        assertNull(sheet.side().specialistId(), "the user chooses who stands in");
        assertFalse(sheet.side().xi().contains(suggested.specialistId()));
        long kept = sheet.side().xi().stream().filter(suggested.xi()::contains).count();
        assertTrue(kept >= 9, "the rest of the last side plays: " + kept);
    }

    @Test
    void aPlayerWhoHasLeftIsReplacedToo() {
        Selection suggested = DESK.suggest(career, fixture);
        List<Integer> xi = new java.util.ArrayList<>(suggested.xi());
        int gone = xi.stream().filter(id -> id != suggested.specialistId().intValue()).findFirst().orElseThrow();
        // One no longer on the roster, as a player sold since would be
        xi.set(xi.indexOf(gone), 999_999);
        Selection last = new Selection(xi, xi, suggested.specialistId());
        Career played = career.withSquads(career.squads().withDesk(career.squads().desk()
                .withPick(fixture.id(), last).afterPlaying(List.of(fixture)).withStartFrom(Desk.Start.LAST_SIDE)));
        SquadDesk.TeamSheet sheet = DESK.sheet(played, fixture);
        assertFalse(sheet.side().xi().contains(999_999));
        assertEquals(1, sheet.changes().size());
        assertTrue(sheet.changes().getFirst().startsWith("A player has left the club: "), sheet.changes().toString());
    }

    @Test
    void aLastSideThatCantBeFieldedLeavesItToTheSelectors() {
        Selection suggested = DESK.suggest(career, fixture);
        // A side whose specialist can't keep wicket, which nothing on the sheet could have saved, but which shows the
        // selectors' side is the fallback
        int batter = suggested.xi().stream().filter(id -> id != suggested.specialistId().intValue()).findFirst()
                .orElseThrow();
        Selection unkept = new Selection(suggested.squad(), suggested.xi(), batter);
        Career played = career.withSquads(career.squads().withDesk(career.squads().desk()
                .withPick(fixture.id(), unkept).afterPlaying(List.of(fixture)).withStartFrom(Desk.Start.LAST_SIDE)));
        SquadDesk.TeamSheet sheet = DESK.sheet(played, fixture);
        assertEquals(suggested, sheet.side());
        assertTrue(sheet.note().contains("isn't a wicketkeeper"), sheet.note());
    }

    @Test
    void startingAgainPutsASavedSideAside() {
        Selection suggested = DESK.suggest(career, fixture);
        Career picked = DESK.pick(career, fixture.id(), suggested.xi().reversed(), Set.of(), suggested.specialistId());
        Career again = DESK.startFrom(picked, fixture.id(), Desk.Start.LAST_SIDE);
        assertTrue(DESK.picked(again, fixture).isEmpty());
        assertEquals(Desk.Start.LAST_SIDE, again.squads().desk().startFrom());
        SquadDesk.TeamSheet sheet = DESK.sheet(again, fixture);
        assertEquals(suggested, sheet.side(), "with no last side in the format the selectors' is shown");
        assertFalse(sheet.lastSideKnown());
    }

    @Test
    void aDeskSavedWithoutSidesStartsFromTheSelectors() {
        // As a career saved before team sheets remembered sides reads
        Desk old = new Desk(Map.of(), List.of(), List.of(), List.of(), null, null, null);
        assertTrue(old.lastSides().isEmpty());
        assertEquals(Desk.Start.SELECTORS, old.startFrom());
    }

    @Test
    void confirmingTheSelectorsCaptainLeavesItToThem() {
        Selection suggested = DESK.suggest(career, fixture);
        List<Candidate> roster = DESK.candidates(career, fixture);
        Integer theirs = CricketLineUp.captainIn(suggested, roster);
        assertNotNull(theirs);
        Career confirmed = DESK.pick(career, fixture.id(), suggested.xi(), Set.of(), suggested.specialistId(), theirs);
        assertNull(DESK.picked(confirmed, fixture).orElseThrow().captainId(),
                "so it takes nothing from anyone in the dressing room");
        int another = suggested.xi().stream().filter(id -> !id.equals(theirs)).findFirst().orElseThrow();
        Career named = DESK.pick(career, fixture.id(), suggested.xi(), Set.of(), suggested.specialistId(), another);
        assertEquals(another, DESK.picked(named, fixture).orElseThrow().captainId());
    }

    /**
     * @return the career as if the user had picked the side in this order for the fixture and it had been played,
     * preferring to start from it
     */
    private Career lastSide(Career from, List<Integer> order) {
        Selection suggested = DESK.suggest(from, fixture);
        Career picked = DESK.pick(from, fixture.id(), order, Set.of(), suggested.specialistId());
        return picked.withSquads(picked.squads().withDesk(picked.squads().desk().afterPlaying(List.of(fixture))
                .withStartFrom(Desk.Start.LAST_SIDE)));
    }

    private Career injure(Career from, Set<Integer> players) {
        Map<Integer, PlayerCondition> conditions = new HashMap<>(from.squads().conditions());
        players.forEach(id -> conditions.put(id, new PlayerCondition(0, 0, 0, 10_000, 0)));
        return from.withSquads(from.squads().withConditions(conditions));
    }

    private static Integer firstNewcomer(List<Integer> before, List<Integer> after, int at) {
        Integer newcomer = after.get(at);
        assertFalse(before.contains(newcomer), "someone new comes into the place");
        return newcomer;
    }

    private static Map<Integer, Candidate> byId(List<Candidate> roster) {
        Map<Integer, Candidate> byId = new HashMap<>();
        roster.forEach(c -> byId.put(c.player().id(), c));
        return byId;
    }
}
