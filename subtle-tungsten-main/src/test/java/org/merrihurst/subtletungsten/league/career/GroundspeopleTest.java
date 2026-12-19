package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Treasury;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.finance.Administration;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.groundspeople.GroundspersonMarket;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.groundspeople.PitchRequests;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundspeopleTest {

    @Test
    void everyClubInTheLeagueStartsWithAHeadGroundsperson() {
        Career career = Worlds.founded();
        career.competition().divisions().keySet().forEach(club ->
                assertTrue(career.extension(Groundstaff.EXTENSION).employedBy(club).isPresent(), "club " + club));
        assertSame(career, Groundspeople.found(career));
    }

    @Test
    void hiringPaysTheOldGroundspersonsSeveranceAndTellsTheUser() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        Groundsperson free = career.extension(Groundstaff.EXTENSION).pool().getFirst();
        Groundsperson old = career.extension(Groundstaff.EXTENSION).employedBy(club).orElseThrow();
        long severance = Groundspeople.severance(career, club);
        long balance = career.money().finances().get(club).balance();
        long wage = GroundspersonMarket.demand(free, division);

        Career hired = Groundspeople.hire(career, club, free.id(), wage, 2);

        assertEquals(new GroundspersonContract(free.id(), club, wage, career.season() + 1),
                hired.extension(Groundstaff.EXTENSION).contract(club).orElseThrow());
        assertTrue(severance > 0);
        assertEquals(balance - severance, hired.money().finances().get(club).balance());
        assertTrue(hired.news().getFirst().text().contains(free.name() + " is your new head groundsperson")
                && hired.news().getFirst().text().contains(old.name() + " has left"), hired.news().getFirst().text());
        assertEquals(0, Groundspeople.severance(hired.withExtension(Groundstaff.EXTENSION, Groundstaff.NONE), club));
    }

    @Test
    void aClubThatCantPayTheSeveranceOrIsInAdministrationCantHire() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Groundsperson free = career.extension(Groundstaff.EXTENSION).pool().getFirst();
        long balance = career.money().finances().get(club).balance();
        Career broke = career.withMoney(Treasury.post(career.money(), club, career.season(), 0,
                List.of(new Cash(LedgerCategory.BUILDING, balance + 1, "More than everything"))));
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> Groundspeople.hire(broke, club, free.id(), 1_000_000, 1));
        assertTrue(refusal.getMessage().contains("severance"), refusal.getMessage());

        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        finances.put(club, finances.get(club).withAdministration(new Administration(career.season(), 0)));
        Career administered = career.withMoney(career.money().withFinances(finances));
        assertThrows(IllegalArgumentException.class,
                () -> Groundspeople.hire(administered, club, free.id(), 1_000_000, 1));
    }

    @Test
    void groundspeopleArePaidAndEveryClubStillHasOneAfterTheWinter() {
        Career founded = Worlds.founded();
        Career career = Worlds.afterFirstSeason();
        int club = career.userClub().orElseThrow();
        long paid = -career.money().finances().get(club).ledger().total(founded.season(),
                LedgerCategory.GROUNDSPERSON);
        assertEquals(founded.extension(Groundstaff.EXTENSION).annualWage(club), paid);
        career.competition().divisions().keySet().forEach(c ->
                assertTrue(career.extension(Groundstaff.EXTENSION).employedBy(c).isPresent(), "club " + c));
        Groundsperson before = founded.extension(Groundstaff.EXTENSION).people().getFirst();
        Groundstaff after = career.extension(Groundstaff.EXTENSION);
        after.person(before.id()).ifPresent(p -> assertEquals(before.age() + 1, p.age()));
        assertNotEquals(founded.extension(Groundstaff.EXTENSION).people().size(), after.people().size());
    }

    @Test
    void aSingleRequestLapsesAtTheWinterAndAStandingOneStays() {
        Career founded = Worlds.founded();
        PitchRequests requests = PitchRequests.NONE.withStanding(1, CricketFormats.T20, PitchType.ROAD)
                .withSingle(7L, PitchType.DUSTBOWL);
        Career asked = founded.withExtension(Groundstaff.EXTENSION,
                founded.extension(Groundstaff.EXTENSION).withRequests(requests));
        PitchRequests after = Groundspeople.winter(asked, new ArrayList<>()).extension(Groundstaff.EXTENSION)
                .requests();
        assertEquals(Map.of(), after.single());
        assertEquals(requests.standing(), after.standing());
    }
}
