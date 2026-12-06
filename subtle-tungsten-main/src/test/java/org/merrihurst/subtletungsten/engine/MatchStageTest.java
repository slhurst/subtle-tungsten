package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchStageTest {

    private static Team team(long id) {
        return new Team(IntStream.range(0, 11)
                .mapToObj(i -> new Player(id + "-" + i, new BattingAttributes(50), new BowlingAttributes(50)))
                .collect(ImmutableList.toImmutableList()), "Team " + id, id);
    }

    private static MatchStage atStart(MatchType type) {
        return MatchStage.of(new Match(1, ImmutableList.of(), team(1), team(2), type));
    }

    @Test
    void aTestStartsInTheMorningSession() {
        assertEquals(new MatchStage(0, true, Workload.freshAtStartOf(MatchType.TEST), MatchType.TEST, Weather.NEUTRAL),
                atStart(MatchType.TEST));
    }

    @Test
    void theStageHasTheMatchsWeather() {
        MatchWeather overcast = new MatchWeather(List.of(Weather.Sky.OVERCAST), false);
        Match match = new Match(1, ImmutableList.of(), team(1), team(2), MatchType.TWENTY_OVER, null, overcast);
        assertEquals(new Weather(Weather.Sky.OVERCAST, false), MatchStage.of(match).weather());
    }

    @Test
    void aOneDayMatchHasNoMorningSession() {
        assertEquals(new MatchStage(0, false).withMatchType(MatchType.FIFTY_OVER), atStart(MatchType.FIFTY_OVER));
    }
}
