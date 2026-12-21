package org.merrihurst.career.commerce;




import org.merrihurst.career.UserEdit;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Decision;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.commerce.Commerce.OpenOffer;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.career.finance.BankLoan;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.Sponsorship;
import org.merrihurst.career.finance.Stadium;
import org.merrihurst.career.finance.TicketPrices;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.persistence.CareerMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UserFinanceTest {

    private static final Career START = Worlds.founded();
    private static final int CLUB = START.userClub().orElseThrow();

    private static String key(OpenOffer open) {
        return Labels.key(open.slot(), open.offer().sponsor());
    }

    private static Career withFinances(Career career, ClubFinances finances) {
        Map<Integer, ClubFinances> all = new HashMap<>(career.money().finances());
        all.put(CLUB, finances);
        return career.withMoney(career.money().withFinances(all));
    }

    private static Career withStadium(Career career, Stadium stadium) {
        Map<Integer, Stadium> all = new HashMap<>(career.money().stadiums());
        all.put(CLUB, stadium);
        return career.withMoney(career.money().withStadiums(all));
    }

    @Test
    void aNewCareerHasOffersWaitingForTheUsersVacantSlots() {
        List<OpenOffer> offers = START.money().commerce().offersFor(CLUB);
        assertFalse(offers.isEmpty());
        assertTrue(offers.stream().allMatch(o -> o.week() == 0 && !o.negotiated()));
        assertTrue(START.money().sponsorships().getOrDefault(CLUB, List.of()).isEmpty());
        assertEquals(offers, UserFinance.withOffers(START).money().commerce().offersFor(CLUB),
                "asking again makes no more");
    }

    @Test
    void offersLeftAloneLapseIntoTheBestDealForEachSlot() {
        Career lapsed = UserFinance.lapse(START);
        assertTrue(lapsed.money().commerce().offers().isEmpty());
        long slots = START.money().commerce().offersFor(CLUB).stream().map(OpenOffer::slot).distinct().count();
        assertEquals(slots, lapsed.money().sponsorships().get(CLUB).size());
        assertTrue(lapsed.news().getFirst().text().startsWith("Your commercial staff agreed"));
        assertSame(lapsed, UserFinance.lapse(lapsed), "nothing waiting, nothing to do");
    }

    @Test
    void acceptingAnOfferSignsItAndClearsTheOthersForItsSlot() {
        OpenOffer first = START.money().commerce().offersFor(CLUB).getFirst();
        Career signed = SponsorDesk.accept(START, key(first));
        List<Sponsorship> deals = signed.money().sponsorships().get(CLUB);
        assertEquals(1, deals.size());
        assertEquals(first.offer(), deals.getFirst().terms());
        assertTrue(signed.money().commerce().offersFor(CLUB).stream().noneMatch(o -> o.slot().equals(first.slot())));
        assertThrows(IllegalArgumentException.class, () -> SponsorDesk.accept(signed, key(first)));
        assertFalse(SponsorDesk.report(signed).deals().isEmpty());
    }

    @Test
    void theBoardAllowsWagesForASponsorTheUserSigns() {
        OpenOffer first = START.money().commerce().offersFor(CLUB).getFirst();
        Career signed = SponsorDesk.accept(START, key(first));
        long before = START.management().targetsFor(CLUB).orElseThrow().wageBudget();
        assertEquals(before + first.offer().annualFee() * 3 / 4,
                signed.management().targetsFor(CLUB).orElseThrow().wageBudget(),
                "as much as the board would have allowed had the deal been signed before it set the budget");
        assertEquals(START.management().targets().stream().filter(t -> t.clubId() != CLUB).toList(),
                signed.management().targets().stream().filter(t -> t.clubId() != CLUB).toList(),
                "and no other board's");
    }

    @Test
    void decliningALeavesTheSlotVacantAndNotOfferedAgainThisSeason() {
        OpenOffer first = START.money().commerce().offersFor(CLUB).getFirst();
        Career declined = SponsorDesk.decline(START, key(first));
        assertTrue(declined.money().commerce().offersFor(CLUB).stream().noneMatch(o -> o.slot().equals(first.slot())));
        assertTrue(SponsorDesk.report(declined).vacant().contains(first.slot()));
        Career later = UserFinance.afterTick(declined, declined.at(declined.season(), 1)).career();
        assertTrue(later.money().commerce().offersFor(CLUB).stream().noneMatch(o -> o.slot().equals(first.slot())));
    }

    @Test
    void askingForMoreMayRaiseTheFeeHoldOrLoseTheOffer() {
        Map<SponsorDesk.Outcome, Integer> seen = new java.util.EnumMap<>(SponsorDesk.Outcome.class);
        for (long seed = 0; seed < 60; seed++) {
            Career other = new Career(seed, START.season(), START.week(), START.userName(), START.world(),
                    START.market(), START.squads(), START.competition(), START.money(), START.management(),
                    START.news(), START.own(), START.id(), START.decided(), START.coaches(),
                    START.women(), START.difficulty(), START.extensions(), START.sport());
            OpenOffer open = other.money().commerce().offersFor(CLUB).getFirst();
            UserEdit.Result<SponsorDesk.Outcome> result = SponsorDesk.negotiate(other, key(open));
            seen.merge(result.value(), 1, Integer::sum);
            List<OpenOffer> after = result.career().money().commerce().offersFor(CLUB);
            switch (result.value()) {
                case RAISED -> {
                    OpenOffer raised = after.stream().filter(o -> key(o).equals(key(open))).findFirst().orElseThrow();
                    assertTrue(raised.offer().annualFee() > open.offer().annualFee());
                    assertTrue(raised.negotiated());
                    assertThrows(IllegalArgumentException.class, () -> SponsorDesk.negotiate(result.career(),
                            key(open)));
                }
                case HELD -> assertTrue(after.stream().anyMatch(o -> key(o).equals(key(open)) && o.negotiated()));
                case WALKED -> {
                    assertTrue(after.stream().noneMatch(o -> key(o).equals(key(open))));
                    assertTrue(result.career().money().commerce().declined().stream()
                            .anyMatch(d -> d.slot().equals(open.slot())), "and it can't come straight back");
                }
            }
        }
        assertEquals(3, seen.size(), seen.toString());
    }

    @Test
    void ticketPricesAreSetForEachFormatWithinRange() {
        var report = TicketDesk.report(START, new Clubs(Worlds.CLUBS, START));
        assertFalse(report.chosen());
        TicketPrices usual = TicketPrices.usual(START.competition().divisions().get(CLUB), CricketFormats.ALL);
        assertEquals(START.money().ticketPrices().get(CLUB), report.prices(), "the club's rule set them");
        assertTrue(usual.price(CricketFormats.FOUR_DAY) < usual.price(CricketFormats.T20), "a day of four-day cricket costs less");
        TicketPrices doubled = usual.map((_, price) -> price * 2);
        Career set = TicketDesk.set(START, doubled);
        assertEquals(doubled, set.money().ticketPrices().get(CLUB));
        assertEquals(doubled, set.money().commerce().chosenPrices().get(CLUB));
        assertTrue(TicketDesk.report(set, new Clubs(Worlds.CLUBS, set)).chosen());
        assertThrows(IllegalArgumentException.class,
                () -> TicketDesk.set(START, usual.with(CricketFormats.ONE_DAY, usual.price(CricketFormats.ONE_DAY) * 10)));
        assertThrows(IllegalArgumentException.class,
                () -> TicketDesk.set(START, usual.with(CricketFormats.FOUR_DAY, 0)));
        assertEquals(CricketFormats.ALL,
                report.formats().stream().map(TicketDesk.FormatReport::format).toList());
        for (TicketDesk.FormatReport format : report.formats()) {
            assertEquals(report.prices().price(format.format()), format.price());
            assertTrue(format.projections().stream().anyMatch(TicketDesk.Projection::current));
            var best = format.projections().stream().filter(TicketDesk.Projection::best).toList();
            assertEquals(List.of(format.best()), best.stream().map(TicketDesk.Projection::price).toList());
            assertTrue(format.interested() > best.getFirst().crowd(), "not everyone interested pays");
            var crowds = format.projections().stream().map(TicketDesk.Projection::crowd).toList();
            assertTrue(crowds.getFirst() >= crowds.getLast(), "dearer tickets draw fewer: " + crowds);
        }
        int t20 = report.formats().getLast().projections().getLast().crowd();
        int fourDay = report.formats().getFirst().projections().getLast().crowd();
        assertTrue(fourDay < t20, "a four-day match draws fewer than a T20: " + fourDay + " against " + t20);
    }

    @Test
    void aChosenTicketPriceIsKeptWithinWhatTheDivisionAllows() {
        TicketPrices dearest = TicketPrices.usual(START.competition().divisions().get(CLUB), CricketFormats.ALL)
                .map((_, price) -> price * 3);
        Career set = TicketDesk.set(START, dearest);
        Map<Integer, org.merrihurst.career.model.Division> divisions = new HashMap<>(
                set.competition().divisions());
        divisions.put(CLUB, org.merrihurst.subtletungsten.league.cricket.CountyPyramid.NATIONAL_NORTH);
        Career relegated = set.withCompetition(set.competition().withDivisions(divisions));
        assertTrue(TicketLimits.clamped(relegated, CLUB, dearest).price(CricketFormats.T20) < dearest.price(CricketFormats.T20));
        var choices = new org.merrihurst.career.choices.UserClubChoices(
                new org.merrihurst.career.choices.ComputerChoices(Worlds.CLUBS,
                        org.merrihurst.subtletungsten.league.cricket.CricketLineUp.INSTANCE));
        assertEquals(dearest, choices.ticketPrices(set, CLUB));
        TicketPrices kept = choices.ticketPrices(relegated, CLUB);
        for (CompetitionFormat format : CricketFormats.ALL) {
            assertTrue(kept.price(format) < dearest.price(format), format.name());
        }
    }

    @Test
    void theBooksShowTheLedgerTheWageBillAndAForecast() {
        FinanceDesk.Report report = FinanceDesk.report(START);
        assertEquals(START.money().finances().get(CLUB).balance(), report.balance());
        assertTrue(report.wageBill() > 0);
        assertTrue(report.wageBudget().isPresent());
        assertFalse(report.lines().isEmpty());
        assertTrue(report.lines().getFirst().category().income());
        assertEquals(FinanceDesk.Standing.HEALTHY, report.standing());
        // A club with nothing in the bank and the usual outgoings forecasts a loss for the season
        Career broke = withFinances(START, ClubFinances.opening(CLUB, 0));
        assertTrue(FinanceDesk.forecast(broke, CLUB) < FinanceDesk.forecast(
                withFinances(START, ClubFinances.opening(CLUB, 1_000_000)), CLUB));
    }

    @Test
    void oneFormatsCrowdsForecastTheOthersGates() {
        Fixture t20 = START.competition().fixtures().stream()
                .filter(f -> Sides.home(f) == CLUB && CricketFormats.T20.equals(f.format()) && !f.isCup())
                .findFirst().orElseThrow();
        // Played already, as far as the forecast can tell
        Fixture played = new Fixture(t20.id(), t20.season(), 0, t20.format(), t20.division(), t20.cupRound(),
                Sides.home(t20), Sides.away(t20), t20.neutralVenue());
        List<Fixture> fixtures = START.competition().fixtures().stream().map(f -> f == t20 ? played : f).toList();
        Career season = START.withCompetition(START.competition().withFixtures(fixtures));
        long thin = FinanceDesk.forecast(withCrowd(season, t20.id(), 400), CLUB);
        long full = FinanceDesk.forecast(withCrowd(season, t20.id(), 4_000), CLUB);
        assertTrue(full > thin, "the four-day and one-day gates to come follow the T20's crowd");
    }

    private static Career withCrowd(Career career, long fixtureId, int crowd) {
        return career.withMoney(career.money().withCommerce(career.money().commerce()
                .withCrowds(Map.of(fixtureId, new Commerce.Crowd(crowd, 10_000)))));
    }

    @Test
    void standingFollowsHowFarIntoTheRedTheClubIs() {
        var tier = org.merrihurst.career.finance.TierEconomics.of(
                START.competition().divisions().get(CLUB));
        assertEquals(FinanceDesk.Standing.OVERDRAWN, FinanceDesk.standing(
                ClubFinances.opening(CLUB, -tier.overdraft() / 4), tier));
        assertEquals(FinanceDesk.Standing.DANGER, FinanceDesk.standing(
                ClubFinances.opening(CLUB, -tier.overdraft() * 3 / 4), tier));
        assertEquals(FinanceDesk.Standing.ADMINISTRATION, FinanceDesk.standing(
                ClubFinances.opening(CLUB, 0).withAdministration(
                        new org.merrihurst.career.finance.Administration(2000, 3)), tier));
    }

    @Test
    void aLoanCanBePaidOffWhenTheClubHasTheCash() {
        ClubFinances finances = ClubFinances.opening(CLUB, 5_000_000).withLoans(List.of(BankLoan.of(1_000_000, 5)));
        Career owing = withFinances(START, finances);
        Career paid = FinanceDesk.repay(owing, 0, finances.loans().getFirst().outstanding());
        assertTrue(paid.money().finances().get(CLUB).loans().isEmpty());
        assertEquals(4_000_000, paid.money().finances().get(CLUB).balance());
        assertThrows(IllegalArgumentException.class, () -> FinanceDesk.repay(owing, 3, 1));
        assertThrows(IllegalArgumentException.class, () -> FinanceDesk.repay(owing, 0, 5), "a stale page");
        assertThrows(IllegalArgumentException.class, () -> FinanceDesk.repay(
                withFinances(START, ClubFinances.opening(CLUB, 10).withLoans(List.of(BankLoan.of(1_000_000, 5)))), 0, 1_000_000));
    }

    @Test
    void theUserIsToldWhenBuildingFinishesAndALoanNearsItsEnd() {
        Stadium building = START.money().stadiums().get(CLUB).start(BuildingProject.hospitality(2));
        Stadium going = building;
        while (!going.works().isEmpty()) {
            Stadium next = going.weekPasses();
            if (next.works().isEmpty()) {
                var result = UserFinance.afterTick(withStadium(START, going), withStadium(START, next));
                assertTrue(result.arrivals().stream().anyMatch(d -> d instanceof Decision.BuildingFinished));
                assertTrue(result.career().news().getFirst().text().contains("finished"));
            }
            going = next;
        }

        BankLoan far = new BankLoan(1_000_000, 10_000, 6, 60_000);
        BankLoan near = new BankLoan(1_000_000, 10_000, 4, 40_000);
        Career owing = withFinances(START, ClubFinances.opening(CLUB, 1).withLoans(List.of(far)));
        Career closer = withFinances(START, ClubFinances.opening(CLUB, 1).withLoans(List.of(near)));
        Career gone = withFinances(START, ClubFinances.opening(CLUB, 1));
        assertTrue(UserFinance.afterTick(owing, closer).arrivals().stream()
                .anyMatch(d -> d instanceof Decision.LoanDue due && due.weeksLeft() == 4));
        assertTrue(UserFinance.afterTick(closer, gone).arrivals().stream()
                .anyMatch(d -> d instanceof Decision.LoanDue due && due.weeksLeft() == 0));
        assertTrue(UserFinance.afterTick(closer, closer).arrivals().isEmpty(), "told once");
        // Two loans on the same terms are told apart: only the one that's paid off is reported
        Career twins = withFinances(START, ClubFinances.opening(CLUB, 1).withLoans(List.of(near, near)));
        Career oneLeft = withFinances(START, ClubFinances.opening(CLUB, 1).withLoans(List.of(near)));
        assertEquals(1, UserFinance.afterTick(twins, oneLeft).arrivals().stream()
                .filter(d -> d instanceof Decision.LoanDue due && due.weeksLeft() == 0).count());
    }

    @Test
    void whatTheUserChoseSurvivesASave() {
        Career set = TicketDesk.set(START, CricketFormats.prices(15, 30, 30));
        Career decoded = CareerMapper.decode(CareerMapper.encode(set));
        assertEquals(set.money().commerce(), decoded.money().commerce());
    }
}
