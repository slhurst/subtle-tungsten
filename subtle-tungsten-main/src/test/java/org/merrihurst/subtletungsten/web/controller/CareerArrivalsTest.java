package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Where the browser goes at each place Continue can stop. Every one is a page of the career, whose menu leads back to
 * the hub that has Continue.
 */
class CareerArrivalsTest {

    private static final Fixture FIXTURE = new Fixture(1, 2027, 1, CricketFormats.FOUR_DAY, CountyPyramid.ONE, 0, 1, 2,
            false);

    @Test
    void everyKindOfStopSendsTheBrowserToAPageOfTheCareer() {
        List<Decision> all = List.of(new Decision.OwnFixture(FIXTURE), new Decision.AwaitingMatch(FIXTURE, 5),
                new Decision.NewSeason(2028), new Decision.WindowClosing(13), new Decision.BidReceived(1, 2, 3),
                new Decision.ContractsExpiring(2), new Decision.Sacked(4), new Decision.JobOffered(4),
                new Decision.SponsorOffers(4, 2), new Decision.BuildingFinished(4, "a stand"),
                new Decision.LoanDue(4, 5, 6), new Decision.OwnWeekPlayed(2027, 3), new Decision.Paused(2027, 3));
        assertEquals(Decision.class.getPermittedSubclasses().length, all.size());
        for (Decision decision : all) {
            assertTrue(CareerArrivals.destination(decision).matches("redirect:/career(/[a-z]+(\\?[a-zA-Z]+=\\d+)?)?"),
                    CareerArrivals.destination(decision));
        }
    }

    @Test
    void theStopsWithPagesOfTheirOwn() {
        assertEquals("redirect:/career/sacked?clubId=4", CareerArrivals.destination(new Decision.Sacked(4)));
        assertEquals("redirect:/career/jobs", CareerArrivals.destination(new Decision.JobOffered(4)));
        assertEquals("redirect:/career/review?season=2027", CareerArrivals.destination(new Decision.NewSeason(2028)));
    }

    @Test
    void theStopsTheHubShowsLeaveTheBrowserThere() {
        assertEquals("redirect:/career", CareerArrivals.destination(new Decision.OwnFixture(FIXTURE)));
        assertEquals("redirect:/career", CareerArrivals.destination(new Decision.BidReceived(1, 2, 3)));
        assertEquals("redirect:/career", CareerArrivals.destination(new Decision.LoanDue(4, 5, 6)));
        assertEquals("redirect:/career", CareerArrivals.destination(new Decision.OwnWeekPlayed(2027, 3)));
    }
}
