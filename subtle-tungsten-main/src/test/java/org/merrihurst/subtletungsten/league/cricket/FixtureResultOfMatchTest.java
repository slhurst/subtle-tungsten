package org.merrihurst.subtletungsten.league.cricket;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import org.merrihurst.career.coaches.Coaching;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class FixtureResultOfMatchTest {

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());

    private final FixtureSetup oneDay = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 0);
    private final Team kent = oneDay.home().team();
    private final Team essex = oneDay.away().team();

    /**
     * A match in which the user plays Essex, the away side.
     */
    private Match match(MatchType type, Innings... inningses) {
        Match match = new Match(9, ImmutableList.of(), essex, kent, type);
        for (Innings innings : inningses) {
            match = match.withInnings(innings);
        }
        return match;
    }

    private Innings innings(Team batting, MatchType type, int runs, int wickets, int overs) {
        return InningsFixtures.innings(batting, batting.equals(kent) ? essex : kent, type)
                .runs(runs).wickets(wickets).overs(overs).build();
    }

    @Test
    void eachInningsIsKeptWithWhereTheyBattedAndWhichInningsItWas() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40),
                innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));

        FixtureResult result = simulator.resultOf(oneDay, match);

        List<CricketFigures> home = result.performances().stream().limit(11).map(CricketFigures::of).toList();
        List<CricketFigures> away = result.performances().stream().skip(11).map(CricketFigures::of).toList();
        List<CricketFigures.Knock> kentKnocks = home.stream().flatMap(f -> f.knocks().stream()).toList();
        // Each where they came in, one after another from the openers
        assertEquals(java.util.stream.IntStream.rangeClosed(1, kentKnocks.size()).boxed().collect(Collectors.toSet()),
                kentKnocks.stream().map(CricketFigures.Knock::position).collect(Collectors.toSet()));
        assertTrue(kentKnocks.size() >= 10);
        assertTrue(kentKnocks.stream().allMatch(k -> k.innings() == 1));
        assertEquals(10, kentKnocks.stream().filter(CricketFigures.Knock::out).count());
        assertTrue(away.stream().flatMap(f -> f.knocks().stream()).allMatch(k -> k.innings() == 2));
        assertTrue(away.stream().flatMap(f -> f.spells().stream()).allMatch(s -> s.innings() == 1));
        assertEquals(240, away.stream().flatMap(f -> f.spells().stream()).mapToInt(CricketFigures.Spell::balls).sum());
        for (CricketFigures figures : home) {
            assertEquals(figures.runs(), figures.knocks().stream().mapToInt(CricketFigures.Knock::runs).sum());
            assertEquals(figures.ballsFaced(), figures.knocks().stream().mapToInt(CricketFigures.Knock::balls).sum());
            assertEquals(figures.wickets(), figures.spells().stream().mapToInt(CricketFigures.Spell::wickets).sum());
            assertEquals(figures.runsConceded(),
                    figures.spells().stream().mapToInt(CricketFigures.Spell::runs).sum());
            assertEquals(PitchType.BALANCED, figures.pitch());
        }
        FixtureResult kept = result.forHistory();
        assertTrue(kept.performances().stream().map(CricketFigures::of)
                .allMatch(f -> f.knocks().isEmpty() && f.spells().isEmpty() && f.pitch() == null));
        assertEquals(result.performances().stream().map(CricketFigures::of).mapToInt(CricketFigures::runs).sum(),
                kept.performances().stream().map(CricketFigures::of).mapToInt(CricketFigures::runs).sum());
    }

    @Test
    void aMatchTheUserPlayedIsSummedUpFromItsScorecards() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40),
                innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));

        FixtureResult result = simulator.resultOf(oneDay, match);

        assertEquals(Outcome.HOME_WIN, Outcome.of(oneDay.fixture(), result));
        assertEquals("Kent won by 50 runs", result.summary());
        // Bowled out, so its runs count over all 50 overs
        assertEquals(new SideScore(200, 10, 300), ScoreSummary.of(result).home());
        assertEquals(new SideScore(150, 3, 300), ScoreSummary.of(result).away());
        assertEquals(1, result.daysPlayed());
        PlayerPerformance opener = result.performances().getFirst();
        assertEquals(100, opener.playerId());
        assertEquals(1, CricketFigures.of(opener).innings());
        assertEquals(200,
                result.performances().stream().limit(11).map(CricketFigures::of).mapToInt(CricketFigures::runs).sum());
        assertEquals(10, result.performances().stream().skip(11).map(CricketFigures::of)
                .mapToInt(CricketFigures::wickets).sum());
        assertEquals(240, result.performances().stream().skip(11).map(CricketFigures::of)
                .mapToInt(CricketFigures::ballsBowled).sum());
    }

    @Test
    void theCaptainIsRecordedAsHavingCaptainedAndASideWithoutOneRecordsNobody() {
        FixtureSide home = oneDay.home();
        int captainId = home.xi().get(2).id();
        FixtureSetup captained = FixtureSetup.of(oneDay.fixture(),
                new FixtureSide(home.clubId(), home.name(), home.xi(), null, List.of(), captainId), oneDay.away(),
                PitchType.BALANCED, oneDay.seed());
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40),
                innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));

        FixtureResult result = simulator.resultOf(captained, match);

        // Essex's players have no captaincy rated, so the selectors name nobody
        assertEquals(List.of(captainId), result.performances().stream().filter(PlayerPerformance::captain)
                .map(PlayerPerformance::playerId).toList());
    }

    @Test
    void aCaptainWhoHandsOverAfterAConcussionStillGrowsIntoTheJob() {
        FixtureSide home = oneDay.home();
        LeaguePlayer captain = home.xi().get(2);
        Player reserve = Players.named("Kent 12").batting(50, BattingHand.RIGHT).build();
        FixtureSetup captained = FixtureSetup.of(oneDay.fixture(),
                new FixtureSide(home.clubId(), home.name(), home.xi(), null, List.of(), captain.id()), oneDay.away(),
                PitchType.BALANCED, oneDay.seed());
        // Concussed before Kent bat, so the reserve bats in their place and someone else leads the side
        Team concussed = captained.home().team().withReplacement(Cricketer.player(captain), reserve);
        Innings kentBat = InningsFixtures.innings(concussed, essex, MatchType.FIFTY_OVER)
                .runs(200).wickets(10).overs(40).build();
        Match match = match(MatchType.FIFTY_OVER, kentBat, innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));

        FixtureResult result = simulator.resultOf(captained, match);
        assertEquals(List.of(captain.id()), result.performances().stream().filter(PlayerPerformance::captain)
                .map(PlayerPerformance::playerId).toList());

        // A season of such fixtures, then the winter
        Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        Stream.concat(home.xi().stream(), oneDay.away().xi().stream()).forEach(p -> everyone.put(p.id(), p));
        Map<Integer, PlayerCondition> conditions = Map.of();
        for (int i = 0; i < 24; i++) {
            conditions = AfterFixture.conditions(conditions, everyone, oneDay.fixture(), result);
        }
        assertEquals(24, conditions.get(captain.id()).captained());
        LeaguePlayer after = Development.winter(captain, 24, conditions.get(captain.id()).captained(), 3, true,
                Coaching.STANDARD, new Random(1));
        assertEquals(new CaptaincyAttributes(54, 54), Cricketer.player(after).captaincy());
    }

    @Test
    void anInningsWhoseOpenerWasReplacedIsStillItsClubs() {
        FixtureSide home = oneDay.home();
        Player reserve = Players.named("Kent 12").batting(50, BattingHand.RIGHT).build();
        Team replaced = FixtureSetup.of(oneDay.fixture(), home, oneDay.away(), PitchType.BALANCED, oneDay.seed())
                .home().team().withReplacement(Cricketer.player(home.xi().getFirst()), reserve);
        Innings kentBat = InningsFixtures.innings(replaced, essex, MatchType.FIFTY_OVER)
                .runs(200).wickets(10).overs(40).build();
        Match match = match(MatchType.FIFTY_OVER, kentBat, innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));

        assertEquals(home.clubId(), Scoring.innings(match, home, oneDay.away()).getFirst().clubId());
    }

    @Test
    void battersWhoChangeEndsEveryBallEachKeepTheirOwnFigures() {
        Player first = kent.players().get(0);
        Player second = kent.players().get(1);
        Player third = kent.players().get(2);
        Player bowler = essex.players().get(10);
        // The strike changes with every single, the second ball names nobody at the other end, and a wicket brings
        // in a third batter who is only ever seen backing up
        ImmutableList<BallResult> balls = ImmutableList.of(
                new BallResult(1, false, first, null).withNonStriker(second),
                new BallResult(1, false, second, null),
                new BallResult(4, false, first, null).withNonStriker(second),
                new BallResult(3, false, first, null).withNonStriker(second),
                new BallResult(0, true, second, WicketType.BOWLED).withNonStriker(first),
                new BallResult(1, false, first, null).withNonStriker(third));
        Innings innings = new Innings(essex, kent, _ -> false, MatchType.FIFTY_OVER);
        innings.addOver(new Over(bowler, balls, third, first));
        Match match = match(MatchType.FIFTY_OVER, innings);

        List<PlayerPerformance> batting = Scoring.performances(match, oneDay.home());
        assertEquals(List.of(9, 1, 0),
                batting.stream().limit(3).map(CricketFigures::of).map(CricketFigures::runs).toList());
        assertEquals(List.of(4, 2, 0),
                batting.stream().limit(3).map(CricketFigures::of).map(CricketFigures::ballsFaced).toList());
        assertEquals(List.of(1, 1, 1, 0),
                batting.stream().limit(4).map(CricketFigures::of).map(CricketFigures::innings).toList());
        assertEquals(List.of(0, 1, 0),
                batting.stream().limit(3).map(CricketFigures::of).map(CricketFigures::dismissals).toList());
        CricketFigures bowling = CricketFigures.of(Scoring.performances(match, oneDay.away()).get(10));
        assertEquals(List.of(6, 10, 1, 10), List.of(bowling.ballsBowled(), bowling.runsConceded(), bowling.wickets(),
                bowling.bestRuns()));
        InningsScore card = Scoring.innings(match, oneDay.home(), oneDay.away()).getFirst();
        assertEquals(List.of(first.name(), second.name(), third.name()),
                card.batters().stream().map(InningsScore.Batting::name).toList());
        assertEquals(List.of(9, 1, 0), card.batters().stream().map(InningsScore.Batting::runs).toList());
    }

    @Test
    void bothSidesCountedTogetherHaveTheFiguresEachHasCountedAlone() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40),
                innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));
        List<PlayerPerformance> apart = new ArrayList<>(Scoring.performances(match, oneDay.home()));
        apart.addAll(Scoring.performances(match, oneDay.away()));

        assertEquals(apart, Scoring.performances(match, oneDay.home(), oneDay.away()));
    }

    @Test
    void sidesWithPlayersOfOneNameAreCountedApart() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40));
        List<PlayerPerformance> twice = new ArrayList<>(Scoring.performances(match, oneDay.home()));
        twice.addAll(Scoring.performances(match, oneDay.home()));

        // The same eleven names on both sides, as near as a fixture could come to it
        assertEquals(twice, Scoring.performances(match, oneDay.home(), oneDay.home()));
    }

    @Test
    void theBestFiguresKeepTheRunsConcededWithThem() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40),
                innings(essex, MatchType.FIFTY_OVER, 150, 3, 50));

        for (PlayerPerformance performance : simulator.resultOf(oneDay, match).performances()) {
            CricketFigures bowler = CricketFigures.of(performance);
            // Each side bowls once, so a bowler's best figures are all they conceded
            assertEquals(bowler.wickets() == 0 ? null : bowler.runsConceded(), bowler.bestRuns());
        }
    }

    @Test
    void aChaseWonSaysHowManyBallsWereLeftAndKeepsEachInnings() {
        Innings second = innings(essex, MatchType.FIFTY_OVER, 201, 3, 45);
        // The fixture ends an innings that isn't all out after its overs, as if they were all it had
        second.setMaxOvers(50);
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40), second);

        FixtureResult result = simulator.resultOf(oneDay, match);

        assertEquals("Essex won by 7 wickets (with 30 balls remaining)", result.summary());
        assertEquals(2, ScoreSummary.of(result).innings().size());
        InningsScore chase = ScoreSummary.of(result).innings().get(1);
        assertEquals(oneDay.away().clubId(), chase.clubId());
        assertEquals(201, chase.runs());
        assertEquals(3, chase.wickets());
        assertEquals(270, chase.balls());
        Set<Integer> essexIds = oneDay.away().xi().stream().map(LeaguePlayer::id).collect(Collectors.toSet());
        assertTrue(chase.batters().stream().allMatch(b -> essexIds.contains(b.playerId())));
        assertTrue(chase.bowlers().stream().noneMatch(b -> essexIds.contains(b.playerId())));
        assertEquals(oneDay.home().clubId(), ScoreSummary.of(result).innings().getFirst().clubId());
    }

    @Test
    void aDrawnFourDayMatchCountsTheDaysPlayed() {
        FixtureSetup fourDay = LeagueFixtures.setup(1, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);
        MatchType type = MatchType.FOUR_DAY;
        Match match = match(type, innings(essex, type, 400, 10, 150), innings(kent, type, 450, 10, 150),
                innings(essex, type, 100, 2, 80));

        FixtureResult result = simulator.resultOf(fourDay, match);

        assertEquals(Outcome.DRAW, Outcome.of(fourDay.fixture(), result));
        assertEquals("Match drawn", result.summary());
        assertEquals(4, result.daysPlayed());
        assertEquals(500, ScoreSummary.of(result).away().runs());
    }

    @Test
    void aTiedCupTieGoesToASuperOver() {
        FixtureSetup cup = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 1);
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 180, 4, 50),
                innings(essex, MatchType.FIFTY_OVER, 180, 6, 50));

        FixtureResult result = simulator.resultOf(cup, match);

        assertTrue(result.classification().decided());
        assertTrue(result.summary().startsWith("Match tied: "), result.summary());
        assertEquals(180, ScoreSummary.of(result).home().runs());
        assertEquals(result, simulator.resultOf(cup, match));
    }

    /**
     * @return a super over of the tie with these runs for the side batting first, Essex, and Kent
     */
    private Match superOver(SuperOvers superOvers, int essexRuns, int kentRuns) {
        Match superOver = superOvers.next(20 + superOvers.played().size());
        Team first = superOver.nextBattingTeam();
        Team second = superOver.opponentOf(first);
        return superOver.withInnings(innings(first, MatchType.SUPER_OVER, first.equals(essex) ? essexRuns : kentRuns, 0, 1))
                .withInnings(innings(second, MatchType.SUPER_OVER, second.equals(essex) ? essexRuns : kentRuns, 0, 1));
    }

    private Match tiedCupMatch() {
        return match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 180, 4, 50),
                innings(essex, MatchType.FIFTY_OVER, 180, 6, 50))
                .withTieBreak(new TieBreak(TieBreak.Rule.MUST_BE_SETTLED, null));
    }

    @Test
    void aSuperOverTheUserPlayedSettlesTheCupTieAndCountsForNothingElse() {
        FixtureSetup cup = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 1);
        Match tied = tiedCupMatch();
        for (boolean kentWin : new boolean[]{true, false}) {
            Match played = superOver(new SuperOvers(tied, List.of()), 9, kentWin ? 10 : 8);

            FixtureResult result = simulator.playedOf(cup, new SuperOvers(tied, List.of(played))).result();

            assertEquals(kentWin ? Outcome.HOME_WIN : Outcome.AWAY_WIN, Outcome.of(cup.fixture(), result));
            assertEquals("Match tied: " + (kentWin ? "Kent" : "Essex") + " won the super over", result.summary());
            FixtureResult simulated = simulator.resultOf(cup, tied);
            assertEquals(simulated.performances(), result.performances());
            assertEquals(ScoreSummary.of(simulated), ScoreSummary.of(result));
        }
    }

    @Test
    void aCupTieWhoseSuperOversWereAllTiedGoesToABowlOut() {
        FixtureSetup cup = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 1);
        SuperOvers superOvers = new SuperOvers(tiedCupMatch(), List.of());
        for (int i = 0; i < SuperOvers.MOST; i++) {
            List<Match> played = new ArrayList<>(superOvers.played());
            played.add(superOver(superOvers, 7, 7));
            superOvers = new SuperOvers(superOvers.match(), played);
        }

        String summary = simulator.playedOf(cup, superOvers).result().summary();

        assertTrue(summary.matches("Match tied: (Kent|Essex) won the bowl-out \\d+-\\d+"), summary);
    }

    @Test
    void aTiedLeagueMatchStaysTied() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 180, 4, 50),
                innings(essex, MatchType.FIFTY_OVER, 180, 6, 50));

        assertEquals(Outcome.TIE, Outcome.of(oneDay.fixture(), simulator.resultOf(oneDay, match)));
    }

    @Test
    void anUnfinishedMatchHasNoResultYet() {
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 180, 4, 50));

        assertThrows(IllegalArgumentException.class, () -> simulator.resultOf(oneDay, match));
    }

    @Test
    void theMatchMustBeBetweenTheFixturesSides() {
        FixtureSide surrey = LeagueFixtures.side(LeagueFixtures.ESSEX, "Surrey");
        FixtureSetup other = new FixtureSetup(oneDay.fixture(), oneDay.home(), surrey, PitchType.BALANCED, 1,
                Influences.ALL, java.util.Map.of(), Injuries.OFF, MatchGround.NEUTRAL,
                org.merrihurst.subtletungsten.engine.Groundkeeping.STANDARD);
        Match match = match(MatchType.FIFTY_OVER, innings(kent, MatchType.FIFTY_OVER, 200, 10, 40),
                innings(essex, MatchType.FIFTY_OVER, 150, 10, 50));

        assertThrows(IllegalArgumentException.class, () -> simulator.resultOf(other, match));
    }

    @Test
    void aRevisedTargetCountsForNetRunRate() {
        Innings second = InningsFixtures.innings(essex, kent, MatchType.FIFTY_OVER).runs(150).overs(30).build();
        second.setRunsToWin(150);

        SideScore first = Scoring.score(match(MatchType.FIFTY_OVER,
                innings(kent, MatchType.FIFTY_OVER, 200, 5, 50), second), kent);

        assertEquals(200, first.runs());
        // 149, one short of the target, off the chase's 30 overs
        assertEquals(Math.round(200 * 180 / 149f), first.netRunRateBalls());
    }

    @Test
    void anUnrevisedChaseLeavesNetRunRateAsItWas() {
        Innings second = InningsFixtures.innings(essex, kent, MatchType.FIFTY_OVER).runs(150).overs(50).build();
        second.setRunsToWin(201);

        SideScore first = Scoring.score(match(MatchType.FIFTY_OVER,
                innings(kent, MatchType.FIFTY_OVER, 200, 5, 50), second), kent);

        assertEquals(300, first.netRunRateBalls());
    }

    @Test
    void aTieWithNoPlayingASuperOverGoesToABowlOut() {
        for (int seed = 0; seed < 20; seed++) {
            TieBreaker.Won won = new TieBreaker(new SplittableRandom(seed), Set.of(), Weather.NEUTRAL)
                    .settle(kent, essex, false);

            assertTrue(won.how().matches("won the bowl-out \\d+-\\d+"), won.how());
        }
    }

    @Test
    void aSuperOverIsPlayedInTheDewOfTheMatchBeforeIt() {
        Weather dew = new Weather(Weather.Sky.CLOUDY, true);
        int dry = 0;
        int wet = 0;
        for (int seed = 0; seed < 300; seed++) {
            dry += new TieBreaker(new SplittableRandom(seed), Set.of(), Weather.NEUTRAL).superOver(kent, essex, null);
            wet += new TieBreaker(new SplittableRandom(seed), Set.of(), dew).superOver(kent, essex, null);
        }
        assertTrue(wet > dry, "the wet ball is harder to bowl with: " + wet + " against " + dry);
    }

    @Test
    void aSideMayBeKeptForByAChosenPlayer() {
        FixtureSide side = new FixtureSide(1, "Kent", oneDay.home().xi(), 106);

        assertEquals("Kent 7", side.team().wicketkeeper().name());
        assertThrows(IllegalArgumentException.class, () -> new FixtureSide(1, "Kent", side.xi(), 100));
        assertThrows(IllegalArgumentException.class,
                () -> new FixtureSide(1, "Kent", side.xi().subList(0, 10), null));
    }

    @Test
    void aSetupMustMatchItsFixture() {
        assertThrows(IllegalArgumentException.class, () -> FixtureSetup.of(oneDay.fixture(), oneDay.away(),
                oneDay.home(), PitchType.BALANCED, 1));
        FixtureSide namesakes = new FixtureSide(LeagueFixtures.ESSEX, "Essex", oneDay.home().xi(), null);
        assertThrows(IllegalArgumentException.class, () -> FixtureSetup.of(oneDay.fixture(), oneDay.home(),
                namesakes, PitchType.BALANCED, 1));
    }
}
