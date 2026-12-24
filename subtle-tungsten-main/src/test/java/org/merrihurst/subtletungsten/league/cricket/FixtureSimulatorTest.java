package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.engine.ForfeitureRule;
import org.merrihurst.career.event.PlayedFixture;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.career.squad.Temperament;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Classification;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class FixtureSimulatorTest {

    /** Every over that anyone bowls injures them, until a side has the fewest bowlers it may be left with. */
    private static final Injuries CERTAIN = Injuries.withOverRiskTimes(1e9);

    /** How many times the usual risk, and how many matches, the quick test of tiredness's effect on injury uses. */
    private static final double PROBE_RISK = 10;
    private static final int PROBE_MATCHES = 10;

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());

    private static FixtureSetup t20(long id) {
        return LeagueFixtures.setup(id, CricketFormats.T20, PitchType.BALANCED, 0);
    }

    /**
     * @return the first fixture, by id, that plays out as wanted
     */
    private FixtureSimulator.Simulation first(CompetitionFormat format, int cupRound,
                                              Predicate<FixtureSimulator.Simulation> wanted) {
        return LongStream.range(0, 3000)
                .mapToObj(id -> simulator.simulate(LeagueFixtures.setup(id, format, PitchType.BALANCED, cupRound)))
                .filter(wanted)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aFixtureBetweenWomensSidesIsAWomensMatch() {
        FixtureSetup men = t20(5);
        Fixture f = men.fixture();
        int home = ClubIds.sideOf(Sides.home(f), Category.WOMEN);
        int away = ClubIds.sideOf(Sides.away(f), Category.WOMEN);
        FixtureSetup women = FixtureSetup.of(new Fixture(f.id(), f.season(), f.week(), f.format(),
                        CountyPyramid.WOMEN_PREMIER, 0, home, away, false),
                new FixtureSide(home, "Kent Women", men.home().xi(), men.home().wicketkeeperId()),
                new FixtureSide(away, "Essex Women", men.away().xi(), men.away().wicketkeeperId()), PitchType.BALANCED,
                men.seed());

        assertEquals(Category.MEN, simulator.simulate(men).match().category());
        assertEquals(Category.WOMEN, simulator.simulate(women).match().category());
    }

    @Test
    void fixturesPlayedInParallelComeOutAsTheyDoOneByOne() {
        List<FixtureSetup> setups = CricketFormats.ALL.stream()
                .flatMap(format -> LongStream.range(0, 4)
                        .mapToObj(id -> LeagueFixtures.setup(id, format, PitchType.GREEN_SEAMER, 0)))
                .toList();

        List<PlayedFixture> together = simulator.playAll(setups);

        assertEquals(setups.stream().map(simulator::play).toList(), together);
    }

    @Test
    void theMatchIsAtTheSetupsGroundAndOnlyAHomeSideChangesHowItPlays() {
        FixtureSetup neutral = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 0);
        MatchGround home = new MatchGround("Kent's ground", Boundary.REFERENCE, OptionalLong.of(LeagueFixtures.KENT));
        MatchGround neitherSides = new MatchGround("Lord's", Boundary.REFERENCE, OptionalLong.empty());

        FixtureSimulator.Simulation atHome = simulator.simulate(neutral.withGround(home));
        FixtureSimulator.Simulation atNeutral = simulator.simulate(neutral);
        FixtureSimulator.Simulation elsewhere = simulator.simulate(neutral.withGround(neitherSides));

        assertEquals(home, atHome.match().ground());
        assertEquals(MatchGround.NEUTRAL, atNeutral.match().ground());
        assertEquals(atNeutral.played(), elsewhere.played(), "a ground that's neither side's plays as before");
        assertNotEquals(atNeutral.played(), atHome.played(), "the home side knows its ground");
    }

    @Test
    void aDerbysNervesChangeHowItPlaysAndNoneChangeNothing() {
        FixtureSetup setup = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 0);
        Map<Integer, Double> nervous = new HashMap<>();
        Stream.concat(setup.home().xi().stream(), setup.away().xi().stream())
                .forEach(p -> nervous.put(p.id(), Temperament.MOST_NERVES));

        FixtureSimulator.Simulation calm = simulator.simulate(setup);
        assertEquals(calm.played(), simulator.simulate(setup.withNerves(Map.of())).played());
        assertNotEquals(calm.match().inningses().toString(),
                simulator.simulate(setup.withNerves(nervous)).match().inningses().toString());
        // The user plays it with the same nerves
        LeaguePlayer first = setup.home().xi().getFirst();
        assertEquals(Temperament.MOST_NERVES,
                FixtureSimulator.fitnessOf(setup.withNerves(nervous)).nerves().get(first.name()));
        assertTrue(FixtureSimulator.fitnessOf(setup).nerves().isEmpty());
    }

    @Test
    void confidenceFromEarlierMatchesChangesHowItPlaysAndNoneChangesNothing() {
        FixtureSetup setup = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 0);
        Map<Integer, Double> confidence = new HashMap<>();
        setup.home().xi().forEach(p -> confidence.put(p.id(), 0.8));
        setup.away().xi().forEach(p -> confidence.put(p.id(), 0.0));

        FixtureSimulator.Simulation usual = simulator.simulate(setup);
        assertEquals(usual.played(), simulator.simulate(setup.withConfidence(Map.of())).played());
        assertNotEquals(usual.match().inningses().toString(),
                simulator.simulate(setup.withConfidence(confidence)).match().inningses().toString());
        // The user plays it with the same confidence, and nobody is listed who brings none
        LeaguePlayer first = setup.home().xi().getFirst();
        Map<String, Double> brought = FixtureSimulator.fitnessOf(setup.withConfidence(confidence)).confidence();
        assertEquals(0.8, brought.get(first.name()));
        assertEquals(11, brought.size());
        assertTrue(FixtureSimulator.fitnessOf(setup).confidence().isEmpty());
    }

    @Test
    void aShortRopeChangesHowItPlaysThoughItsNeitherSides() {
        FixtureSetup neutral = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 0);
        MatchGround small = new MatchGround("The Rec", Boundary.round(62), OptionalLong.empty());

        FixtureSimulator.Simulation atSmall = simulator.simulate(neutral.withGround(small));
        FixtureSimulator.Simulation atNeutral = simulator.simulate(neutral);

        assertEquals(small, atSmall.match().ground());
        assertNotEquals(atNeutral.match().inningses().toString(), atSmall.match().inningses().toString());
    }

    @Test
    void aFixturesGroundIsTheHomeClubsOrNeitherSides() {
        FixtureSetup setup = LeagueFixtures.setup(1, CricketFormats.ONE_DAY, PitchType.BALANCED, 0);
        MatchGround visitors = new MatchGround("Essex's ground", Boundary.round(70),
                OptionalLong.of(LeagueFixtures.ESSEX));

        assertThrows(IllegalArgumentException.class, () -> setup.withGround(visitors));
        assertDoesNotThrow(() -> setup.withGround(new MatchGround("Headquarters", Boundary.round(75),
                OptionalLong.empty())));
    }

    @Test
    void eachFixtureOfACareerHasItsOwnSeed() {
        assertEquals(1000, LongStream.range(0, 1000)
                .mapToObj(id -> FixtureSimulator.seedFor(5, id)).distinct().count());
        assertNotEquals(FixtureSimulator.seedFor(5, 1), FixtureSimulator.seedFor(6, 1));
    }

    @Test
    void thePerformancesAddUpToTheScores() {
        FixtureSetup setup = LeagueFixtures.setup(3, CricketFormats.FOUR_DAY, PitchType.ROAD, 0);

        FixtureSimulator.Simulation simulation = simulator.simulate(setup);
        FixtureResult result = simulation.played().result();

        assertEquals(22, result.performances().size());
        for (int clubId : new int[]{LeagueFixtures.KENT, LeagueFixtures.ESSEX}) {
            List<PlayerPerformance> side = performances(result, p -> p.clubId() == clubId);
            List<PlayerPerformance> others = performances(result, p -> p.clubId() != clubId);
            var score = clubId == LeagueFixtures.KENT ? ScoreSummary.of(result).home() : ScoreSummary.of(result).away();
            int extras = simulation.match().inningses().stream()
                    .filter(i -> i.getBattingTeam().id() == clubId)
                    .flatMap(i -> i.getOvers().stream())
                    .flatMap(o -> o.ballResults().stream())
                    .mapToInt(b -> b.extraRuns())
                    .sum();
            assertEquals(score.runs(),
                    side.stream().map(CricketFigures::of).mapToInt(CricketFigures::runs).sum() + extras);
            assertEquals(score.wickets(),
                    side.stream().map(CricketFigures::of).mapToInt(CricketFigures::dismissals).sum());
            assertTrue(others.stream().map(CricketFigures::of).mapToInt(CricketFigures::wickets).sum()
                    <= score.wickets());
            assertTrue(side.stream().map(CricketFigures::of).allMatch(p -> p.highScore() <= p.runs() && p.innings() <= 2
                    && p.dismissals() <= p.innings() && p.bestWickets() <= p.wickets()));
        }
        assertTrue(result.daysPlayed() >= 1 && result.daysPlayed() <= 4);
    }

    @Test
    void eitherSideOfAFixtureCanDeclare() {
        // The computer's captain declares for both sides, whichever the match calls its player team, as a captain who
        // never declared would leave one side batting on in every fixture
        for (int clubId : new int[]{LeagueFixtures.KENT, LeagueFixtures.ESSEX}) {
            FixtureSimulator.Simulation declared = first(CricketFormats.FOUR_DAY, 0,
                    s -> s.match().inningses().stream()
                            .anyMatch(i -> i.isDeclared() && i.getBattingTeam().id() == clubId));
            assertNotNull(declared, "club " + clubId);
        }
    }

    @Test
    void eachInningsIsKeptWithItsBestBattingAndBowling() {
        FixtureSetup setup = LeagueFixtures.setup(3, CricketFormats.FOUR_DAY, PitchType.ROAD, 0);

        FixtureSimulator.Simulation simulation = simulator.simulate(setup);
        FixtureResult result = simulation.played().result();

        List<Innings> played = simulation.match().inningses();
        assertEquals(played.size(), ScoreSummary.of(result).innings().size());
        Map<String, Integer> ids = Stream.concat(setup.home().xi().stream(), setup.away().xi().stream())
                .collect(Collectors.toMap(p -> p.name(), LeaguePlayer::id));
        for (int i = 0; i < played.size(); i++) {
            Innings innings = played.get(i);
            InningsScore kept = ScoreSummary.of(result).innings().get(i);
            assertEquals(innings.getBattingTeam().id(), kept.clubId());
            assertEquals(innings.getRuns(), kept.runs());
            assertEquals(innings.getWickets(), kept.wickets());
            assertEquals(innings.isDeclared(), kept.declared());
            assertEquals(innings.getOvers().stream().mapToInt(Over::legalBalls).sum(), kept.balls());
            assertTrue(kept.batters().size() <= Scoring.CARD_BATTERS && !kept.batters().isEmpty());
            assertTrue(kept.bowlers().size() <= Scoring.CARD_BOWLERS && !kept.bowlers().isEmpty());
            for (int b = 1; b < kept.batters().size(); b++) {
                assertTrue(kept.batters().get(b - 1).runs() >= kept.batters().get(b).runs(), "best first");
            }
            for (int b = 1; b < kept.bowlers().size(); b++) {
                assertTrue(kept.bowlers().get(b - 1).wickets() >= kept.bowlers().get(b).wickets(), "best first");
            }
            kept.batters().forEach(b -> assertEquals(ids.get(b.name()), b.playerId(), b.name()));
            kept.bowlers().forEach(b -> assertEquals(ids.get(b.name()), b.playerId(), b.name()));
            assertTrue(kept.batters().stream().filter(InningsScore.Batting::notOut).count() <= 2,
                    "at most the two still in");
        }
        FixtureResult slim = result.slim();
        assertTrue(slim.performances().isEmpty());
        List<InningsScore> full = ScoreSummary.of(result).innings();
        List<InningsScore> totals = ScoreSummary.of(slim).innings();
        assertEquals(full.size(), totals.size());
        assertTrue(totals.stream().allMatch(i -> i.batters().isEmpty() && i.bowlers().isEmpty()));
        assertEquals(full.getFirst().runs(), totals.getFirst().runs());
    }

    private static List<PlayerPerformance> performances(FixtureResult result, Predicate<PlayerPerformance> wanted) {
        return result.performances().stream().filter(wanted).toList();
    }

    @Test
    void theHomeSideBatsFirstWithoutAToss() {
        FixtureSimulator.Simulation simulation = simulator.simulate(t20(1).withInfluences(Influences.NONE));

        assertNull(simulation.match().toss());
        assertEquals(LeagueFixtures.KENT, simulation.match().inningses().getFirst().getBattingTeam().id());
    }

    @Test
    void theTossDecidesWhoBatsFirst() {
        Set<Long> battedFirst = LongStream.range(0, 20)
                .mapToObj(id -> simulator.simulate(t20(id)).match())
                .filter(match -> !match.inningses().isEmpty())
                .map(match -> {
                    assertEquals(match.toss().battingFirst(), match.inningses().getFirst().getBattingTeam());
                    return match.toss().battingFirst().id();
                })
                .collect(Collectors.toSet());

        assertEquals(2, battedFirst.size());
    }

    @Test
    void aSideFarEnoughAheadMakesTheOtherFollowOn() {
        FixtureSide essex = LeagueFixtures.side(LeagueFixtures.ESSEX, "Essex");
        List<LeaguePlayer> rabbits = essex.xi().stream().map(p -> new LeaguePlayer(p.id(),
                new Cricketer(Players.named(p.name()).batting(1, BattingHand.RIGHT)
                        .bowling(1, BowlingArm.RIGHT, Cricketer.player(p).bowlingAttributes().style())
                        .keeper(Cricketer.player(p).wicketkeeper()).build()),
                p.age(), p.nationality(), p.overseas(), p.potential())).toList();
        FixtureSetup base = LeagueFixtures.setup(1, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);
        FixtureSetup setup = new FixtureSetup(base.fixture(), base.home(),
                new FixtureSide(LeagueFixtures.ESSEX, "Essex", rabbits, null), PitchType.BALANCED, base.seed(),
                new Influences(false, false, false, true), Map.of(), Injuries.OFF, MatchGround.NEUTRAL,
                Groundkeeping.STANDARD);

        List<Innings> followedOn = simulator.simulate(setup).match().inningses();
        List<Innings> inTurn = simulator.simulate(setup.withInfluences(Influences.NONE)).match().inningses();

        assertEquals(followedOn.get(1).getBattingTeam(), followedOn.get(2).getBattingTeam());
        assertNotEquals(inTurn.get(1).getBattingTeam(), inTurn.get(2).getBattingTeam());
        assertTrue(simulator.play(setup).result().summary().startsWith("Kent won by"));
    }

    @Test
    void anInjuredPlayerBowlsNoMore() {
        FixtureSetup setup = t20(4).withInfluences(Influences.NONE).withInjuries(CERTAIN);

        PlayedFixture played = simulator.play(setup);

        // Four a side, which leaves each the fewest fit bowlers it can be left with
        assertEquals(8, played.injured().size());
        assertTrue(played.result().performances().stream()
                .filter(p -> played.injured().contains(p.playerId()))
                .map(CricketFigures::of).allMatch(p -> p.ballsBowled() > 0 && p.ballsBowled() <= 6));
    }

    @Test
    void anInjuryLastsThroughTheMatch() {
        FixtureSetup setup = LeagueFixtures.setup(2, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);
        // Essex's strike bowler, who is sure to break down in his first over
        int id = LeagueFixtures.ESSEX * 100 + 9;

        FixtureSimulator.Simulation simulation = simulator.simulate(setup.withInjuries(CERTAIN));

        assertTrue(simulation.played().injured().contains(id));
        assertEquals(1, simulation.match().inningses().stream()
                .flatMap(i -> i.getOvers().stream())
                .map(Over::bowler)
                .filter(bowler -> bowler.name().equals("Essex 10"))
                .count());
    }

    @Test
    void injuriesThatDontHappenChangeNothing() {
        FixtureSetup setup = t20(5);

        assertEquals(simulator.play(setup), simulator.play(setup.withInjuries(Injuries.withOverRiskTimes(0))));
        assertEquals(simulator.play(setup), simulator.play(setup.withInjuries(Injuries.OFF)));
    }

    @Test
    void tiredBowlersAreHurtMoreOftenInAFixture() {
        // The risk is raised so that a handful of matches is enough to tell tired from fresh. The slow test below
        // checks that the real risk is rare.
        Injuries likely = Injuries.withOverRiskTimes(PROBE_RISK);
        FixtureSetup setup = LeagueFixtures.setup(7, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);

        long usual = injuredIn(setup, likely, Map.of(), PROBE_MATCHES);
        long tired = injuredIn(setup, likely, tiredBowlers(), PROBE_MATCHES);

        assertTrue(usual > 0, usual + " hurt in " + PROBE_MATCHES + " four-day matches");
        assertTrue(tired > usual, tired + " hurt when tired, " + usual + " when fresh");
    }

    @Test
    @Slow
    void injuriesAreRareButHappenAndTheOlderAndTiredAreHurtMore() {
        FixtureSetup setup = LeagueFixtures.setup(7, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);
        long usual = LongStream.range(0, 100)
                .filter(i -> !simulator.play(withSeed(setup, (int) i).withInjuries(Injuries.ON)).injured().isEmpty())
                .count();
        long tired = LongStream.range(0, 100)
                .filter(i -> !simulator.play(withSeed(setup, (int) i).withInjuries(Injuries.ON)
                        .withTiredness(tiredBowlers())).injured().isEmpty())
                .count();

        // Rare: the per-over chance is a fraction of a percent, so well under a half of matches see an injury
        assertTrue(usual > 0 && usual < 60, usual + " of 100 four-day matches with an injury");
        assertTrue(tired > usual, tired + " when tired, " + usual + " when fresh");
    }

    /**
     * @return how many players, all told, the first {@code matches} seeds of the fixture injure
     */
    private long injuredIn(FixtureSetup setup, Injuries injuries, Map<Integer, Double> tiredness, int matches) {
        return LongStream.range(0, matches)
                .map(i -> simulator.play(withSeed(setup, (int) i).withInjuries(injuries).withTiredness(tiredness))
                        .injured().size())
                .sum();
    }

    /**
     * @return the setup, with each side given two reserves, the second sharing a name with one of the other side
     */
    private static FixtureSetup withReserves(FixtureSetup setup) {
        FixtureSide home = setup.home();
        FixtureSide away = setup.away();
        List<LeaguePlayer> homeReserves = List.of(
                new LeaguePlayer(home.clubId() * 100 + 20,
                        new Cricketer(Players.named("Kent 12").batting(80).bowling(10).build()),
                        25, "English", false, 90),
                new LeaguePlayer(home.clubId() * 100 + 21, new Cricketer(Players.named("Essex 1").build()), 25,
                        "English", false,
                        90));
        List<LeaguePlayer> awayReserves = List.of(new LeaguePlayer(away.clubId() * 100 + 20,
                new Cricketer(Players.named("Essex 12").batting(80).bowling(10).build()), 25, "English", false, 90));
        return new FixtureSetup(setup.fixture(),
                new FixtureSide(home.clubId(), home.name(), home.xi(), home.wicketkeeperId(), homeReserves),
                new FixtureSide(away.clubId(), away.name(), away.xi(), away.wicketkeeperId(), awayReserves),
                setup.pitchLeaning(), setup.seed(), setup.influences(), setup.tiredness(), setup.injuries(),
                setup.ground(), setup.groundkeeping());
    }

    @Test
    void battersRetireHurtAndThoseWhoCantComeBackAreInjured() {
        FixtureSetup setup = withReserves(LeagueFixtures.setup(3, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0))
                .withInjuries(Injuries.withKnockRiskTimes(60));

        FixtureSimulator.Simulation simulation = simulator.simulate(setup);

        List<BallResult> retirements = simulation.match().inningses().stream()
                .flatMap(i -> i.getOvers().stream()).flatMap(o -> o.ballResults().stream())
                .filter(b -> b.retired() != null).toList();
        assertFalse(retirements.isEmpty());
        Set<String> injured = Stream.concat(setup.home().xi().stream(), setup.away().xi().stream())
                .filter(p -> simulation.played().injured().contains(p.id()))
                .map(p -> p.name()).collect(Collectors.toSet());
        // A knocked batter may be hurt in other ways too, so only those who couldn't come back are sure to be injured
        List<BallResult> serious = retirements.stream().filter(b -> !b.retired().injury().resumes()).toList();
        assertFalse(serious.isEmpty());
        serious.forEach(ball -> assertTrue(injured.contains(ball.batter().name()), ball.batter().name()));
        // The same again, as the knocks draw from the fixture's own generator
        assertEquals(simulation.played(), simulator.simulate(setup).played());
    }

    @Test
    @Slow
    void aBatterRetiresHurtOnlyEveryFewFourDayMatches() {
        FixtureSetup setup = LeagueFixtures.setup(7, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);
        int matches = 40;
        long retirements = LongStream.range(0, matches)
                .map(i -> simulator.simulate(withSeed(setup, (int) i).withInjuries(Injuries.ON)).match().inningses()
                        .stream().flatMap(innings -> innings.getOvers().stream())
                        .flatMap(over -> over.ballResults().stream())
                        .filter(ball -> ball.retired() != null).count())
                .sum();

        // About one in eight four-day matches, as Knocks.CAREER_RISK means, so between 1 and 15 in 40
        assertTrue(retirements >= 1 && retirements <= 15, retirements + " retirements in " + matches + " matches");
    }

    @Test
    void aSidesReservesLeaveOutAnyoneNamedLikeAPlayer() {
        Reserves reserves = FixtureSimulator.reservesOf(withReserves(
                LeagueFixtures.setup(3, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0)));

        assertEquals(List.of("Kent 12"), reserves.sides().get((long) LeagueFixtures.KENT).stream()
                .map(Player::name).toList());
        assertEquals(List.of("Essex 12"), reserves.sides().get((long) LeagueFixtures.ESSEX).stream()
                .map(Player::name).toList());
    }

    @Test
    void theRiskOfAKnockIsOnlyScaledWithinReason() {
        assertEquals(0, Injuries.OFF.knockRisk());
        assertEquals(Knocks.CAREER_RISK, Injuries.ON.knockRisk());
        assertThrows(IllegalArgumentException.class, () -> Injuries.withKnockRiskTimes(-1));
        assertThrows(IllegalArgumentException.class, () -> Injuries.withKnockRiskTimes(1 / Knocks.CAREER_RISK));
    }

    private static FixtureSetup withSeed(FixtureSetup setup, int seed) {
        return new FixtureSetup(setup.fixture(), setup.home(), setup.away(), setup.pitchLeaning(), seed,
                setup.influences(), setup.tiredness(), setup.injuries(), setup.ground(), setup.groundkeeping());
    }

    private static Map<Integer, Double> tiredBowlers() {
        Map<Integer, Double> tired = new HashMap<>();
        for (int club : List.of(LeagueFixtures.KENT, LeagueFixtures.ESSEX)) {
            for (int i = 0; i < 11; i++) {
                tired.put(club * 100 + i, 120.0);
            }
        }
        return tired;
    }

    @Test
    void aTiredBowlerBowlsLess() {
        int id = LeagueFixtures.ESSEX * 100 + 9;
        FixtureSetup setup = LeagueFixtures.setup(6, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0)
                .withInfluences(Influences.NONE);

        long fresh = oversBy(simulator.simulate(setup), "Essex 10");
        long tired = oversBy(simulator.simulate(setup.withTiredness(Map.of(id, 60.0))), "Essex 10");

        assertTrue(tired < fresh, tired + " overs when tired, " + fresh + " when fresh");
    }

    private static long oversBy(FixtureSimulator.Simulation simulation, String name) {
        // The first innings Essex field in, before any rest has taken the tiredness away
        return simulation.match().inningses().stream()
                .filter(i -> i.getBowlingTeam().id() == LeagueFixtures.ESSEX)
                .findFirst().orElseThrow()
                .getOvers().stream()
                .filter(o -> o.bowler().name().equals(name))
                .count();
    }

    @Test
    void rainCanWashOutAMatch() {
        PlayedFixture washedOut = first(CricketFormats.T20, 0,
                s -> s.played().result().classification().status() == Classification.Status.NOT_STARTED).played();

        assertEquals(0, washedOut.result().daysPlayed());
        assertEquals("Match abandoned without a ball bowled", washedOut.result().summary());
    }

    @Test
    void rainCanLeaveAMatchWithoutAResult() {
        PlayedFixture noResult = first(CricketFormats.ONE_DAY, 0,
                s -> s.played().result().classification().status() == Classification.Status.UNFINISHED).played();

        assertEquals("No result", noResult.result().summary());
        assertEquals(1, noResult.result().daysPlayed());
    }

    @Test
    void rainCanReviseATarget() {
        Match match = first(CricketFormats.T20, 0,
                s -> s.played().result().summary().contains("(DLS method)")).match();

        assertTrue(match.isComplete());
        assertNotEquals(match.inningses().getFirst().getRuns() + 1, match.getLatestInnings().getRunsToWin());
    }

    @Test
    void aCupTieWashedOutIsPlayedAgain() {
        // The cup tie has the league fixture's weather, but the higher stakes change how it's played, so one cut
        // short in the league may yet finish in the cup, and the reserve day may be washed out too. The first played
        // on both days counts both
        FixtureSimulator.Simulation cup = LongStream.range(0, 3000)
                .mapToObj(id -> simulator.simulate(LeagueFixtures.setup(id, CricketFormats.ONE_DAY,
                        PitchType.BALANCED, 0)))
                .filter(s -> s.played().result().classification().status() == Classification.Status.UNFINISHED)
                .map(s -> LeagueFixtures.setup(s.match().id(), CricketFormats.ONE_DAY, PitchType.BALANCED, 1))
                .map(setup -> Map.entry(setup, simulator.simulate(setup)))
                .filter(e -> e.getValue().match().weather().equals(simulator.reserveDayWeatherOf(
                        MatchType.FIFTY_OVER, e.getKey().groundkeeping(), e.getKey().time(), e.getKey().seed()))
                        && e.getValue().match().inningses().stream().anyMatch(i -> !i.getOvers().isEmpty()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow();

        assertTrue(cup.played().result().classification().decided());
        assertEquals(2, cup.played().result().daysPlayed());
    }

    @Test
    void theGroundsPitchFollowsItsLeaning() {
        long dustbowls = LongStream.range(0, 20)
                .mapToObj(id -> simulator.simulate(LeagueFixtures.setup(id, CricketFormats.T20,
                        PitchType.DUSTBOWL, 0)).match().surface().type())
                .filter(PitchType.DUSTBOWL::equals)
                .count();

        assertTrue(dustbowls >= 8, "only " + dustbowls);
    }

    @Test
    void theReserveDaysWeatherAndCoinAreTheOnesASimulationDraws() {
        FixtureSimulator.Simulation league = first(CricketFormats.ONE_DAY, 0,
                s -> s.played().result().classification().status() == Classification.Status.NOT_STARTED);
        FixtureSetup cup = LeagueFixtures.setup(league.match().id(), CricketFormats.ONE_DAY, PitchType.BALANCED, 1);

        Match replayed = simulator.simulate(cup).match();

        assertEquals(replayed.weather(),
                simulator.reserveDayWeatherOf(MatchType.FIFTY_OVER, cup.groundkeeping(), cup.time(), cup.seed()));
        if (replayed.toss() != null) {
            assertEquals(replayed.toss().landed(), FixtureSimulator.reserveDayCoinOf(cup.seed()));
        }
    }

    @Test
    void aWashoutOnTheReserveDayIsStillSettled() {
        FixtureSimulator.Simulation league = first(CricketFormats.ONE_DAY, 0,
                s -> s.played().result().classification().status() == Classification.Status.NOT_STARTED);
        FixtureSetup cup = LeagueFixtures.setup(league.match().id(), CricketFormats.ONE_DAY, PitchType.BALANCED, 1);
        int hurt = cup.home().xi().getFirst().id();

        PlayedFixture played = simulator.playedOnReserveDay(cup, league.match(), 1, Set.of(hurt));

        assertTrue(played.result().classification().decided());
        assertEquals(1, played.result().daysPlayed());
        assertEquals(Set.of(hurt), played.injured());
    }

    @Test
    void everyWicketTheBowlerIsCreditedWithIsKeptForTheHeadToHead() {
        FixtureSetup setup = LeagueFixtures.setup(3, CricketFormats.FOUR_DAY, PitchType.ROAD, 0);

        FixtureResult result = simulator.simulate(setup).played().result();

        List<InningsScore.Dismissal> dismissals = ScoreSummary.of(result).innings().stream()
                .flatMap(i -> i.dismissals().stream()).toList();
        assertEquals(result.performances().stream().map(CricketFigures::of).mapToInt(CricketFigures::wickets).sum(),
                dismissals.size());
        result.performances().forEach(p -> assertEquals(CricketFigures.of(p).wickets(),
                dismissals.stream().filter(d -> d.bowlerId() == p.playerId()).count()));
    }

    @Test
    void theCaptainDecidesWhetherAFixturesFollowOnIsEnforced() {
        Set<Boolean> decided = new HashSet<>();
        for (long id = 0; id < 200 && decided.size() < 2; id++) {
            FixtureSetup setup = LeagueFixtures.setup(id, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0);
            Match match = simulator.simulate(setup).match();
            while (match.inningses().size() > 3) {
                match = match.beforeLatestInnings();
            }
            if (match.inningses().size() < 3 || !match.beforeLatestInnings().isFollowOnAvailable()) {
                continue;
            }
            boolean enforced = match.getLatestInnings().getBattingTeam()
                    .equals(match.inningses().get(1).getBattingTeam());
            assertEquals(new RulebookCaptain().followOn(match.beforeLatestInnings()
                    .withFitness(FixtureSimulator.fitnessOf(setup))).enforce(), enforced, "fixture " + id);
            decided.add(enforced);
        }
        assertEquals(Set.of(true, false), decided, "some are enforced and some aren't");
    }

    /**
     * Forfeits take a match that has lost most of its time, which hardly any does, so this one's rain always comes.
     */
    @Test
    void aSideForfeitsOnlyWhereItCouldNotEnforceTheFollowOn() {
        FixtureSimulator soaked = new FixtureSimulator(new RainForecast() {
            @Override
            public MatchWeather addTo(MatchWeather weather, MatchType type, TimeOfYear time, RandomGenerator random) {
                return weather.withStoppages(List.of(new Stoppage(Stoppage.Cause.RAIN, 110, 130)));
            }
        });
        int forfeited = 0;
        int followOns = 0;
        for (long id = 0; id < 400 && (forfeited == 0 || followOns == 0); id++) {
            Match match = soaked.simulate(LeagueFixtures.setup(id, CricketFormats.FOUR_DAY, PitchType.BALANCED, 0))
                    .match();
            for (; !match.inningses().isEmpty(); match = match.beforeLatestInnings()) {
                Match before = match.beforeLatestInnings();
                Innings innings = match.getLatestInnings();
                if (innings.isForfeited()) {
                    forfeited++;
                    assertFalse(before.isFollowOnAvailable(), "fixture " + id);
                    assertTrue(ForfeitureRule.shouldForfeit(before, innings.getBattingTeam()), "fixture " + id);
                    assertEquals(before.leadOf(innings.getBattingTeam()), match.leadOf(innings.getBattingTeam()));
                } else if (before.isFollowOnAvailable()) {
                    followOns++;
                }
            }
        }
        assertTrue(forfeited > 0, "some side forfeited");
        assertTrue(followOns > 0, "some side could have enforced the follow-on");
    }
}
