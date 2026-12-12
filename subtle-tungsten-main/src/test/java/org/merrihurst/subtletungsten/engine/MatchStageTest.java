package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        assertEquals(new MatchStage(0, true, Workload.freshAtStartOf(MatchType.TEST), MatchType.TEST, Weather.NEUTRAL,
                        PitchSurface.NEUTRAL, Footmarks.NONE, List.of(), true),
                atStart(MatchType.TEST));
    }

    @Test
    void theStageHasTheMatchsWeather() {
        MatchWeather overcast = new MatchWeather(List.of(Weather.Sky.OVERCAST), false);
        Match match = new Match(1, ImmutableList.of(), team(1), team(2), MatchType.TWENTY_OVER, null, overcast);
        assertEquals(new Weather(Weather.Sky.OVERCAST, false), MatchStage.of(match).weather());
    }

    @Test
    void theStageShowsThePitchsTypeAndCracksButNotItsPatches() {
        PitchArea area = new PitchArea(new PitchSpot(5, 0), 2, 20);
        PitchFeature crack = new PitchFeature.Crack(End.A, area);
        PitchSurface surface = new PitchSurface(PitchType.DUSTBOWL, List.of(
                new PitchFeature.LowPatch(End.A, area), crack, new PitchFeature.HighSpot(End.B, area)));
        Match match = new Match(1, ImmutableList.of(), team(1), team(2), MatchType.TEST, null, MatchWeather.NEUTRAL,
                surface);

        PitchSurface seen = new PitchSurface(PitchType.DUSTBOWL, List.of(crack));
        assertEquals(seen, MatchStage.of(match).pitch());
        assertEquals(seen, MatchStage.NO_MATCH.withPitch(surface).pitch());
    }

    @Test
    void aOneDayMatchHasNoMorningSession() {
        assertEquals(new MatchStage(0, false).withMatchType(MatchType.FIFTY_OVER), atStart(MatchType.FIFTY_OVER));
    }

    @Test
    void onlyAStageOfAMatchIsInOne() {
        assertTrue(atStart(MatchType.TWENTY_OVER).inMatch());
        assertFalse(MatchStage.NO_MATCH.withMatchType(MatchType.TWENTY_OVER).inMatch());
    }
}
