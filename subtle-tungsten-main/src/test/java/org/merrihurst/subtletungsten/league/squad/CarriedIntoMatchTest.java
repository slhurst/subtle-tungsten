package org.merrihurst.subtletungsten.league.squad;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.league.cricket.CricketConditioning;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarriedIntoMatchTest {
    private static Team team(long id) {
        List<Player> players = IntStream.range(0, 11)
                .mapToObj(i -> Players.named(id + "-" + i).keeper(i == 0).build())
                .toList();
        return new Team(players, "Team " + id, id);
    }

    @Test
    void aMatchCanStartWithTirednessCarriedIntoIt() {
        Team home = team(1);
        Team away = team(2);
        Player tired = home.players().getLast();
        Workload.Tiredness carried = CricketConditioning.tiredness(
                CricketConditioning.INSTANCE.atStartOfSeason(new Random(1)));
        Map<Player, Workload.Tiredness> atStart = Map.of(tired, new Workload.Tiredness(carried.spell(), 30));
        Match match = new Match(1, ImmutableList.of(), home, away, MatchType.TEST);

        assertEquals(30, Workload.of(match, atStart).carried().get(tired).workload());

        Match started = match.withInnings(new Innings(home, away, innings -> false, MatchType.TEST));
        assertEquals(30, Workload.of(started, atStart).carried().get(tired).workload());
        assertEquals(Map.of(), Workload.of(started).carried());
    }
}
