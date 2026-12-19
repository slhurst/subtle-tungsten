package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchupsTest {

    private static FixtureResult result(InningsScore.Dismissal... dismissals) {
        InningsScore innings = new InningsScore(1, 100, dismissals.length, 120, false, List.of(), List.of(),
                List.of(), List.of(dismissals));
        return new FixtureResult(1, Outcome.DRAW.between(1, 2), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings)));
    }

    private static final Matchups MATCHUPS = Matchups.EMPTY.after(List.of(
            result(new InningsScore.Dismissal(1, 9, true), new InningsScore.Dismissal(2, 9, false)),
            result(new InningsScore.Dismissal(1, 9, false))));

    @Test
    void wicketsAddUpByPair() {
        assertEquals(new Dismissals(2, 1), MATCHUPS.of(1, 9));
        assertEquals(Dismissals.NONE, MATCHUPS.of(9, 1));
        assertEquals(Map.of(1, new Dismissals(2, 1), 2, new Dismissals(1, 0)), MATCHUPS.victimsOf(9));
    }

    @Test
    void pairsOfThoseWhoHaveGoneAreDropped() {
        assertEquals(Map.of(1, Map.of(9, new Dismissals(2, 1))), MATCHUPS.among(Set.of(1, 9)).byBatter());
        assertEquals(Matchups.EMPTY, MATCHUPS.among(Set.of(1, 2)));
    }

    @Test
    void theHistoryKeepsNoDismissals() {
        FixtureResult result = result(new InningsScore.Dismissal(1, 9, true));

        assertEquals(List.of(), ScoreSummary.of(result.forHistory()).innings().getFirst().dismissals());
        assertEquals(List.of(), ScoreSummary.of(result.slim()).innings().getFirst().dismissals());
    }
}
