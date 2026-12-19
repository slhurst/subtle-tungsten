package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.Ledger;
import org.merrihurst.career.motorsport.Careers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BoardReportTest {

    private static final Career CAREER = Careers.founded();
    private static final int CLUB = CAREER.userClub().orElseThrow();

    private static BoardReport.Factor factor(BoardReport report, String name) {
        return report.factors().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    private static Career withTargets(Career career, SeasonTargets targets) {
        List<SeasonTargets> all = new ArrayList<>(career.management().targets().stream()
                .filter(t -> t.clubId() != CLUB).toList());
        all.add(targets);
        var m = career.management();
        return career.withManagement(new org.merrihurst.career.board.ManagementState(m.season(),
                m.userManagerId(), m.managers(), m.appointments(), all, m.vacancies(), m.offers(), m.jobs(),
                m.seasons()));
    }

    @Test
    void aSeasonNotYetPlayedHasNoPositionToJudge() {
        BoardReport report = BoardReport.of(CAREER, CLUB).orElseThrow();
        // A sport with no cup leaves the cup out; a sport with one is tested in the app's BoardReportCupTest
        assertEquals(4, report.factors().size());
        assertTrue(report.factors().stream().noneMatch(f -> f.name().equals("Cup")));
        assertEquals(0, report.played());
        assertTrue(factor(report, "League position").detail().startsWith("No matches played yet"));
        assertEquals(0, factor(report, "League position").mood(), "the table's starting order neither helps nor hurts");
        assertEquals(0, factor(report, "Crowds").mood());
        assertEquals("No gates yet", factor(report, "Crowds").detail());
        assertEquals(CAREER.management().userAppointment().orElseThrow().confidence(), report.confidence());
    }

    @Test
    void aClubOutsideThePyramidHasNoReport() {
        assertTrue(BoardReport.of(CAREER, 99_999).isEmpty());
    }

    @Test
    void aWageBillOverBudgetCostsTheManager() {
        SeasonTargets targets = CAREER.management().targetsFor(CLUB).orElseThrow();
        Career tight = withTargets(CAREER, new SeasonTargets(CLUB, targets.targetFinish(), targets.cupRound(), 1));
        BoardReport.Factor wages = factor(BoardReport.of(tight, CLUB).orElseThrow(), "Wage bill");
        assertEquals(-1, wages.mood());
        assertTrue(wages.detail().contains("against a budget of £1"), wages.detail());
        Career generous = withTargets(CAREER, new SeasonTargets(CLUB, targets.targetFinish(), targets.cupRound(),
                Long.MAX_VALUE / 2));
        assertEquals(0, factor(BoardReport.of(generous, CLUB).orElseThrow(), "Wage bill").mood());
    }

    @Test
    void anOverdrawnBankIsHeldAgainstTheManager() {
        Map<Integer, ClubFinances> finances = new HashMap<>(CAREER.money().finances());
        finances.put(CLUB, CAREER.money().finances().get(CLUB).withLedger(Ledger.opening(-5_000)));
        Career overdrawn = CAREER.withMoney(CAREER.money().withFinances(finances));
        BoardReport.Factor bank = factor(BoardReport.of(overdrawn, CLUB).orElseThrow(), "Bank");
        assertEquals(-1, bank.mood());
        assertEquals("Overdrawn by £5,000", bank.detail());
        finances.put(CLUB, CAREER.money().finances().get(CLUB).withLedger(Ledger.opening(7_000)));
        Career inCredit = CAREER.withMoney(CAREER.money().withFinances(finances));
        assertEquals("In credit by £7,000", factor(BoardReport.of(inCredit, CLUB).orElseThrow(), "Bank").detail());
    }

    @Test
    void ordinalsHandleTheTeens() {
        assertEquals("1st", BoardReport.ordinal(1));
        assertEquals("2nd", BoardReport.ordinal(2));
        assertEquals("3rd", BoardReport.ordinal(3));
        assertEquals("4th", BoardReport.ordinal(4));
        assertEquals("11th", BoardReport.ordinal(11));
        assertEquals("12th", BoardReport.ordinal(12));
        assertEquals("13th", BoardReport.ordinal(13));
        assertEquals("21st", BoardReport.ordinal(21));
        assertEquals("112th", BoardReport.ordinal(112));
    }

    @Test
    void theOptionalIsEmptyWithoutTargets() {
        var m = CAREER.management();
        Career none = CAREER.withManagement(new org.merrihurst.career.board.ManagementState(m.season(),
                m.userManagerId(), m.managers(), m.appointments(), List.of(), m.vacancies(), m.offers(), m.jobs(),
                m.seasons()));
        Optional<BoardReport> report = BoardReport.of(none, CLUB);
        assertTrue(report.isEmpty());
    }
}
