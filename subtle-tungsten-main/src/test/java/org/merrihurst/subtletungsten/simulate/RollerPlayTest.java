package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The roller in whole simulated matches.
 */
class RollerPlayTest {

    private final Team a = Teams.numbered("A", 1, "A");
    private final Team b = Teams.numbered("B", 2, "B");

    @Test
    void everySideButTheFirstHasItsChoiceBeforeItsInningsAndEachDay() {
        List<Innings> inningses = InningsSimulator.playMatch(a, b, 11, MatchType.TEST);

        assertTrue(inningses.size() > 2);
        for (int i = 0; i < inningses.size(); i++) {
            List<Rolled> rollings = inningses.get(i).getRollings();
            if (!inningses.get(i).getOvers().isEmpty()) {
                assertEquals(i > 0, !rollings.isEmpty() && rollings.getFirst().over() == 0);
            }
            for (Rolled rolled : rollings) {
                assertTrue(rolled.over() == 0 || rolled.elapsed() % MatchType.TEST.getOversPerDay() == 0,
                        rolled + " wasn't at the start of a day");
            }
        }
    }

    @Test
    void aLimitedOversMatchIsNeverRolled() {
        assertTrue(InningsSimulator.playMatch(a, b, 11, MatchType.FIFTY_OVER).stream()
                .allMatch(innings -> innings.getRollings().isEmpty()));
    }

    @Test
    void theFastReadingOfARolledPitchIsTheFullOne() {
        List<Innings> inningses = InningsSimulator.playMatch(a, b, 11, MatchType.TEST);
        Match match = new Match(1, ImmutableList.copyOf(inningses.subList(0, 2)), a, b, MatchType.TEST);
        match = match.withInnings(new Innings(b, a, _ -> false, MatchType.TEST).offerRollers());
        match.getLatestInnings().roll(Roller.HEAVY, match.oversElapsed());

        PitchWear.Tracker wear = new PitchWear.Tracker(match.surface());
        PitchInPlay followed = PitchInPlay.of(match, MatchStage.of(match, Workload.of(match), wear));
        PitchInPlay read = PitchInPlay.of(match);

        assertEquals(read.rolled(), followed.rolled());
        for (End end : End.values()) {
            for (PitchSpot spot : List.of(new PitchSpot(6, 0), new PitchSpot(4, 40), new PitchSpot(2, -30))) {
                assertEquals(read.at(end, spot), followed.at(end, spot));
            }
        }
        assertFalse(read.rolled().flattening() == 0);
        // The simulator takes the pitch as a whole from the one it built for the over, rather than ask the match
        assertEquals(match.pitch(), followed.overall());
        assertEquals(match.pitch(), read.overall());
        assertFalse(match.pitch().equals(match.unrolledPitch()));
    }
}
