package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.SeasonTargets;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Ledger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BoardReportTest {

    private static final Career CAREER = Worlds.founded();
    private static final int CLUB = CAREER.userClub().orElseThrow();

    private static BoardReport.Factor factor(BoardReport report, String name) {
        return report.factors().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    private static Career withTargets(Career career, SeasonTargets targets) {
        List<SeasonTargets> all = new ArrayList<>(career.management().targets().stream()
                .filter(t -> t.clubId() != CLUB).toList());
        all.add(targets);
        var m = career.management();
        return career.withManagement(new org.merrihurst.subtletungsten.league.board.ManagementState(m.season(),
                m.userManagerId(), m.managers(), m.appointments(), all, m.vacancies(), m.offers(), m.jobs(),
                m.seasons()));
    }

    @Test
    void aSeasonNotYetPlayedHasNoPositionToJudge() {
        BoardReport report = BoardReport.of(CAREER, CLUB).orElseThrow();
        assertEquals(5, report.factors().size());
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
    void theCupFactorFollowsTheRoundReached() {
        SeasonTargets targets = CAREER.management().targetsFor(CLUB).orElseThrow();
        assertTrue(factor(BoardReport.of(CAREER, CLUB).orElseThrow(), "Cup").detail().startsWith("They'd like"));
        Career far = reaching(targets.cupRound());
        BoardReport.Factor cup = factor(BoardReport.of(far, CLUB).orElseThrow(), "Cup");
        assertEquals(1, cup.mood());
        assertTrue(cup.detail().startsWith("Reached the"), cup.detail());
        assertEquals(targets.cupRound() > 1 ? 0 : 1,
                factor(BoardReport.of(reaching(Math.max(1, targets.cupRound() - 1)), CLUB).orElseThrow(), "Cup").mood());
    }

    private static Career reaching(int round) {
        CupState cup = CAREER.competition().cup();
        return CAREER.withCompetition(CAREER.competition().withCup(new CupState(cup.nextRound(), cup.through(),
                cup.drawn(), Map.of(CLUB, round), cup.winner())));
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
        Career none = CAREER.withManagement(new org.merrihurst.subtletungsten.league.board.ManagementState(m.season(),
                m.userManagerId(), m.managers(), m.appointments(), List.of(), m.vacancies(), m.offers(), m.jobs(),
                m.seasons()));
        Optional<BoardReport> report = BoardReport.of(none, CLUB);
        assertTrue(report.isEmpty());
    }
}
