package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.Board;
import org.merrihurst.subtletungsten.league.board.Reputation;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.league.market.Bid;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeskAndTitlesTest {

    private static final Career CAREER = Worlds.founded();

    private static Career withApproach() {
        Bid bid = new Bid(1, CAREER.market().players().getFirst().id(), 5_000);
        return CAREER.withSquads(CAREER.squads().withDesk(Desk.EMPTY.withApproaches(List.of(bid))));
    }

    @Test
    void theDeskGoesWhenTheUserLeavesTheirClub() {
        Career busy = withApproach();
        assertFalse(busy.squads().desk().approaches().isEmpty());
        Career resigned = Worlds.ENGINE.resign(busy);
        assertTrue(resigned.userClub().isEmpty());
        assertEquals(Desk.EMPTY, resigned.squads().desk(), "bids for a club's players aren't the next club's");
    }

    @Test
    void savedFiltersGoWithTheUserToAnotherClub() {
        SavedFilter filter = new SavedFilter("Quicks", new UserMarket.Search("", "PACE", 0, false));
        Career saved = CAREER.withSquads(CAREER.squads().withDesk(CAREER.squads().desk().withFilter(filter)));

        Career resigned = Worlds.ENGINE.resign(saved);

        assertEquals(List.of(filter), resigned.squads().desk().filters());
    }

    @Test
    void theDeskStaysWhileTheUserKeepsTheirClub() {
        Career busy = withApproach();
        assertEquals(busy.squads().desk(), busy.withManagement(busy.management()).squads().desk());
    }

    @Test
    void honoursAndClubPagesCountTheSameTitles() {
        Career career = Worlds.afterFirstSeason();
        int fromHistory = career.world().history().orElseThrow().clubs().values().stream()
                .mapToInt(History.Legacy::leagueTitles).sum();
        int fromCareer = career.competition().honours().stream().filter(h -> h.season() > career.world().history()
                .orElseThrow().lastSeason()).mapToInt(h -> h.champions().size()).sum();
        assertTrue(fromCareer > 0);
        assertEquals(fromHistory + fromCareer, Titles.leagueTitles(career).values().stream().mapToInt(i -> i).sum());
        int cupsBefore = career.world().history().orElseThrow().clubs().values().stream()
                .mapToInt(History.Legacy::cups).sum();
        assertTrue(Titles.cups(career).values().stream().mapToInt(i -> i).sum() > cupsBefore - 1);
    }

    @Test
    void bandsAreNamedByTheDomain() {
        assertEquals("Famous", History.Legacy.standing(80));
        assertEquals("Obscure", History.Legacy.standing(0));
        assertEquals("Established", History.Legacy.standing(40));
        assertEquals("Unknown", Reputation.label(0));
        assertEquals("Legend", Reputation.label(90));
        assertEquals("Respected", Reputation.label(30));
        assertEquals("Certain", Reputation.chance(100, CountyPyramid.ONE));
        assertEquals("Hopeless", Reputation.chance(0, CountyPyramid.ONE));
        assertEquals("Certain", Reputation.chance(10, CountyPyramid.NATIONAL_NORTH));
        assertEquals("The board is happy with you.", Board.mood(60));
        assertEquals("The board is watching.", Board.mood(40));
        assertEquals("The board is losing patience.", Board.mood(20));
        assertEquals("Your job is on the line.", Board.mood(19));
    }

    @Test
    void aSearchShowsTheBestFirstAndOnlyAsManyAsAsked() {
        UserMarket market = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
        List<UserMarket.Listing> found = market.search(CAREER, new UserMarket.Search("", null, 0, false), 5);
        assertEquals(5, found.size());
        for (int i = 1; i < found.size(); i++) {
            assertTrue(found.get(i - 1).ability() >= found.get(i).ability());
        }
        String name = found.getFirst().player().name().toLowerCase();
        assertTrue(market.search(CAREER, new UserMarket.Search(name, null, 0, false)).stream()
                .anyMatch(l -> l.player().id() == found.getFirst().player().id()));
        assertTrue(market.search(CAREER, new UserMarket.Search("", "KEEPER", 0, false)).stream()
                .allMatch(l -> l.role().equals(Role.KEEPER.part())));
    }

    @Test
    void namesAreLookedUpOnce() {
        var names = CAREER.market().names();
        assertEquals(CAREER.market().players().size(), names.size());
        var first = CAREER.market().players().getFirst();
        assertEquals(first.name(), names.get(first.id()));
    }
}
