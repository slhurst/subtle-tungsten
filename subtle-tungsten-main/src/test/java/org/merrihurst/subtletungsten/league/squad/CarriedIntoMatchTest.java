package org.merrihurst.subtletungsten.league.squad;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarriedIntoMatchTest {
    private static Team team(long id) {
        List<Player> players = IntStream.range(0, 11)
                .mapToObj(i -> new Player(id + "-" + i, new BattingAttributes(50),
                        new BowlingAttributes(50),
                        i == 0))
                .toList();
        return new Team(players, "Team " + id, id);
    }

    @Test
    void aMatchCanStartWithTirednessCarriedIntoIt() {
        Team home = team(1);
        Team away = team(2);
        Player tired = home.players().getLast();
        Workload.Tiredness carried = PlayerCondition.atStartOfSeason(new Random(1)).tiredness();
        Map<Player, Workload.Tiredness> atStart = Map.of(tired, new Workload.Tiredness(carried.spell(), 30));
        Match match = new Match(1, ImmutableList.of(), home, away, MatchType.TEST);

        assertEquals(30, Workload.of(match, atStart).carried().get(tired).workload());

        Match started = match.withInnings(new Innings(home, away, innings -> false, MatchType.TEST));
        assertEquals(30, Workload.of(started, atStart).carried().get(tired).workload());
        assertEquals(Map.of(), Workload.of(started).carried());
    }
}
