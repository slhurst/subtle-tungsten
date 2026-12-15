package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.coaches.CoachMarket;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.finance.Administration;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachContract;
import org.merrihurst.subtletungsten.model.league.CoachRole;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoachingStaffTest {

    @Test
    void everyClubInTheLeagueStartsWithACoachInEachRoleAndPaysThem() {
        Career career = Worlds.founded();
        career.competition().divisions().forEach((club, division) -> {
            for (CoachRole role : CoachRole.values()) {
                assertTrue(career.coaches().employedBy(club, role).isPresent(), "club " + club + " " + role);
            }
            assertEquals(career.coaches().annualWages(club), career.money().staff().get(club).coaching());
        });
        assertSame(career, CoachingStaff.found(career));
    }

    @Test
    void theLeagueSpendsAboutWhatItDidOnCoaching() {
        Career career = Worlds.founded();
        long standard = 0;
        long spent = 0;
        for (Map.Entry<Integer, Division> entry : career.competition().divisions().entrySet()) {
            standard += StaffBudget.standard(entry.getValue()).coaching();
            spent += career.money().staff().get(entry.getKey()).coaching();
        }
        assertEquals(1, (double) spent / standard, 0.05);
    }

    @Test
    void hiringPaysTheOldCoachsSeveranceAndTheNewOnesWages() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        Coach free = career.coaches().pool(CoachRole.BATTING).getFirst();
        Coach old = career.coaches().employedBy(club, CoachRole.BATTING).orElseThrow();
        long severance = CoachingStaff.severance(career, club, free);
        long balance = career.money().finances().get(club).balance();
        long wage = CoachMarket.demand(free, division);

        Career hired = CoachingStaff.hire(career, club, free.id(), wage, 2);

        assertEquals(new CoachContract(free.id(), club, wage, career.season() + 1),
                hired.coaches().contract(club, CoachRole.BATTING).orElseThrow());
        assertTrue(severance > 0);
        assertEquals(balance - severance, hired.money().finances().get(club).balance());
        assertEquals(hired.coaches().annualWages(club), hired.money().staff().get(club).coaching());
        String news = hired.news().getFirst().text();
        assertTrue(news.contains(free.name() + " is your new batting coach") && news.contains(old.name() + " has left"),
                news);
        assertEquals(0, CoachingStaff.severance(hired.withCoaches(Coaches.NONE), club, free));
    }

    @Test
    void aClubThatCantPayTheSeveranceOrIsInAdministrationCantHire() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Coach free = career.coaches().pool(CoachRole.HEAD).getFirst();
        long balance = career.money().finances().get(club).balance();
        Career broke = career.withMoney(Treasury.post(career.money(), club, career.season(), 0,
                List.of(new Cash(LedgerCategory.BUILDING, balance + 1, "More than everything"))));
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> CoachingStaff.hire(broke, club, free.id(), 1_000_000, 1));
        assertTrue(refusal.getMessage().contains("severance"), refusal.getMessage());

        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        finances.put(club, finances.get(club).withAdministration(new Administration(career.season(), 0)));
        Career administered = career.withMoney(career.money().withFinances(finances));
        assertThrows(IllegalArgumentException.class,
                () -> CoachingStaff.hire(administered, club, free.id(), 1_000_000, 1));
        assertThrows(IllegalArgumentException.class, () -> CoachingStaff.hire(career, club, -1, 1_000_000, 1));
    }

    @Test
    void coachesArePaidOnTheCoachingLineAndEveryClubStillHasThemAfterTheWinter() {
        Career founded = Worlds.founded();
        Career career = Worlds.afterFirstSeason();
        int club = career.userClub().orElseThrow();
        long paid = -career.money().finances().get(club).ledger().total(founded.season(), LedgerCategory.COACHING);
        assertEquals(founded.coaches().annualWages(club), paid);
        career.competition().divisions().forEach((c, division) -> {
            for (CoachRole role : CoachRole.values()) {
                assertTrue(career.coaches().employedBy(c, role).isPresent(), "club " + c + " " + role);
            }
            assertEquals(career.coaches().annualWages(c), career.money().staff().get(c).coaching());
        });
        Coach before = founded.coaches().people().getFirst();
        career.coaches().person(before.id()).ifPresent(p -> assertEquals(before.age() + 1, p.age()));
        assertNotEquals(founded.coaches().people().size(), career.coaches().people().size());
    }

    @Test
    void theWinterTellsTheUserOfTheirCoaches() {
        Career founded = Worlds.founded();
        int club = founded.userClub().orElseThrow();
        // Every contract of the user's ends this season, and their head coach retires
        List<CoachContract> contracts = founded.coaches().contracts().stream()
                .map(c -> c.clubId() == club ? new CoachContract(c.coachId(), club, c.annualWage(), founded.season())
                        : c).toList();
        Coach head = founded.coaches().employedBy(club, CoachRole.HEAD).orElseThrow();
        List<Coach> people = founded.coaches().people().stream()
                .map(p -> p.id() == head.id() ? new Coach(p.id(), p.name(), 80, p.role(), p.skill()) : p).toList();
        Career career = founded.withCoaches(new Coaches(people, contracts));
        List<NewsItem> news = new ArrayList<>();
        Career after = CoachingStaff.winter(career, news);
        assertTrue(news.stream().anyMatch(n -> n.text().equals(head.name() + " has retired as your head coach")),
                news.toString());
        assertTrue(news.stream().anyMatch(n -> n.text().contains("has signed a new contract")), news.toString());
        assertTrue(news.stream().anyMatch(n -> n.text().contains("head coach, has been taken on")), news.toString());
        assertTrue(after.coaches().employedBy(club, CoachRole.HEAD).isPresent());
    }

    @Test
    void eachClubsCoachingIsJudgedAgainstItsDivision() {
        Career career = Worlds.founded();
        Map<Integer, Coaching> coaching = CoachingStaff.coaching(career);
        career.competition().divisions().forEach((club, division) ->
                assertEquals(Coaching.of(career.coaches(), club, division), coaching.get(club)));
        assertEquals(Map.of(), CoachingStaff.coaching(career.withCoaches(Coaches.NONE)));
    }
}
