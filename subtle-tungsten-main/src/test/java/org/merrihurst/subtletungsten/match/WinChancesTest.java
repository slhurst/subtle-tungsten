package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.api.dto.toclient.ChanceReport;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.chance.Chance;
import org.merrihurst.subtletungsten.engine.moment.MomentRule;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.cricket.PlayerRole;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.web.controller.ChancesController;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class WinChancesTest {

    private final WinChances chances = new WinChances(8);

    private static Match match(CompetitionFormat format, int seed) {
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        SplittableRandom random = new SplittableRandom(seed);
        Set<String> taken = new HashSet<>();
        FixtureSide home = side(1, players, taken, random);
        FixtureSide away = side(2, players, taken, random);
        Fixture fixture = new Fixture(seed, 2000, 1, format, CountyPyramid.ONE, 0, 1, 2, false);
        return new FixtureSimulator(new RainForecast())
                .simulate(FixtureSetup.of(fixture, home, away, PitchType.values()[0], seed)).match();
    }

    private static FixtureSide side(int club, PlayerGenerator players, Set<String> taken, SplittableRandom random) {
        List<LeaguePlayer> xi = new ArrayList<>();
        PlayerRole[] order = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
                PlayerRole.BATTER, PlayerRole.ALL_ROUNDER, PlayerRole.WICKETKEEPER, PlayerRole.SPINNER,
                PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER};
        for (int i = 0; i < order.length; i++) {
            xi.add(players.generate(club * 100 + i,
                    new PlayerBrief(order[i], Nationality.ENGLISH, Region.SOUTH, 28, 70), taken, random));
        }
        return new FixtureSide(club, "Club " + club, xi, null);
    }

    private static int balls(Innings innings) {
        return innings.getOvers().stream().mapToInt(o -> o.ballResults().size()).sum();
    }

    private static void assertAddsUp(Chance chance) {
        assertEquals(1, chance.win() + chance.draw() + chance.loss(), 1e-9);
    }

    @Test
    void chancesAreTheSameEveryTimeAndLeaveTheMatchAsItWas() {
        Match match = match(CricketFormats.T20, 3);
        String before = match.inningses().toString();
        Chance first = chances.at(match, 0, 8);
        assertAddsUp(first);
        assertEquals(first, new WinChances(8).at(match, 0, 8));
        assertEquals(before, match.inningses().toString());
    }

    @Test
    void theFinishedMatchHasItsResult() {
        Match match = match(CricketFormats.T20, 3);
        MatchResult result = match.result();
        int last = match.inningses().size() - 1;
        Chance end = chances.at(match, last, balls(match.inningses().get(last)));
        assertEquals(match.playerTeam().equals(result.winner()) ? 1 : 0, end.win());
        assertEquals(match.opposingTeam().equals(result.winner()) ? 1 : 0, end.loss());
    }

    @Test
    void anyBallOfEveryFormatCanBePlayedOnFrom() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            Match match = match(format, 11);
            WinChances few = new WinChances(2);
            for (int i = 0; i < match.inningses().size(); i++) {
                int balls = balls(match.inningses().get(i));
                for (int ball = 0; ball <= balls; ball += 97) {
                    assertAddsUp(few.at(match, i, ball));
                }
                assertAddsUp(few.at(match, i, Math.max(0, balls - 1)));
            }
        }
    }

    @Slow
    @Test
    void theReportChartsTheMatchAndNamesItsTurningPoint() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            Match match = match(format, 5);
            ChanceReport report = chances.report(match);
            assertEquals(match.playerTeam().name(), report.us());
            assertTrue(report.points().size() > 3);
            assertTrue(report.points().stream().allMatch(p -> p.win() + p.draw() + p.loss() == 100));
            assertNotNull(report.turningPoint());
        }
    }

    @Test
    void movesAreDescribedForTheSideThatGained() {
        Match match = match(CricketFormats.T20, 3);
        Chance level = new Chance(0.5, 0, 0.5);
        assertEquals("Club 1's win chance: 50% to 80%", WinChances.describe(match, level, new Chance(0.8, 0, 0.2)));
        assertEquals("Club 2's win chance: 50% to 80%", WinChances.describe(match, level, new Chance(0.2, 0, 0.8)));
        assertEquals("Chance of a draw: 0% to 60%", WinChances.describe(match, level, new Chance(0.2, 0.6, 0.2)));
    }

    @Test
    void switchedOffItWorksNothingOut() {
        Match match = match(CricketFormats.T20, 3);
        assertNull(WinChances.NONE.moved(match, 0, 0));
        assertFalse(WinChances.NONE.swings(match, 0).swung(0, 0));
        assertSame(MomentRule.Swings.NONE, WinChances.NONE.swings(match, 0));
        assertTrue(WinChances.NONE.report(match).points().isEmpty());
    }

    @Test
    void aSwingIsAskedForByOverAndBall() {
        Match match = match(CricketFormats.T20, 3);
        // The last ball of a finished match settles nothing it hadn't, or everything: either way it's answered
        Innings chase = match.getLatestInnings();
        int over = chase.getOvers().size() - 1;
        chances.swings(match, match.inningses().size() - 1)
                .swung(over, chase.getOvers().getLast().ballResults().size() - 1);
        assertNotNull(chances.moved(match, 0, 0));
    }

    @Test
    void anotherClientsMatchHasNoChances() {
        MatchService service = new MatchService(new MatchRepository(MatchStore.NONE), null, null, null);
        ChancesController controller = new ChancesController(new ClientSession(), service, chances);

        assertThrows(ResponseStatusException.class,
                () -> controller.chances(1, new MockHttpServletRequest(), new MockHttpServletResponse()));
    }

    @Test
    void aPositionThatHasNotBeenReachedIsRefused() {
        Match match = match(CricketFormats.T20, 3);
        int beyond = balls(match.inningses().getFirst()) + 1;

        assertThrows(IllegalArgumentException.class, () -> chances.at(match, 0, beyond));
    }
}
