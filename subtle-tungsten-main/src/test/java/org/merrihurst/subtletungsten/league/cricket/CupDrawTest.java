package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.Leagues;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class CupDrawTest {

    private final CupDraw cup = new CupDraw();
    private final List<Integer> amateurs = Leagues.ids(101, 160);

    private static FixtureResult result(Fixture tie, Outcome outcome) {
        return new FixtureResult(tie.id(), outcome.classify(tie), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
    }

    @Test
    void theBracketRunsFromAHundredAndThirtyClubsToOne() {
        Random random = new Random(1);
        Map<Division, List<Integer>> divisions = Leagues.pyramid();
        List<Integer> through = List.of();
        Set<Integer> entered = new HashSet<>();
        List<Integer> sizes = new ArrayList<>();
        long nextId = 1;
        for (CupRound round : CupRound.values()) {
            List<Integer> entrants = cup.entrants(round, through, divisions, amateurs);
            entered.addAll(entrants);
            sizes.add(entrants.size());
            CupRoundDraw draw = cup.draw(round, 2027, entrants, nextId, random);
            Set<Integer> drawn = new HashSet<>(draw.byes());
            for (Fixture tie : draw.ties()) {
                assertEquals(nextId++, tie.id());
                assertEquals(round.number(), tie.cupRound());
                assertEquals(round, CupRound.of(tie.cupRound()));
                assertEquals(SeasonCalendar.cupWeek(round.number()), tie.week());
                assertEquals(CricketFormats.ONE_DAY, tie.format());
                assertEquals(round == CupRound.FINAL, tie.neutralVenue());
                assertTrue(drawn.add(Sides.home(tie)));
                assertTrue(drawn.add(Sides.away(tie)));
            }
            assertEquals(new HashSet<>(entrants), drawn);
            List<FixtureResult> results = draw.ties().stream()
                    .map(tie -> result(tie, random.nextBoolean() ? Outcome.HOME_WIN : Outcome.AWAY_WIN))
                    .toList();
            through = draw.winners(results);
            assertEquals(round.survivors(), through.size(), round.label());
        }
        assertEquals(List.of(60, 64, 56, 40, 32, 16, 8, 4, 2), sizes);
        assertEquals(130, entered.size());
        assertEquals(1, through.size());
    }

    @Test
    void onlyTheFirstRoundHasByes() {
        CupRoundDraw draw = cup.draw(CupRound.FIRST_QUALIFYING, 2027, amateurs, 1, new Random(1));
        assertEquals(18, draw.ties().size());
        assertEquals(24, draw.byes().size());
    }

    @Test
    void theDrawIsOpen() {
        // Some seed draws a lower club at home to a higher one.
        List<Integer> entrants = Leagues.ids(1, 32);
        assertTrue(cup.draw(CupRound.THIRD, 2027, entrants, 1, new Random(2)).ties().stream()
                .anyMatch(tie -> Sides.home(tie) > Sides.away(tie)));
    }

    @Test
    void theWrongNumberOfClubsCannotBeDrawn() {
        assertThrows(IllegalArgumentException.class,
                () -> cup.draw(CupRound.FINAL, 2027, List.of(), 1, new Random(1)));
        assertThrows(IllegalArgumentException.class,
                () -> cup.draw(CupRound.FINAL, 2027, List.of(1, 2, 3), 1, new Random(1)));
    }

    @Test
    void thereAreNineRounds() {
        assertThrows(IllegalArgumentException.class, () -> CupRound.of(0));
        assertThrows(IllegalArgumentException.class, () -> CupRound.of(10));
        assertEquals(CupRound.FINAL, CupRound.of(9));
    }

    @Test
    void aCupTieNeedsAWinner() {
        CupRoundDraw draw = cup.draw(CupRound.FINAL, 2027, List.of(1, 2), 7, new Random(1));
        assertThrows(NullPointerException.class, () -> draw.winners(List.of()));
        assertThrows(IllegalArgumentException.class, () -> draw.winners(List.of(result(draw.ties().getFirst(), Outcome.TIE))));
    }

    @Test
    void prizesRiseAndTheGateIsSplit() {
        int last = 0;
        for (CupRound round : CupRound.values()) {
            assertTrue(round.winnerPrize() > last);
            assertEquals(round == CupRound.FINAL, round.loserPrize() > 0);
            last = round.winnerPrize();
        }
        assertEquals(new CupRound.GateShares(51, 50), CupRound.splitGate(101));
    }
}
