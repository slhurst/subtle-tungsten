package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.JobEvent;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeadhuntingTest {

    @Test
    void theClubLosingItsManagerIsPaidAndItIsNews() {
        Career career = Worlds.founded();
        int user = career.userClub().orElseThrow();
        int from = career.competition().divisions().entrySet().stream()
                .filter(e -> e.getValue() == CountyPyramid.TWO && e.getKey() != user).findFirst().orElseThrow().getKey();
        int to = career.competition().divisions().entrySet().stream()
                .filter(e -> e.getValue() == CountyPyramid.ONE && e.getKey() != user).findFirst().orElseThrow().getKey();
        int manager = career.management().appointment(from).orElseThrow().managerId();
        long fee = JobMarket.compensation(CountyPyramid.TWO);
        JobEvent event = new JobEvent(JobEvent.Type.HEADHUNTED, to, manager, from, fee);

        Money paid = WeeklyBoards.compensate(career.money(), event, career.season(), 3);
        assertEquals(career.money().finances().get(from).balance() + fee, paid.finances().get(from).balance());
        assertEquals(career.money().finances().get(to).balance() - fee, paid.finances().get(to).balance());
        assertEquals(fee, paid.finances().get(from).ledger().total(career.season(),
                LedgerCategory.MANAGER_COMPENSATION_IN));

        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        List<NewsItem> news = new ArrayList<>();
        List<Decision> arrivals = new ArrayList<>();
        WeeklyBoards.jobNews(career, clubs, List.of(event), 3, news, arrivals);
        String text = news.getFirst().text();
        assertTrue(text.startsWith(clubs.club(to).name() + " have appointed " + clubs.club(from).name()), text);
        assertTrue(text.contains(career.management().manager(manager).name()), text);
        assertTrue(text.endsWith(String.format(java.util.Locale.UK, "£%,d in compensation", fee)), text);
        assertTrue(arrivals.isEmpty());
    }
}
