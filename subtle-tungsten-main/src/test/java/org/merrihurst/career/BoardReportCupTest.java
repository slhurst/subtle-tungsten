package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.board.SeasonTargets;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The board's report on the cup, which only a sport with one has: the rest of the report is tested on the core's
 * motorsport, in {@code career-core}'s {@code BoardReportTest}.
 */
class BoardReportCupTest {

    private static final Career CAREER = Worlds.founded();
    private static final int CLUB = CAREER.userClub().orElseThrow();

    private static BoardReport.Factor factor(BoardReport report, String name) {
        return report.factors().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void aSportWithACupIsJudgedOnItToo() {
        assertEquals(5, BoardReport.of(CAREER, CLUB).orElseThrow().factors().size());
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
}
