package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchResultTest {

    private static Team team(String name, long id) {
        return new Team(IntStream.range(0, 11)
                .mapToObj(i -> Players.player(name + i))
                .collect(ImmutableList.toImmutableList()), name, id);
    }

    @Test
    void summarisesEachKindOfResult() {
        Team winner = team("England", 1);
        Team loser = team("Australia", 2);
        assertEquals("England won by 3 wickets", new MatchResult(winner, loser, 200, 199, "by 3 wickets").summary());
        assertEquals("Match tied", new MatchResult(null, null, 150, 150, "").summary());
        assertEquals("Match drawn", new MatchResult(null, null, 300, 150, "", true).summary());
        assertEquals("England won by 3 wickets (with 12 balls remaining)",
                new MatchResult(winner, loser, 200, 199, "by 3 wickets", false, 12).summary());
        assertEquals("England won by 1 wicket (with 1 ball remaining)",
                new MatchResult(winner, loser, 200, 199, "by 1 wicket", false, 1).summary());
    }
}
