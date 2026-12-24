package org.merrihurst.subtletungsten.engine.chance;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The chances in a match whose captains may forfeit, which play on from between innings.
 */
class WinSimulatorForfeitTest {

    private static final int RUNS = 12;

    private final Team us = Teams.numbered("Us", 1, "Us", (i, b) -> b.keeper(i == 1));
    private final Team them = Teams.numbered("Them", 2, "Them", (i, b) -> b.keeper(i == 1));

    private static Innings innings(Team batting, Team bowling, int runs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs).wickets(10).overs(100).build();
    }

    private Match match(MatchWeather weather, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), us, them, MatchType.TEST, null, weather);
    }

    private static Match forfeited(Match before, Team batting, Team bowling) {
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST).comingAfter(before);
        innings.setMaxOvers(before.maxOversForNextInnings());
        innings.forfeit();
        return before.withInnings(innings);
    }

    @Test
    void theSimulatedCaptainForfeitsAsTheComputerWould() {
        Match shortOfTime = match(MatchWeather.NEUTRAL.withStoppages(
                List.of(new Stoppage(Stoppage.Cause.RAIN, 100, 205))), innings(us, them, 399), innings(them, us, 200));

        // Each run has the same luck, so they only agree if the runs from before the innings give it up
        assertEquals(WinSimulator.chance(forfeited(shortOfTime, us, them), 2, 0, RUNS),
                WinSimulator.chance(shortOfTime, 1, 600, RUNS));
    }

    @Test
    void aForfeitedFirstInningsLeavesTheFollowOnToTheSideAhead() {
        Match match = forfeited(match(MatchWeather.NEUTRAL, innings(them, us, 600)), us, them);
        assertTrue(match.isFollowOnAvailable());

        assertTrue(WinSimulator.chance(match, 1, 0, RUNS).lost() > 0.5);
    }
}
