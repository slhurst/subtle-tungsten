package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TopPerformersTest {

    private static Scorecard card(List<Scorecard.Batter> batters, List<Scorecard.Bowler> bowlers) {
        return new Scorecard("A", "B", 0, 0, "20", "0.00", batters, List.of(), Scorecard.Extras.NONE, bowlers, false, "");
    }

    private static Scorecard.Batter batter(String name, String dismissal, int runs, int balls) {
        return new Scorecard.Batter(name, dismissal, runs, balls, 0, 0);
    }

    private static Scorecard.Bowler bowler(String name, int runs, int wickets) {
        return new Scorecard.Bowler(name, "4", 0, runs, wickets);
    }

    private static List<String> names(List<TopPerformers.Performance> performances) {
        return performances.stream().map(TopPerformers.Performance::name).toList();
    }

    @Test
    void theThreeHighestScorersAreListedQuickerFirstWhenLevel() {
        TopPerformers top = TopPerformers.of(List.of(card(List.of(
                batter("slow", "b X", 40, 50), batter("best", "not out", 72, 41), batter("quick", "not out", 40, 20),
                batter("fourth", "b X", 12, 5), batter("duck", "b X", 0, 1)), List.of())));
        assertEquals(List.of("best", "quick", "slow"), names(top.batters()));
        assertEquals("72* (41)", top.batters().get(0).figures());
        assertEquals("40* (20)", top.batters().get(1).figures());
        assertEquals("40 (50)", top.batters().get(2).figures());
    }

    @Test
    void bowlersNeedAWicketAndTheCheaperIsBetterWhenLevel() {
        TopPerformers top = TopPerformers.of(List.of(card(List.of(batter("duck", "b X", 0, 1)),
                List.of(bowler("dear", 40, 2), bowler("none", 5, 0), bowler("cheap", 18, 2), bowler("most", 60, 3)))));
        assertEquals(List.of("most", "cheap", "dear"), names(top.bowlers()));
        assertEquals("3/60 (4 ov)", top.bowlers().getFirst().figures());
        assertEquals("B", top.bowlers().getFirst().team());
        assertEquals(List.of(), top.batters(), "nobody scored");
    }

    @Test
    void aPlayersInningsAreCountedTogether() {
        TopPerformers top = TopPerformers.of(List.of(
                card(List.of(batter("twice", "b X", 45, 80), batter("once", "b X", 60, 70)),
                        List.of(bowler("steady", 30, 2))),
                card(List.of(batter("twice", "not out", 30, 40)), List.of(bowler("steady", 20, 1)))));
        assertEquals(List.of("twice", "once"), names(top.batters()));
        assertEquals("45 (80) & 30* (40)", top.batters().getFirst().figures());
        assertEquals("A", top.batters().getFirst().team());
        assertEquals("2/30 (4 ov) & 1/20 (4 ov)", top.bowlers().getFirst().figures());
    }
}
