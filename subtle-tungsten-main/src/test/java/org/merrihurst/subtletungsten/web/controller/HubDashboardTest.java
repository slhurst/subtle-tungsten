package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.NewsItem;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.versus.Sides;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The hub's side column, its next fixture's detail, how far Continue went and the news by week.
 */
class HubDashboardTest {

    private final Career founded = Worlds.founded();
    private final int club = founded.userClub().orElseThrow();
    private final Clubs names = new Clubs(Worlds.CLUBS, founded);

    @Test
    void theGlanceShowsTheTableAroundTheClubAndNoFormBeforeAMatch() {
        HubDashboard.Glance glance = HubDashboard.glance(founded, names, club,
                new SquadDesk(Worlds.CLUBS).squad(founded));
        assertEquals(2 * HubDashboard.TABLE_REACH + 1, glance.tableRows().size());
        assertEquals(1, glance.tableRows().stream().filter(HubDashboard.TableRow::mine).count());
        assertFalse(glance.anyForm());
        assertTrue(glance.wageBill().startsWith("£"), glance.wageBill());
    }

    @Test
    void theNextFixtureSaysWhereAndAgainstWhom() {
        var fixture = founded.competition().fixtures().stream().filter(f -> f.involves(club) && !f.isCup())
                .findFirst().orElseThrow();
        HubDashboard.FixtureDetail detail = HubDashboard.detail(founded, names, fixture, club);
        assertTrue(detail.venue().startsWith(Sides.home(fixture) == club ? "At home" : "Away"), detail.venue());
        int opponent = Sides.opponent(fixture, club);
        assertEquals(names.club(opponent).name(), detail.opponent());
        assertNull(detail.opponentStanding(), "nobody stands anywhere before a match");
    }

    @Test
    void newsIsGroupedByWeekWithTheClubsOwnMarked() {
        String name = names.club(club).name();
        List<HubDashboard.NewsWeek> weeks = HubDashboard.news(List.of(new NewsItem(2027, 2, name + " sign a bowler"),
                new NewsItem(2027, 2, "Essex sack their manager"), new NewsItem(2027, 1, "The season begins")), name, new NameLinks(Map.of()));
        assertEquals(List.of("Week 2, 2027", "Week 1, 2027"), weeks.stream().map(HubDashboard.NewsWeek::heading).toList());
        assertEquals(List.of(true, false), weeks.getFirst().items().stream().map(HubDashboard.NewsLine::mine).toList());
        assertEquals("Pre-season 2027", HubDashboard.news(List.of(new NewsItem(2027, 0, "x")), null, new NameLinks(Map.of())).getFirst().heading());
    }

    @Test
    void aWeekOfManySponsorsDealsIsOneLineOfNews() {
        String deal = org.merrihurst.career.commerce.UserFinance.STAFF_AGREED + " a 1-season deal with ";
        List<NewsItem> three = List.of(new NewsItem(2027, 0, deal + "A"), new NewsItem(2027, 0, "The season is about to start"),
                new NewsItem(2027, 0, deal + "B"), new NewsItem(2027, 0, deal + "C"));
        List<HubDashboard.NewsLine> lines = HubDashboard.news(three, null, new NameLinks(Map.of())).getFirst().items();
        assertEquals(2, lines.size(), "the deals are one line, where the first of them was");
        assertEquals("/career/sponsors", lines.getFirst().segments().getLast().href());
        assertTrue(lines.getFirst().segments().getFirst().text().contains(" 3 deals"));
        assertEquals(3, HubDashboard.news(three.subList(0, 3), null, new NameLinks(Map.of())).getFirst().items().size(),
                "a couple of deals are each still told");
        List<NewsItem> later = List.of(new NewsItem(2027, 0, "The season is about to start"), new NewsItem(2027, 0, deal + "A"),
                new NewsItem(2027, 0, "A club has bid"), new NewsItem(2027, 0, deal + "B"), new NewsItem(2027, 0, deal + "C"));
        List<HubDashboard.NewsLine> mixed = HubDashboard.news(later, null, new NameLinks(Map.of())).getFirst().items();
        assertEquals(3, mixed.size());
        assertEquals("/career/sponsors", mixed.get(1).segments().getLast().href(), "the line stands where the first deal did");
    }

    @Test
    void continueSaysNothingWhenNoWeekWasFinished() {
        assertNull(HubDashboard.playedOn(founded, club, founded.season(), 0));
        assertNull(HubDashboard.playedOn(founded, club, founded.season() - 1, 30), "a season ago is another season");
    }

    @Test
    void whoCantPlayIsSaidInALine() {
        assertNull(HubDashboard.squadNote(List.of()));
    }
}
