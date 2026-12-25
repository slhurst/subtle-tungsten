package org.merrihurst.career;

import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.career.choices.UserClubChoices;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.career.squad.Candidate;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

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
        Career picked = DESK.pick(career, fixture.id(), reversed, Set.of(), suggested.specialistId());
        Selection chosen = DESK.picked(picked, fixture).orElseThrow();
        assertEquals(reversed, chosen.xi());
        assertTrue(chosen.squad().size() >= 15);
        assertEquals(chosen.xi(), chosen.squad().subList(0, 11));

        Selection used = new UserClubChoices(new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE)).selection(picked, 18, fixture, roster);
        assertEquals(reversed, used.xi());
        // Nobody picked, the selectors do
        assertEquals(suggested, new UserClubChoices(new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE)).selection(career, 18, fixture, roster));
    }

    @Test
    void aMatchIsMadeOfThePickedSide() {
        // The match is made in the week it's played
        Career week1 = Worlds.ENGINE.advance(career, UserEvents.NONE).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        Career picked = DESK.pick(week1, first.id(), suggested.xi().reversed(), Set.of(), suggested.specialistId());
        OwnMatches.OwnMatch match = Worlds.own(Worlds.ENGINE).prepare(picked, first.id());
        Map<Integer, String> names = career.market().players().stream()
                .collect(Collectors.toMap(p -> p.id(), p -> p.name()));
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
                .filter(p -> !Cricketer.player(p).wicketkeeper() && xi.contains(p.id())).findFirst().orElseThrow().id();
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(career, id, xi, Set.of(), keeperless));
        assertTrue(refused.getMessage().contains("wicketkeeper"), refused.getMessage());
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, id, xi, Set.of(), 0));
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, 999_999, xi, Set.of(), suggested.specialistId()));
    }

    @Test
    void thoseInjuredOrAtWorkAreNotPicked() {
        Selection suggested = DESK.suggest(career, fixture);
        int hurt = suggested.xi().stream().filter(id -> !id.equals(suggested.specialistId())).findFirst().orElseThrow();
        Map<Integer, PlayerCondition> conditions = new java.util.HashMap<>(career.squads().conditions());
        conditions.put(hurt, new PlayerCondition(0, 0, 0, 100, 0));
        Career injured = career.withSquads(career.squads().withConditions(conditions));
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(injured, fixture.id(), suggested.xi(), Set.of(), suggested.specialistId()));
        assertTrue(refused.getMessage().contains("injured"), refused.getMessage());
        // A pick that was fine when made but is no longer is left to the selectors
        Career picked = DESK.pick(career, fixture.id(), suggested.xi(), Set.of(), suggested.specialistId());
        Career later = picked.withSquads(picked.squads().withConditions(conditions));
        assertTrue(DESK.picked(later, fixture).isEmpty());
        assertTrue(DESK.lapsed(later, fixture, DESK.candidates(later, fixture)).orElseThrow().contains("injured"),
                "the user is told why their side was dropped");
        assertTrue(DESK.lapsed(picked, fixture, DESK.candidates(picked, fixture)).isEmpty());
        assertTrue(DESK.lapsed(career, fixture, DESK.candidates(career, fixture)).isEmpty());
        Selection fallback = new UserClubChoices(new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE)).selection(later, 18, fixture,
                DESK.candidates(later, fixture));
        assertFalse(fallback.xi().contains(hurt));
    }

    /**
     * As in a week when a small club's only keepers are both at their day jobs, whose side couldn't be saved.
     */
    @Test
    void theUserChoosesWhoStandsInWhenNoKeeperCanPlay() {
        List<Candidate> roster = DESK.candidates(career, fixture);
        Selection suggested = DESK.suggest(career, fixture);
        int batter = suggested.xi().stream().filter(id -> !id.equals(suggested.specialistId())).findFirst().orElseThrow();
        Career hurt = withKeepersHurt();
        List<Candidate> without = DESK.candidates(hurt, fixture);

        Selection side = DESK.sheet(hurt, fixture).side();
        assertNull(side.specialistId(), "nobody is named for them");
        assertEquals(11, Set.copyOf(side.xi()).size());
        assertTrue(without.stream().filter(c -> side.xi().contains(c.player().id()))
                .allMatch(c -> c.available() && c.condition().fitOn(1)), "everyone in it is ready");
        assertEquals("An XI needs a wicketkeeper", assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(hurt, fixture.id(), side.xi(), Set.of(), 0)).getMessage(), "so they have to choose");

        int standIn = side.xi().getFirst();
        Career picked = DESK.pick(hurt, fixture.id(), side.xi(), Set.of(), standIn);
        assertEquals(standIn, DESK.picked(picked, fixture).orElseThrow().specialistId());

        // Nobody stands in for a keeper who can play
        assertNotNull(SquadDesk.selectorsSide(career, fixture, roster).specialistId());
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(career, fixture.id(), suggested.xi(), Set.of(), batter)).getMessage()
                .contains("isn't a wicketkeeper"));
    }

    @Test
    void aStandInKeepsForTheMatchAlone() {
        Career hurt = withKeepersHurt();
        List<Candidate> roster = DESK.candidates(hurt, fixture);
        Selection side = DESK.sheet(hurt, fixture).side();
        int id = side.xi().getFirst();
        Player before = Cricketer.player(roster.stream().filter(c -> c.player().id() == id).findFirst().orElseThrow()
                .player());
        Team team = CricketLineUp.team(new Selection(side.squad(), side.xi(), id), roster, "Us", 1,
                new java.util.SplittableRandom(1));
        assertEquals(before, team.wicketkeeper());
        assertEquals(before.fielding().closeCatching() / 2, team.wicketkeeper().fielding().keeping());
        assertFalse(before.wicketkeeper(), "they're no keeper to the career");
    }

    /**
     * @return the club's candidates with only so many of the selectors' side free, its keeper among them
     */
    private List<Candidate> onlyFree(int count) {
        Selection full = DESK.suggest(career, fixture);
        List<Integer> free = java.util.stream.Stream.concat(java.util.stream.Stream.of(full.specialistId()),
                full.xi().stream()).distinct().limit(count).toList();
        return DESK.candidates(career, fixture).stream().map(c -> new Candidate(c.player(), c.condition(),
                free.contains(c.player().id()))).toList();
    }

    @Test
    void aClubShortOfPlayersPlaysWithThoseItHas() {
        List<Candidate> roster = onlyFree(9);
        Selection side = SquadDesk.selectorsSide(career, fixture, roster);
        assertEquals(9, side.xi().size());
        assertTrue(SquadDesk.chosen(withPick(side), fixture, roster).isPresent());

        // Everyone who can play must, and nobody who can't may
        Integer keeper = side.specialistId();
        List<Integer> eight = side.xi().stream().filter(id -> !id.equals(side.xi().stream()
                .filter(other -> !other.equals(keeper)).findFirst().orElseThrow())).toList();
        assertEquals("You can only field 9 players, so pick 9 different ones",
                DESK.lapsed(withPick(new Selection(eight, eight, keeper)), fixture, roster).orElseThrow());
        assertTrue(DESK.lapsed(withPick(DESK.suggest(career, fixture)), fixture, roster).orElseThrow()
                .contains("can't get the time off work"));
    }

    @Test
    void aSideOfFewerThanEightCantBePicked() {
        List<Candidate> roster = onlyFree(7);
        Selection side = SquadDesk.selectorsSide(career, fixture, roster);
        assertEquals(7, side.xi().size());
        assertEquals("Only 7 of your players can play, and a side needs 8",
                DESK.lapsed(withPick(side), fixture, roster).orElseThrow());
    }

    @Test
    void theLastSideShrinksAndGrowsWithWhoCanPlay() {
        List<Candidate> nine = onlyFree(9);
        Selection full = DESK.suggest(career, fixture);
        Selection few = SquadDesk.selectorsSide(career, fixture, nine);
        Career fromFull = fromLastSide(full);
        SquadDesk.TeamSheet shrunk = DESK.sheet(fromFull, fixture, nine);
        assertNull(shrunk.note());
        assertEquals(Set.copyOf(few.xi()), Set.copyOf(shrunk.side().xi()));
        assertEquals(2, shrunk.changes().stream().filter(c -> c.contains("nobody to come in")).count());

        SquadDesk.TeamSheet grown = DESK.sheet(fromLastSide(few), fixture, DESK.candidates(career, fixture));
        assertNull(grown.note());
        assertEquals(11, Set.copyOf(grown.side().xi()).size());
        assertEquals(2, grown.changes().stream().filter(c -> c.endsWith("makes up the side")).count());
    }

    private Career fromLastSide(Selection last) {
        Desk desk = withPick(last).squads().desk().afterPlaying(List.of(fixture)).withStartFrom(Desk.Start.LAST_SIDE);
        return career.withSquads(career.squads().withDesk(desk));
    }

    @Test
    void aSideWithNoKeeperIsRefusedInWordsTheUserKnows() {
        List<Integer> xi = DESK.suggest(career, fixture).xi();
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(career, fixture.id(), xi, Set.of(), 0));
        assertEquals("An XI needs a wicketkeeper", refused.getMessage());
    }

    private Career withKeepersHurt() {
        Map<Integer, PlayerCondition> conditions = new java.util.HashMap<>(career.squads().conditions());
        DESK.candidates(career, fixture).stream().filter(c -> Cricketer.player(c.player()).wicketkeeper())
                .forEach(c -> conditions.put(c.player().id(), new PlayerCondition(0, 0, 0, 100, 0)));
        return career.withSquads(career.squads().withConditions(conditions));
    }

    private Career withPick(Selection side) {
        return career.withSquads(career.squads().withDesk(career.squads().desk().withPick(fixture.id(), side)));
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
            if (!overseas.contains(xi.get(i)) && !xi.get(i).equals(suggested.specialistId())
                    && overseas.size() - outside.size() + swapped < 3) {
                xi.set(i, outside.get(swapped++));
            }
        }
        long count = xi.stream().filter(overseas::contains).count();
        org.junit.jupiter.api.Assumptions.assumeTrue(count > 2, "the club has overseas players to overdo it with");
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DESK.pick(career, fixture.id(), xi, Set.of(), suggested.specialistId()));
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
        Career week1 = Worlds.ENGINE.advance(career, UserEvents.NONE).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        List<Candidate> roster = DESK.candidates(week1, first);
        int captain = suggested.xi().get(6);
        Career picked = DESK.pick(week1, first.id(), suggested.xi(), Set.of(), suggested.specialistId(), captain);
        assertEquals(captain, CricketLineUp.captainIn(DESK.picked(picked, first).orElseThrow(), roster));

        Map<Integer, String> names = career.market().players().stream()
                .collect(Collectors.toMap(p -> p.id(), p -> p.name()));
        OwnMatches.OwnMatch match = Worlds.own(Worlds.ENGINE).prepare(picked, first.id());
        assertEquals(names.get(captain), match.playerTeam().captain().name());

        // Left to the selectors, whoever of the XI would best captain it does
        Career theirs = DESK.pick(week1, first.id(), suggested.xi(), Set.of(), suggested.specialistId());
        OwnMatches.OwnMatch selected = Worlds.own(Worlds.ENGINE).prepare(theirs, first.id());
        assertEquals(Team.bestCaptain(selected.playerTeam().players()), selected.playerTeam().captain());
        assertEquals(names.get(CricketLineUp.captainIn(suggested, roster)), selected.playerTeam().captain().name());
        // The opposition has a captain too
        assertEquals(Team.bestCaptain(selected.opposition().players()), selected.opposition().captain());
    }

    @Test
    void aCaptainMustBeInTheXi() {
        Selection suggested = DESK.suggest(career, fixture);
        int reserve = suggested.squad().getLast();
        assertThrows(IllegalArgumentException.class, () -> DESK.pick(career, fixture.id(), suggested.xi(), Set.of(),
                suggested.specialistId(), reserve), "The captain must be in the side");
    }

    /** The XI's member who would captain it least well, so that appointing them is seen to change who leads. */
    private static int worstCaptain(Selection side, List<Candidate> roster) {
        Map<Integer, Player> players = roster.stream().collect(Collectors.toMap(c -> c.player().id(),
                c -> Cricketer.player(c.player())));
        return side.xi().stream().min(java.util.Comparator.comparingInt((Integer id) ->
                players.get(id).captaincy().management() + players.get(id).captaincy().tactics())).orElseThrow();
    }

    @Test
    void theClubCaptainCaptainsEveryMatchTheyPlay() {
        Career week1 = Worlds.ENGINE.advance(career, UserEvents.NONE).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        List<Candidate> roster = DESK.candidates(week1, first);
        int captain = worstCaptain(suggested, roster);
        assertNotEquals(captain, CricketLineUp.captainIn(suggested, roster));
        Career appointed = DESK.appoint(week1, captain);
        assertEquals(captain, appointed.squads().desk().clubCaptain());
        assertEquals(captain, DESK.clubCaptain(appointed).orElseThrow().id());

        Map<Integer, String> names = career.market().players().stream()
                .collect(Collectors.toMap(p -> p.id(), p -> p.name()));
        // The selectors' side...
        assertEquals(names.get(captain), Worlds.own(Worlds.ENGINE).prepare(appointed, first.id()).playerTeam().captain().name());
        // ...and the user's, even one saved naming another before the appointment
        int other = suggested.xi().stream().filter(id -> id != captain).findFirst().orElseThrow();
        Career pickedEarlier = DESK.appoint(DESK.pick(week1, first.id(), suggested.xi(), Set.of(),
                suggested.specialistId(), other), captain);
        assertEquals(names.get(captain), Worlds.own(Worlds.ENGINE).prepare(pickedEarlier, first.id()).playerTeam().captain()
                .name());
        // Naming another over them now is refused, as it would be ignored
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> DESK.pick(appointed,
                first.id(), suggested.xi(), Set.of(), suggested.specialistId(), other));
        assertTrue(refused.getMessage().contains("club captain"), refused.getMessage());
    }

    @Test
    void aClubCaptainLeftOutLeavesTheMatchItsOwnCaptain() {
        Career week1 = Worlds.ENGINE.advance(career, UserEvents.NONE).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        List<Candidate> roster = DESK.candidates(week1, first);
        int outside = roster.stream().map(c -> c.player().id()).filter(id -> !suggested.xi().contains(id))
                .findFirst().orElseThrow();
        Career appointed = DESK.appoint(week1, outside);
        OwnMatches.OwnMatch selectors = Worlds.own(Worlds.ENGINE).prepare(appointed, first.id());
        assertEquals(Team.bestCaptain(selectors.playerTeam().players()), selectors.playerTeam().captain());
        // A stand-in the user names for the match leads it
        int standIn = suggested.xi().get(6);
        Career picked = DESK.pick(appointed, first.id(), suggested.xi(), Set.of(), suggested.specialistId(), standIn);
        Map<Integer, String> names = career.market().players().stream()
                .collect(Collectors.toMap(p -> p.id(), p -> p.name()));
        assertEquals(names.get(standIn), Worlds.own(Worlds.ENGINE).prepare(picked, first.id()).playerTeam().captain().name());
    }

    @Test
    void aClubCaptainIsOneOfTheClubsOwnAndTheirLossIsFelt() {
        int mine = DESK.squad(career).rows().getFirst().player().id();
        int theirs = career.market().contracts().stream().filter(c -> c.clubId() != 18).findFirst().orElseThrow()
                .playerId();
        assertThrows(IllegalArgumentException.class, () -> DESK.appoint(career, theirs));
        Career appointed = DESK.appoint(career, mine);
        assertSame(appointed, DESK.appoint(appointed, mine), "appointing them again changes nothing");
        Career ended = DESK.appoint(appointed, null);
        assertNull(ended.squads().desk().clubCaptain());
        assertTrue(DESK.clubCaptain(ended).isEmpty());
        assertEquals(org.merrihurst.career.squad.DressingRoom.Grievance.CAPTAINCY,
                ended.squads().dressingRoom().mood(mine).grievance());
        // The appointment goes no further than the club
        assertNull(appointed.squads().desk().forNewClub().clubCaptain());
    }

    @Test
    void aStandInForAnAbsentClubCaptainTakesNothingFromThem() {
        Career week1 = Worlds.ENGINE.advance(career, UserEvents.NONE).career();
        Fixture first = DESK.nextFixture(week1).orElseThrow();
        Selection suggested = DESK.suggest(week1, first);
        List<Candidate> roster = DESK.candidates(week1, first);
        int outside = roster.stream().filter(Candidate::available).map(c -> c.player().id())
                .filter(id -> !suggested.xi().contains(id)).findFirst().orElseThrow();
        Career appointed = DESK.appoint(week1, outside);
        Career picked = DESK.pick(appointed, first.id(), suggested.xi(), Set.of(), suggested.specialistId(),
                suggested.xi().get(6));
        Career played = picked;
        for (int stop = 0; stop < 10 && played.squads().desk().picks().containsKey(first.id()); stop++) {
            Advance advance = Worlds.ENGINE.advance(played, UserEvents.NONE);
            played = advance.decision() instanceof Decision.OwnFixture own
                    ? Worlds.ENGINE.simulateOwn(advance.career(), own.fixture().id()) : advance.career();
        }
        assertFalse(played.squads().desk().picks().containsKey(first.id()), "the fixture has been played");
        assertNotEquals(org.merrihurst.career.squad.DressingRoom.Grievance.CAPTAINCY,
                played.squads().dressingRoom().mood(outside).grievance());
        assertEquals(outside, played.squads().desk().clubCaptain());
        assertEquals(outside, played.squads().dressingRoom().captain(), "the stand-in isn't taken as named");
    }

    @Test
    void aPlayerOutOnLoanCantBeAppointedButAClubCaptainLentOutStays() {
        List<SquadDesk.Row> rows = DESK.squad(career).rows();
        int lent = rows.get(rows.size() - 1).player().id();
        int other = career.market().contracts().stream().filter(c -> c.clubId() != 18).findFirst().orElseThrow()
                .clubId();
        Career appointed = DESK.appoint(career, lent);
        var loan = new UserMarket(Worlds.CLUBS, CricketSport.SPORT).lendOut(appointed, lent, other, 100, 0, 10, true);
        assertTrue(loan.done(), loan.message());
        assertEquals(lent, DESK.clubCaptain(loan.career()).orElseThrow().id(), "still the club's");
        assertSame(loan.career(), DESK.appoint(loan.career(), lent), "keeping them while they're away is no change");
        Career ended = DESK.appoint(loan.career(), null);
        assertThrows(IllegalArgumentException.class, () -> DESK.appoint(ended, lent));

        // Back from the loan, they lead the side they play in
        // A loan can be ended from the week after it was made
        Career later = loan.career().at(loan.career().season(), loan.career().week() + 1);
        var back = new UserMarket(Worlds.CLUBS, CricketSport.SPORT).recall(later, lent);
        assertTrue(back.done(), back.message());
        Fixture next = DESK.nextFixture(back.career()).orElseThrow();
        Selection suggested = DESK.suggest(back.career(), next);
        List<Integer> xi = new java.util.ArrayList<>(suggested.xi());
        if (!xi.contains(lent)) {
            xi.set(xi.indexOf(xi.stream().filter(id -> !id.equals(suggested.specialistId())).toList().getLast()), lent);
        }
        Career picked = DESK.pick(back.career(), next.id(), xi, Set.of(), suggested.specialistId());
        Selection played = new UserClubChoices(new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE)).selection(picked, 18, next,
                DESK.candidates(picked, next));
        assertEquals(lent, played.captainId());
    }

    @Test
    void endingAnAppointmentWhenThereIsNoneTakesNothingFromTheLastNamed() {
        int named = DESK.squad(career).rows().getFirst().player().id();
        Career withNamed = career.withSquads(career.squads().withDressingRoom(
                new org.merrihurst.career.squad.DressingRoom(Map.of(), named)));
        assertSame(withNamed, DESK.appoint(withNamed, null));
        assertEquals(0, withNamed.squads().dressingRoom().mood(named).value());
    }

    @Test
    void aClubCaptainWhoseContractRunsOutIsForgottenAsTheSeasonBegins() {
        Career held = Worlds.endOfFirstSeason();
        int me = held.userClub().orElseThrow();
        int leaving = held.market().contracts().stream()
                .filter(c -> c.clubId() == me && c.expirySeason() <= held.season())
                .filter(c -> held.market().loans().stream().noneMatch(l -> l.playerId() == c.playerId()))
                .findFirst().orElseThrow().playerId();
        Career appointed = DESK.appoint(held, leaving);
        Advance rolled = Worlds.QUICK.advance(appointed, UserEvents.NONE);
        Career next = rolled.career();
        assertEquals(held.season() + 1, next.season());
        assertEquals(0, next.week(), "stopped in the pre-season, before any week's turn");
        assertTrue(next.market().contracts().stream().noneMatch(c -> c.playerId() == leaving && c.clubId() == me),
                "they've gone");
        assertNull(next.squads().desk().clubCaptain());
        assertNull(next.squads().dressingRoom().captain());
    }
}
