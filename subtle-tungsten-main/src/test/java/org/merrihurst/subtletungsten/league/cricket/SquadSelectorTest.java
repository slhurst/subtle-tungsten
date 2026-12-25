package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SquadSelectorTest {
    private static List<Candidate> change(Predicate<LeaguePlayer> who, UnaryOperator<Candidate> how) {
        return SquadFixtures.roster().stream().map(c -> who.test(c.player()) ? how.apply(c) : c).toList();
    }

    private static Selection select(List<Candidate> roster) {
        return SquadSelector.select(roster, SquadFixtures.fixture(CricketFormats.FOUR_DAY));
    }

    @Test
    void picksAKeeperFiveBowlersAndTheBestBatters() {
        Selection selection = select(SquadFixtures.roster());
        assertEquals(11, selection.xi().size());
        assertEquals(Squad.MAX_PLAYERS, selection.squad().size());
        assertEquals(1, selection.specialistId());
        assertTrue(selection.xi().containsAll(List.of(11, 12, 13, 14, 18, 3, 4, 5, 6, 7)), selection.toString());
        assertEquals(3, selection.xi().getFirst());
    }

    @Test
    void buildsTheSquadAndTeamTheEnginePlays() {
        List<Candidate> roster = SquadFixtures.roster();
        Selection selection = select(roster);
        Squad squad = CricketLineUp.matchSquad(selection, roster, "Kent", 7);
        assertEquals(selection.squad().size(), squad.players().size());
        assertEquals(11, squad.defaultXi().size());
        Team team = CricketLineUp.team(selection, roster, "Kent", 7, new Random(1));
        assertEquals("Player 1", team.wicketkeeper().name());
        assertEquals("Player 3", team.players().getFirst().name());
        assertTrue(team.players().stream().anyMatch(p -> p.form() != 0));
    }

    @Test
    void picksForStaminaInFourDayCricketAndTheDeathInTheShorterFormats() {
        BowlingAttributes stayer = new BowlingAttributes(60).withStaminaAndDeath(80, 50);
        assertEquals(20 * SquadSelector.STAMINA_SHARE, SquadSelector.style(stayer, CricketFormats.FOUR_DAY), 1e-9);
        assertEquals(-10 * SquadSelector.DEATH_SHARE, SquadSelector.style(stayer, CricketFormats.ONE_DAY), 1e-9);
        assertEquals(-10 * SquadSelector.DEATH_SHARE, SquadSelector.style(stayer, CricketFormats.T20), 1e-9);
        for (CompetitionFormat format : CricketFormats.ALL) {
            assertEquals(0, SquadSelector.style(new BowlingAttributes(60), format), format.toString());
        }
    }

    @Test
    void leansToSeamersInAprilAndSpinnersLateInTheSeason() {
        // A second spinner about as good as the last seamer picked
        List<Candidate> roster = change(p -> p.id() == 18 || p.id() == 19, c -> SquadFixtures.candidate(
                SquadFixtures.spinner(c.player().id(), c.player().id() == 18 ? 80 : 76), 0, true));
        Selection april = SquadSelector.select(roster, inWeek(1));
        Selection september = SquadSelector.select(roster, inWeek(22));
        assertFalse(april.xi().contains(19), april.toString());
        assertTrue(april.xi().contains(18), april.toString());
        assertTrue(september.xi().contains(19), september.toString());
    }

    @Test
    void everyWeekTheCalendarHasIsInAMonth() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            CricketCalendar.leagueWeeks(format, true).forEach(TimeOfYear::ofWeek);
            CricketCalendar.leagueWeeks(format, false).forEach(TimeOfYear::ofWeek);
        }
        for (CupRound round : CupRound.values()) {
            TimeOfYear.ofWeek(CricketCalendar.cupWeek(round.number()));
        }
        CricketCalendar.reserveWeeks().forEach(TimeOfYear::ofWeek);
    }

    private static Fixture inWeek(int week) {
        Fixture f = SquadFixtures.fixture(CricketFormats.FOUR_DAY);
        return new Fixture(f.id(), f.season(), week, f.format(), f.division(), f.cupRound(),
                Sides.home(f), Sides.away(f), f.neutralVenue());
    }

    @Test
    void restsATiredBowler() {
        Selection selection = select(change(p -> p.id() == 11, c -> SquadFixtures.candidate(c.player(), 80, true)));
        assertFalse(selection.xi().contains(11));
        assertTrue(selection.xi().contains(15));
    }

    @Test
    void playsNoMoreThanTwoOverseas() {
        Selection selection = select(change(p -> p.id() >= 11 && p.id() <= 15, c -> {
            LeaguePlayer p = c.player();
            return SquadFixtures.candidate(new LeaguePlayer(p.id(), p.athlete(), p.age(), "Australian", true, 80), 0,
                    true);
        }));
        assertEquals(2, selection.xi().stream().filter(id -> id >= 11 && id <= 15).count());
        assertEquals(11, selection.xi().size());
    }

    @Test
    void playsAThirdOverseasPlayerWhenTheLeagueAllowsIt() {
        List<Candidate> roster = change(p -> p.id() >= 11 && p.id() <= 15, c -> {
            LeaguePlayer p = c.player();
            return SquadFixtures.candidate(new LeaguePlayer(p.id(), p.athlete(), p.age(), "Australian", true, 80), 0,
                    true);
        });
        Selection selection = SquadSelector.select(roster, SquadFixtures.fixture(CricketFormats.FOUR_DAY), 3);
        assertEquals(3, selection.xi().stream().filter(id -> id >= 11 && id <= 15).count());
    }

    @Test
    void leavesOutTheInjuredAndUnavailable() {
        List<Candidate> roster = change(p -> p.id() == 3 || p.id() == 1, c -> c.player().id() == 3
                ? new Candidate(c.player(), c.condition().injuredFor(3), true)
                : new Candidate(c.player(), c.condition(), false));
        Selection selection = select(roster);
        assertFalse(selection.xi().contains(3));
        assertFalse(selection.xi().contains(1));
        assertEquals(2, selection.specialistId());
        assertEquals(Squad.MAX_PLAYERS, selection.squad().size());
        assertFalse(selection.squad().contains(3));
    }

    @Test
    void playsShortRatherThanCallOnTheInjuredOrThoseAtWork() {
        // Only players 1 to 8 are ready; 9 to 13 can't make it and the rest are hurt
        List<Candidate> roster = change(p -> p.id() > 8, c -> c.player().id() <= 13
                ? new Candidate(c.player(), c.condition(), false)
                : new Candidate(c.player(), c.condition().injuredFor(c.player().id()), true));
        Selection selection = select(roster);
        assertEquals(Set.of(1, 2, 3, 4, 5, 6, 7, 8), Set.copyOf(selection.xi()));
        assertEquals(selection.xi(), selection.squad(), "nobody else can travel either");
    }

    @Test
    void somebodyWhoCanBatStandsInWhenNoKeeperCanPlay() {
        List<Candidate> noKeeper = SquadFixtures.roster().stream().skip(2).toList();
        Selection selection = select(noKeeper);
        assertEquals(11, selection.xi().size());
        Candidate standIn = noKeeper.stream().filter(c -> c.player().id() == selection.specialistId()).findFirst()
                .orElseThrow();
        assertTrue(CricketLineUp.INSTANCE.standsIn(standIn));
        assertFalse(PlayerType.of(Cricketer.player(standIn.player())).bowls(), "whoever keeps can't bowl");
    }

    @Test
    void aClubWithNobodyWhoCanPlayPicksNobody() {
        assertEquals(List.of(), select(List.of()).xi());
        assertEquals(7, select(SquadFixtures.roster().subList(0, 7)).xi().size());
    }

    @Test
    void picksWithoutASpinnerIfThereIsNone() {
        List<Candidate> roster = new ArrayList<>(SquadFixtures.roster());
        roster.removeIf(c -> Cricketer.player(c.player()).bowlingAttributes().style() == BowlingStyle.FINGER_SPIN);
        for (CompetitionFormat format : CricketFormats.ALL) {
            Selection selection = SquadSelector.select(roster, SquadFixtures.fixture(format));
            assertTrue(selection.xi().containsAll(List.of(11, 12, 13, 14, 15)));
        }
    }

    private static Candidate batter(int id, int rating, BattingPreference preference) {
        LeaguePlayer player = SquadFixtures.batter(id, rating);
        return SquadFixtures.candidate(new LeaguePlayer(id,
                new Cricketer(Cricketer.player(player).withPreference(preference)), player.age(),
                player.nationality(), player.overseas(), player.potential()), 0, true);
    }

    private static List<Integer> ids(List<Candidate> order) {
        return order.stream().map(c -> c.player().id()).toList();
    }

    @Test
    void battersOfMuchTheSameStandardSwapPlacesToBatWhereTheyPrefer() {
        Candidate finisher = batter(1, 70, new BattingPreference(BattingRole.LOWER_ORDER, BattingPreference.MOST));
        Candidate anywhere = batter(2, 68, BattingPreference.NONE);
        Candidate opener = batter(3, 66, new BattingPreference(BattingRole.OPENER, BattingPreference.MOST));
        // Far too weak to open, however much they'd like to
        Candidate hopeful = batter(4, 50, new BattingPreference(BattingRole.OPENER, BattingPreference.MOST));
        List<Candidate> best = List.of(finisher, anywhere, opener, hopeful);
        List<Candidate> placed = SquadSelector.inTheirPlaces(best,
                c -> Cricketer.player(c.player()).battingAttributes().overallRating());
        assertEquals(List.of(3, 2, 1, 4), ids(placed));
    }

    @Test
    void aSideThatDoesNotMindWhereItBatsKeepsItsOrder() {
        List<Candidate> best = List.of(batter(1, 70, BattingPreference.NONE), batter(2, 69, BattingPreference.NONE),
                batter(3, 68, BattingPreference.NONE));
        assertEquals(List.of(1, 2, 3), ids(SquadSelector.inTheirPlaces(best, _ -> 60)));
    }
}
