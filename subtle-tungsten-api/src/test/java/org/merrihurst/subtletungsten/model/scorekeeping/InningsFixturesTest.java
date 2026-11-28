package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class InningsFixturesTest {

    private final Team a = team("A", 1);
    private final Team b = team("B", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        return new Team(players.build(), name, id);
    }

    @Test
    void bowlsTheScoreInAsFewOversAsItFits() {
        Innings innings = innings(a, b, MatchType.TEST).runs(100).wickets(3).build();
        assertEquals(100, innings.getRuns());
        assertEquals(3, innings.getWickets());
        assertEquals(4, innings.getOvers().size(), "17 balls of 6s, a 4 and three wickets");
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertFalse(innings.isDeclared());
    }

    @Test
    void padsOutTheOversAskedFor() {
        Innings innings = innings(a, b, MatchType.TEST).runs(12).overs(10).build();
        assertEquals(10, innings.getOvers().size());
        assertEquals(12, innings.getRuns());
    }

    @Test
    void canBeLeftInProgressOrDeclared() {
        Innings going = innings(a, b, MatchType.TEST).runs(50).wickets(2).inProgress().build();
        assertEquals(InningsStatus.IN_PROGRESS, going.getStatus());
        assertTrue(going.canDeclare());

        Innings declared = innings(a, b, MatchType.TEST).runs(50).wickets(2).declared().build();
        assertEquals(InningsStatus.COMPLETE, declared.getStatus());
        assertTrue(declared.isDeclared());
    }

    @Test
    void allOutEndsOnTheLastWicketWithNobodyOnStrike() {
        Innings innings = innings(a, b, MatchType.TEST).runs(30).wickets(10).build();
        assertTrue(innings.isAllOut());
        assertTrue(innings.getOvers().getLast().ballResults().getLast().wicket());
        assertNull(innings.getOvers().getLast().nextOverStriker());
        assertTrue(innings.yetToBat().isEmpty());
    }

    @Test
    void refusesScoresThatCantHappen() {
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TEST).runs(-1).build());
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TEST).wickets(11).build());
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TEST).runs(100).overs(1).build(),
                "17 scoring balls don't fit in one over");
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TEST).wickets(10).inProgress().build(),
                "an innings that's all out is over");
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TEST).wickets(10).declared().build(),
                "a side that's all out can't declare");
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TEST).build(),
                "nothing bowled and nobody out can't be complete");
        assertThrows(IllegalArgumentException.class, () -> innings(a, b, MatchType.TWENTY_OVER).overs(21).build(),
                "more overs than a T20 innings has");
    }
}
