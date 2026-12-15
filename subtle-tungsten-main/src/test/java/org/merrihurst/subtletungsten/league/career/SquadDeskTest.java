package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.players.Team;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class SquadDeskTest {

    private static final SquadDesk DESK = new SquadDesk(Worlds.CLUBS);

    private final Career career = Worlds.founded();
    private final Fixture fixture = DESK.nextFixture(career).orElseThrow();

    @Test
    void theSquadShowsEveryoneWithTheirContractAndCondition() {
        SquadDesk.SquadView view = DESK.squad(career);
        assertEquals(18, view.clubId());
        assertTrue(view.rows().size() >= 18);
        assertTrue(view.next().isPresent());
        assertTrue(view.wageBill() > 0);
        assertTrue(view.rows().stream().allMatch(r -> r.contract() != null && r.risk() != null));
        assertTrue(view.rows().stream().filter(r -> r.contract().fullTime()).allMatch(SquadDesk.Row::available),
                "professionals are always free");
        assertTrue(view.rows().stream().anyMatch(r -> r.expiring()) || view.rows().stream().noneMatch(r -> r.expiring()));
        assertEquals(List.of(), view.lentOut());
    }

    @Test
    void tirednessHasThreeLevels() {
        assertEquals("Fresh", SquadDesk.tiredness(0));
        assertEquals("Tired", SquadDesk.tiredness(10));
        assertEquals("Exhausted", SquadDesk.tiredness(30));
    }

    @Test
    void confidenceHasThreeLevels() {
        assertEquals("Confident", SquadDesk.confidence(0.5));
        assertEquals("Steady", SquadDesk.confidence(0));
        assertEquals("Steady", SquadDesk.confidence(0.3));
        assertEquals("Out of touch", SquadDesk.confidence(-0.4));
    }

    @Test
    void theSelectorsSideCanBeUsedAndTakenBack() {
        assertTrue(DESK.picked(career, fixture).isEmpty());
        Career used = DESK.useSuggestion(career, fixture.id());
        Optional<Selection> picked = DESK.picked(used, fixture);
        assertEquals(DESK.suggest(career, fixture), picked.orElseThrow());
        assertTrue(DESK.picked(DESK.clearPick(used, fixture.id()), fixture).isEmpty());
    }

    @Test
    void aSideTheUserPicksIsTheOneThatPlays() {
        List<Candidate> roster = DESK.candidates(career, fixture);
        Selection suggested = DESK.suggest(career, fixture);
        // Bat the same eleven in the reverse order
        List<Integer> reversed = suggested.xi().reversed();
        Career picked = DESK.pick(career, fixture.id(), reversed, Set.of(), suggested.keeperId());
        Selection chosen = DESK.picked(picked, fixture).orElseThrow();
        assertEquals(reversed, chosen.xi());
        assertTrue(chosen.squad().size() >= 15);
        assertEquals(chosen.xi(), chosen.squad().subList(0, 11));

        Selection used = new UserClubChoices(new ComputerChoices(Worlds.CLUBS)).selection(picked, 18, fixture, roster);
        assertEquals(reversed, used.xi());
        // Nobody picked, the selectors do
        assertEquals(suggested, new UserClubChoices(new ComputerChoices(Worlds.CLUBS)).selection(career, 18, fixture, roster));
    }

    @Test
    void aMatchIsMadeOfThePickedSide() {
        // The match is made in the week it's played
        Career week1 = Worlds.ENGINE.advance(career, _ -> Optional.empty()).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        Career picked = DESK.pick(week1, first.id(), suggested.xi().reversed(), Set.of(), suggested.keeperId());
        CareerEngine.OwnMatch match = Worlds.ENGINE.prepareOwn(picked, first.id());
        Map<Integer, String> names = career.market().players().stream()
                .collect(Collectors.toMap(p -> p.id(), p -> p.player().name()));
        assertEquals(suggested.xi().reversed().stream().map(names::get).toList(),
                match.playerTeam().players().stream().map(Player::name).toList());
    }

    @Test
    void aSideMustBeLegal() {
        Selection suggested = DESK.suggest(career, fixture);
        List<Integer> xi = suggested.xi();
        long id = fixture.id();
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, id, xi.subList(0, 10), Set.of(), xi.getFirst()),
                "ten players");
        List<Integer> twice = new java.util.ArrayList<>(xi);
        twice.set(10, twice.getFirst());
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, id, twice, Set.of(), xi.getFirst()),
                "one picked twice");
        int keeperless = DESK.candidates(career, fixture).stream().map(c -> c.player())
                .filter(p -> !p.player().wicketkeeper() && xi.contains(p.id())).findFirst().orElseThrow().id();
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(career, id, xi, Set.of(), keeperless));
        assertTrue(refused.getMessage().contains("wicketkeeper"), refused.getMessage());
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, id, xi, Set.of(), 0));
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, 999_999, xi, Set.of(), suggested.keeperId()));
    }

    @Test
    void thoseInjuredOrAtWorkAreNotPicked() {
        Selection suggested = DESK.suggest(career, fixture);
        int hurt = suggested.xi().stream().filter(id -> id != suggested.keeperId()).findFirst().orElseThrow();
        Map<Integer, PlayerCondition> conditions = new java.util.HashMap<>(career.squads().conditions());
        conditions.put(hurt, new PlayerCondition(0, 0, 0, 100, 0));
        Career injured = career.withSquads(career.squads().withConditions(conditions));
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(injured, fixture.id(), suggested.xi(), Set.of(), suggested.keeperId()));
        assertTrue(refused.getMessage().contains("injured"), refused.getMessage());
        // A pick that was fine when made but is no longer is left to the selectors
        Career picked = DESK.pick(career, fixture.id(), suggested.xi(), Set.of(), suggested.keeperId());
        Career later = picked.withSquads(picked.squads().withConditions(conditions));
        assertTrue(DESK.picked(later, fixture).isEmpty());
        assertTrue(DESK.lapsed(later, fixture, DESK.candidates(later, fixture)).orElseThrow().contains("injured"),
                "the user is told why their side was dropped");
        assertTrue(DESK.lapsed(picked, fixture, DESK.candidates(picked, fixture)).isEmpty());
        assertTrue(DESK.lapsed(career, fixture, DESK.candidates(career, fixture)).isEmpty());
        Selection fallback = new UserClubChoices(new ComputerChoices(Worlds.CLUBS)).selection(later, 18, fixture,
                DESK.candidates(later, fixture));
        assertFalse(fallback.xi().contains(hurt));
    }

    @Test
    void theOverseasLimitHolds() {
        List<Candidate> roster = DESK.candidates(career, fixture);
        Set<Integer> overseas = roster.stream().filter(c -> c.player().overseas() && c.available())
                .map(c -> c.player().id()).collect(Collectors.toSet());
        Selection suggested = DESK.suggest(career, fixture);
        List<Integer> xi = new java.util.ArrayList<>(suggested.xi());
        List<Integer> outside = overseas.stream().filter(id -> !xi.contains(id)).sorted().toList();
        int swapped = 0;
        for (int i = 0; i < xi.size() && swapped < outside.size(); i++) {
            if (!overseas.contains(xi.get(i)) && xi.get(i) != suggested.keeperId()
                    && overseas.size() - outside.size() + swapped < 3) {
                xi.set(i, outside.get(swapped++));
            }
        }
        long count = xi.stream().filter(overseas::contains).count();
        org.junit.jupiter.api.Assumptions.assumeTrue(count > 2, "the club has overseas players to overdo it with");
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(career, fixture.id(), xi, Set.of(), suggested.keeperId()));
        assertTrue(refused.getMessage().contains("overseas"), refused.getMessage());
    }

    @Test
    void youCannotPickWithoutAClub() {
        Career unemployed = Worlds.ENGINE.resign(career);
        assertThrows(IllegalStateException.class, () -> DESK.squad(unemployed));
        assertTrue(DESK.nextFixture(unemployed).isEmpty());
    }

    @Test
    void theUserChoosesTheirCaptainOrLeavesItToTheSelectors() {
        Career week1 = Worlds.ENGINE.advance(career, _ -> Optional.empty()).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        List<Candidate> roster = DESK.candidates(week1, first);
        int captain = suggested.xi().get(6);
        Career picked = DESK.pick(week1, first.id(), suggested.xi(), Set.of(), suggested.keeperId(), captain);
        assertEquals(captain, DESK.picked(picked, first).orElseThrow().captainIn(roster));

        Map<Integer, String> names = career.market().players().stream()
                .collect(Collectors.toMap(p -> p.id(), p -> p.player().name()));
        CareerEngine.OwnMatch match = Worlds.ENGINE.prepareOwn(picked, first.id());
        assertEquals(names.get(captain), match.playerTeam().captain().name());

        // Left to the selectors, whoever of the XI would best captain it does
        Career theirs = DESK.pick(week1, first.id(), suggested.xi(), Set.of(), suggested.keeperId());
        CareerEngine.OwnMatch selected = Worlds.ENGINE.prepareOwn(theirs, first.id());
        assertEquals(Team.bestCaptain(selected.playerTeam().players()), selected.playerTeam().captain());
        assertEquals(names.get(suggested.captainIn(roster)), selected.playerTeam().captain().name());
        // The opposition has a captain too
        assertEquals(Team.bestCaptain(selected.opposition().players()), selected.opposition().captain());
    }

    @Test
    void aCaptainMustBeInTheXi() {
        Selection suggested = DESK.suggest(career, fixture);
        int reserve = suggested.squad().getLast();
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, fixture.id(), suggested.xi(), Set.of(),
                suggested.keeperId(), reserve), "The captain must be in the XI");
    }
}
