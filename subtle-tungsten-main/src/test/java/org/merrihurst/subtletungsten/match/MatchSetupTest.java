package org.merrihurst.subtletungsten.match;

import java.util.random.RandomGenerator;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.model.ground.MatchGround;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class MatchSetupTest extends MatchFixture {

    private static MatchService.RequestRefused.Reason refusedToStart(Runnable start) {
        return assertThrows(MatchService.RequestRefused.class, start::run).reason();
    }

    @Test
    void eachMatchDrawsItsPlayersForm() {
        Match match = setup.createMatch(client, you, them, MatchType.TEST);
        assertEquals(you.players(), match.playerTeam().players());
        assertEquals(them.players(), match.opposingTeam().players());
        assertTrue(match.playerTeam().players().stream().anyMatch(p -> p.form() != 0), "someone is in or out of form");
        assertTrue(match.opposingTeam().players().stream().anyMatch(p -> p.form() != 0), "someone is in or out of form");
        assertEquals(match, service.match(client, match.id()));
    }

    @Test
    void eachMatchDrawsItsWeather() {
        assertEquals(MatchType.TEST.getDays(), setup.createMatch(client, you, them, MatchType.TEST).weather().skies().size());
        UUID form = UUID.randomUUID();
        assertEquals(1, setup.createMatch(client, form, you, them, MatchType.TWENTY_OVER).weather().skies().size());
        Match changed = setup.createMatch(client, form, new Team(you.players().reversed(), you.name(), you.id()),
                them, MatchType.TEST);
        assertEquals(MatchType.TEST.getDays(), changed.weather().skies().size(),
                "a form resubmitted with another format draws the weather for it");
        assertEquals(changed.weather(), setup.createMatch(client, form, new Team(you.players().reversed(), you.name(),
                you.id()), them, MatchType.TEST).weather(), "the same fixture again keeps its weather");
    }

    @Test
    void aFormsMatchStartsInTheConditionsItShowed() {
        UUID form = UUID.randomUUID();
        MatchSetup.Conditions shown = setup.conditions(form, MatchType.FOUR_DAY);
        assertEquals(shown, setup.conditions(form, MatchType.FOUR_DAY), "showing the form again shows the same");

        Match match = setup.createMatch(client, form, you, them, MatchType.FOUR_DAY);

        assertEquals(shown.weather(), match.weather());
        assertEquals(shown.surface(), match.surface());
    }

    private static final Venue ROAD_GROUND = new Venue(new MatchGround("Fenside",
            org.merrihurst.subtletungsten.model.ground.Boundary.round(66), java.util.OptionalLong.empty()),
            org.merrihurst.subtletungsten.model.pitch.PitchType.ROAD);

    @Test
    void aFormAtTheNeutralGroundShowsWhatItShowedBeforeGroundsCouldBeChosen() {
        UUID form = UUID.randomUUID();
        assertEquals(setup.conditions(form, MatchType.TEST), setup.conditions(form, MatchType.TEST, Venue.NEUTRAL));
    }

    @Test
    void aClubsGroundPreparesThePitchItLeansTo() {
        long roads = IntStream.range(0, 200)
                .mapToObj(_ -> setup.conditions(UUID.randomUUID(), MatchType.FOUR_DAY, ROAD_GROUND).surface().type())
                .filter(type -> type == org.merrihurst.subtletungsten.model.pitch.PitchType.ROAD).count();
        assertTrue(roads > 90, "most of its pitches are roads, not a quarter: " + roads);
    }

    @Test
    void aFormsMatchIsAtTheGroundItChoseWithThePitchItShowed() {
        UUID form = UUID.randomUUID();
        MatchSetup.Conditions shown = setup.conditions(form, MatchType.FOUR_DAY, ROAD_GROUND);

        Match match = setup.createMatch(client, form, you, them, MatchType.FOUR_DAY, ROAD_GROUND);

        assertEquals(ROAD_GROUND.ground(), match.ground());
        assertEquals(shown.surface(), match.surface());
        assertTrue(MatchSetup.sameFixture(match, you, them, MatchType.FOUR_DAY, ROAD_GROUND));
        assertFalse(MatchSetup.sameFixture(match, you, them, MatchType.FOUR_DAY, Venue.NEUTRAL));
    }

    @Test
    void aFormResubmittedWithAnotherGroundMovesTheMatchThere() {
        UUID form = UUID.randomUUID();
        Match first = setup.createMatch(client, form, you, them, MatchType.FOUR_DAY);
        assertEquals(MatchGround.NEUTRAL, first.ground());

        Match moved = setup.createMatch(client, form, you, them, MatchType.FOUR_DAY, ROAD_GROUND);

        assertEquals(first.id(), moved.id());
        assertEquals(ROAD_GROUND.ground(), moved.ground());
        assertEquals(setup.conditions(form, MatchType.FOUR_DAY, ROAD_GROUND).surface(), moved.surface());
    }

    @Test
    void aWomensMatchIsAWomensWithTheRopeBroughtIn() {
        Match womens = setup.createMatch(client, UUID.randomUUID(), you, them, MatchType.TWENTY_OVER,
                ROAD_GROUND.forWomen(), Category.WOMEN);

        assertEquals(Category.WOMEN, womens.category());
        assertEquals(ROAD_GROUND.ground().forWomen(), womens.ground());
        assertTrue(MatchSetup.sameFixture(womens, you, them, MatchType.TWENTY_OVER, ROAD_GROUND.forWomen(),
                Category.WOMEN));
        assertFalse(MatchSetup.sameFixture(womens, you, them, MatchType.TWENTY_OVER, ROAD_GROUND.forWomen(),
                Category.MEN), "a form for the men's game isn't this match");
        assertEquals(Category.WOMEN, setup.createMatch(client, null, you, them, MatchType.TWENTY_OVER,
                Venue.NEUTRAL.forWomen(), Category.WOMEN).category(), "nor is one without a form's token");
    }

    @Test
    void aFormResubmittedWithAnotherGroundAfterTheTossKeepsTheFirst() {
        UUID form = UUID.randomUUID();
        Match first = setup.createMatch(client, form, you, them, MatchType.FOUR_DAY);
        setup.toss(client, first.id(), Toss.Coin.HEADS);

        Match kept = setup.createMatch(client, form, you, them, MatchType.FOUR_DAY, ROAD_GROUND);

        assertEquals(MatchGround.NEUTRAL, kept.ground());
        assertEquals(first.surface(), kept.surface());
        assertFalse(MatchSetup.sameFixture(kept, you, them, MatchType.FOUR_DAY, ROAD_GROUND), "so the page says so");
    }

    @Test
    void aMatchWithoutAFormIsAtTheGroundChosenToo() {
        assertEquals(ROAD_GROUND.ground(),
                setup.createMatch(client, null, you, them, MatchType.TWENTY_OVER, ROAD_GROUND).ground());
        assertEquals(MatchGround.NEUTRAL, setup.createMatch(client, you, them, MatchType.TWENTY_OVER).ground());
    }

    @Test
    void formsShowDifferentConditions() {
        long distinct = IntStream.range(0, 50).mapToObj(_ -> setup.conditions(UUID.randomUUID(), MatchType.TEST))
                .distinct().count();
        assertTrue(distinct > 1, "each form draws its own");
    }

    @Test
    void formsSubmittedTogetherStartOneMatch() {
        UUID form = UUID.randomUUID();
        List<Long> ids = IntStream.range(0, 200).parallel()
                .mapToObj(_ -> setup.createMatch(client, form, you, them, MatchType.TWENTY_OVER).id())
                .distinct().toList();
        assertEquals(1, ids.size());
        assertEquals(1, service.matches(client).size());
    }

    @Test
    void aFormResubmittedBeforeTheTossCanChangeTheXi() {
        UUID form = UUID.randomUUID();
        long id = setup.createMatch(client, form, you, them, MatchType.TEST).id();
        Team reordered = new Team(you.players().reversed(), you.name(), you.id());

        Match changed = setup.createMatch(client, form, reordered, them, MatchType.TEST);

        assertEquals(id, changed.id());
        assertEquals(reordered.players(), changed.playerTeam().players());
    }

    @Test
    void aFormThatHasComeToNameAnotherSquadLeavesTheMatchAsItWas() {
        UUID form = UUID.randomUUID();
        Match started = setup.createMatch(client, form, you, them, MatchType.TEST);
        // As after a restart with different squads, when the ids in an old form can belong to others
        Team usurper = team("Others", them.id());
        Team otherPlayer = team("Others", you.id());

        assertEquals(started, setup.createMatch(client, form, you, usurper, MatchType.TEST), "the opposition's id");
        assertEquals(started, setup.createMatch(client, form, otherPlayer, them, MatchType.TEST), "your side's id");
        assertEquals(1, service.matches(client).size());
    }

    @Test
    void aFormCanStartADayNightMatchAndChangeItsMindUntilTheToss() {
        UUID form = UUID.randomUUID();
        Match pink = setup.createMatch(client, form, you, them, MatchType.TEST, ROAD_GROUND.underLights());
        assertTrue(pink.dayNight());
        assertEquals(pink, setup.createMatch(client, form, you, them, MatchType.TEST, ROAD_GROUND.underLights()),
                "sent twice, it's the same match");
        assertFalse(MatchSetup.sameFixture(pink, you, them, MatchType.TEST, ROAD_GROUND));

        Match byDay = setup.createMatch(client, form, you, them, MatchType.TEST, ROAD_GROUND);
        assertFalse(byDay.dayNight());
        assertEquals(setup.conditions(form, MatchType.TEST, ROAD_GROUND).weather(), byDay.weather(),
                "with the bad light an ordinary match has");
        assertEquals(1, byDay.weather().badLight());
        assertTrue(setup.createMatch(client, null, you, them, MatchType.TEST, Venue.NEUTRAL.underLights()).dayNight());

        setup.toss(client, pink.id(), Toss.Coin.HEADS);
        assertFalse(setup.makeDayNight(client, pink.id()).dayNight(), "it's settled by the toss");
    }

    @Test
    void theDifficultyIsSetOnlyUntilTheToss() {
        long id = setup.createMatch(client, you, them, MatchType.TWENTY_OVER).id();
        assertEquals(Difficulty.NORMAL, matchRepository.getMatch(client, id).difficulty());

        assertEquals(Difficulty.EASY, setup.setDifficulty(client, id, Difficulty.EASY).difficulty());
        setup.toss(client, id, Toss.Coin.HEADS);

        assertEquals(Difficulty.EASY, setup.setDifficulty(client, id, Difficulty.HARD).difficulty());
    }

    @Test
    void startingAnInningsChecksWhoseTurnItIs() {
        long id = newMatch();
        assertEquals(MatchService.RequestRefused.Reason.NOT_FOUND, refusedToStart(() -> setup.startInnings(client, 99, 1, 2)));
        assertEquals(MatchService.RequestRefused.Reason.BAD_REQUEST, refusedToStart(() -> setup.startInnings(client, id, 1, 1)),
                "a team can't bowl to itself");
        assertEquals(MatchService.RequestRefused.Reason.BAD_REQUEST, refusedToStart(() -> setup.startInnings(client, id, 1, 3)),
                "team 3 isn't playing");

        InningsView first = setup.startInnings(client, id, you.id(), them.id());
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT,
                refusedToStart(() -> setup.startInnings(client, id, them.id(), you.id())), "the first innings is still going");
        assertEquals(first, setup.startInnings(client, id, you.id(), them.id()), "starting it again shows it as it is");

        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Declare()));
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT,
                refusedToStart(() -> setup.startInnings(client, id, you.id(), them.id())), "You batted last");
        setup.startInnings(client, id, them.id(), you.id());
        assertEquals(2, matchRepository.getMatch(client, id).inningses().size());
    }

    /**
     * @return a Test in which both sides are all out in their first innings, {@code first} batting first
     */
    private long afterFirstInningses(Team first, int firstRuns, int secondRuns) {
        long id = newMatch();
        Team second = first.equals(you) ? them : you;
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(first, second, MatchType.TEST).runs(firstRuns).wickets(10).build())
                .withInnings(InningsFixtures.innings(second, first, MatchType.TEST).runs(secondRuns).wickets(10).build()));
        return id;
    }

    private Team latestBattingTeam(long id) {
        return matchRepository.getMatch(client, id).getLatestInnings().getBattingTeam();
    }

    @Test
    void theUsersSideChoosesWhetherToEnforceTheFollowOn() {
        long enforced = afterFirstInningses(you, 400, 200);
        setup.startInnings(client, enforced, them.id(), you.id());
        assertEquals(them, latestBattingTeam(enforced), "Them follow on");

        long declined = afterFirstInningses(you, 400, 200);
        setup.startInnings(client, declined, you.id(), them.id());
        assertEquals(you, latestBattingTeam(declined), "You bat again");
    }

    @Test
    void theComputerBatsAgainWhenItDeclinesToEnforceTheFollowOn() {
        long id = afterFirstInningses(them, 400, 200);
        MatchService.RequestRefused refused = assertThrows(MatchService.RequestRefused.class,
                () -> setup.startInnings(client, id, you.id(), them.id()));
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT, refused.reason());
        assertEquals("Them have chosen to bat again", refused.getMessage());
        setup.startInnings(client, id, them.id(), you.id());
        assertEquals(them, latestBattingTeam(id));
    }

    @Test
    void aMatchPlayedOutHasTheUsersCaptainDecideOnTheFollowOn() {
        long id = afterFirstInningses(you, 400, 200);
        // You can't get out and Them can't score
        ballCalculator = d -> d.batter().name().startsWith("You") ? new BallResult(6, false, d.batter(), null)
                : new BallResult(0, true, d.batter(), WicketType.BOWLED);

        Match over = setup.playOut(client, id);

        assertEquals(you, over.inningses().get(2).getBattingTeam(), "with so small a lead, your captain bats again");
        assertEquals(you, over.result().winner());
    }

    @Test
    void theComputerMakesTheUsersSideFollowOn() {
        long id = afterFirstInningses(them, 600, 200);
        MatchService.RequestRefused refused = assertThrows(MatchService.RequestRefused.class,
                () -> setup.startInnings(client, id, them.id(), you.id()));
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT, refused.reason());
        assertEquals("You must follow on", refused.getMessage());
        setup.startInnings(client, id, you.id(), them.id());
        assertEquals(you, latestBattingTeam(id));
    }

    @Test
    void aMatchPlayedOutGoesOnToItsResult() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, you.id(), them.id());
        // A wicket with the first ball stops the over, as the user chooses who goes in
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, at(id), new MatchCommand.NextOver()));
        assertTrue(matchRepository.getMatch(client, id).getLatestInnings().getPartOver().needsBatter());
        int[] balls = {0};
        ballCalculator = d -> ++balls[0] % 9 == 0 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                : new BallResult(1, false, d.batter(), null);

        Match over = setup.playOut(client, id);

        assertTrue(over.isComplete());
        assertNotNull(over.result());
        assertEquals(2, over.inningses().size());
        assertEquals(them, over.getLatestInnings().getBattingTeam());
        assertEquals(over, service.match(client, id));
        assertSame(over, setup.playOut(client, id), "a match that's over isn't played on");
    }

    @Test
    void aMatchPlayedOutHasTheUsersSideDeclareAndEnforceTheFollowOn() {
        long id = newMatch(MatchType.TEST);
        setup.startInnings(client, id, you.id(), them.id());
        // You can't get out and Them can't score
        ballCalculator = d -> d.batter().name().startsWith("You") ? new BallResult(6, false, d.batter(), null)
                : new BallResult(0, true, d.batter(), WicketType.BOWLED);

        Match over = setup.playOut(client, id);

        assertTrue(over.inningses().getFirst().isDeclared(), "your captain declares for you");
        assertEquals(List.of(you, them, them),
                over.inningses().stream().map(innings -> innings.getBattingTeam()).toList(),
                "Them follow on, and lose by an innings");
        assertEquals(you, over.result().winner());
    }

    @Test
    void aMatchCanOnlyBePlayedOutOnceItHasStarted() {
        long id = newMatch();
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT, refusedToStart(() -> setup.playOut(client, id)));
        assertEquals(MatchService.RequestRefused.Reason.NOT_FOUND, refusedToStart(() -> setup.playOut(client, 99)));
    }

    @Test
    void aMatchThatVanishesWhileStartingAnInningsIsNotFound() {
        // Simulates the match being removed after it was looked up. Matches are never removed today
        MatchRepository vanishing = new MatchRepository(MatchStore.NONE) {
            @Override
            public Match update(UUID clientId, long matchId, UnaryOperator<Match> update) {
                throw new MatchNotFoundException(matchId);
            }
        };
        long id = vanishing.createMatch(client, you, them, MatchType.TEST).id();
        MatchService racing = new MatchService(vanishing,
                new InningsCalculator(new OverCalculator(ballCalculator)), new RulebookCaptain(),
                unsaved());
        MatchSetup racingSetup = new MatchSetup(racing, vanishing, coin);
        assertEquals(MatchService.RequestRefused.Reason.NOT_FOUND,
                refusedToStart(() -> racingSetup.startInnings(client, id, you.id(), them.id())));
        assertEquals(MatchService.RequestRefused.Reason.NOT_FOUND,
                refusedToStart(() -> racingSetup.toss(client, id, Toss.Coin.HEADS)));
    }

    @Test
    void noInningsStartsBeforeTheToss() {
        long id = untossed(MatchType.TEST);
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT,
                refusedToStart(() -> setup.startInnings(client, id, you.id(), them.id())));
        assertTrue(matchRepository.getMatch(client, id).inningses().isEmpty());
    }

    @Test
    void theUserChoosesWhenTheyWinTheToss() {
        long id = untossed(MatchType.TEST);
        Toss toss = setup.toss(client, id, Toss.Coin.HEADS).toss();
        assertEquals(new Toss(Toss.Coin.HEADS, you, null), toss);
        setup.startInnings(client, id, them.id(), you.id());
        assertEquals(them, matchRepository.getMatch(client, id).getLatestInnings().getBattingTeam(), "they chose to bowl");
    }

    @Test
    void theOppositionChoosesWhenItWinsTheToss() {
        landing = Toss.Coin.TAILS;
        long test = untossed(MatchType.TEST);
        assertEquals(new Toss(Toss.Coin.TAILS, them, them), setup.toss(client, test, Toss.Coin.HEADS).toss(),
                "they bat first in a Test");

        long t20 = untossed(MatchType.TWENTY_OVER);
        assertEquals(new Toss(Toss.Coin.TAILS, them, them), setup.toss(client, t20, Toss.Coin.HEADS).toss(),
                "they bat first in a T20 without dew");
        MatchService.RequestRefused refused = assertThrows(MatchService.RequestRefused.class,
                () -> setup.startInnings(client, t20, you.id(), them.id()));
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT, refused.reason());
        assertEquals("Them won the toss and chose to bat", refused.getMessage());
        setup.startInnings(client, t20, them.id(), you.id());
    }

    @Test
    void theOppositionsCaptainDecidesTheToss() {
        Captain alwaysBowls = new RulebookCaptain() {
            @Override
            public boolean batFirst(Match match, Team side) {
                return false;
            }
        };
        MatchService captained = new MatchService(matchRepository,
                new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d))), alwaysBowls,
                unsaved());
        MatchSetup captainedSetup = new MatchSetup(captained, matchRepository, coin);
        landing = Toss.Coin.TAILS;
        long id = untossed(MatchType.TEST);
        assertEquals(new Toss(Toss.Coin.TAILS, them, you), captainedSetup.toss(client, id, Toss.Coin.HEADS).toss(),
                "a Test's rules would bat first");
    }

    @Test
    void theOppositionsCaptainDecidesWhenToDeclare() {
        List<Team> asked = new ArrayList<>();
        Captain declaresAtOnce = new RulebookCaptain() {
            @Override
            public Function<ImmutableList<Over>, Boolean> declare(Match match, Team battingTeam) {
                asked.add(battingTeam);
                return overs -> !overs.isEmpty();
            }
        };
        MatchService captained = new MatchService(matchRepository,
                new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d))), declaresAtOnce,
                unsaved());
        MatchSetup captainedSetup = new MatchSetup(captained, matchRepository, coin);
        long id = newMatch();
        captainedSetup.startInnings(client, id, them.id(), you.id());
        captained.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        assertEquals(List.of(them), asked);
        assertTrue(matchRepository.getMatch(client, id).getLatestInnings().isDeclared());
    }

    @Test
    void theCoinIsOnlyTossedOnce() {
        long id = untossed(MatchType.TEST);
        Toss first = setup.toss(client, id, Toss.Coin.HEADS).toss();
        landing = Toss.Coin.TAILS;
        assertEquals(first, setup.toss(client, id, Toss.Coin.TAILS).toss(), "calling again changes nothing");
    }

    @Test
    void theTossNeedsACallAndAMatch() {
        long id = untossed(MatchType.TEST);
        assertEquals(MatchService.RequestRefused.Reason.BAD_REQUEST,
                refusedToStart(() -> setup.toss(client, id, null)));
        assertEquals(MatchService.RequestRefused.Reason.NOT_FOUND,
                refusedToStart(() -> setup.toss(client, 99, Toss.Coin.HEADS)));
        assertNull(matchRepository.getMatch(client, id).toss());
    }

    @Test
    void noInningsStartsOnceTheMatchIsOver() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You3")), "all out for 0");

        setup.startInnings(client, id, you.id(), them.id());
        ballCalculator = d -> new BallResult(1, false, d.batter(), null);
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.NextOver()), "won off the first ball");
        assertTrue(matchRepository.getMatch(client, id).isComplete());

        assertEquals(MatchService.RequestRefused.Reason.CONFLICT,
                refusedToStart(() -> setup.startInnings(client, id, them.id(), you.id())));
        assertEquals(2, matchRepository.getMatch(client, id).inningses().size());
    }

    @Test
    void onlyOneInningsStartsWhenRequestsRace() throws Exception {
        long id = newMatch();
        int requests = 16;
        CountDownLatch go = new CountDownLatch(1);
        List<Future<InningsView>> started = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
            for (int i = 0; i < requests; i++) {
                started.add(executor.submit(() -> {
                    go.await();
                    return setup.startInnings(client, id, you.id(), them.id());
                }));
            }
            go.countDown();
            for (Future<InningsView> view : started) {
                assertNotNull(view.get());
            }
        }
        Match match = matchRepository.getMatch(client, id);
        assertEquals(1, match.inningses().size());
    }

    @Test
    void aNewMatchHasItsStoppagesDrawn() {
        Stoppage delay = new Stoppage(Stoppage.Cause.RAIN, 0, 3);
        RainForecast wet = new RainForecast() {
            @Override
            public MatchWeather addTo(MatchWeather weather, MatchType type, TimeOfYear time, RandomGenerator random) {
                return weather.withStoppages(List.of(delay));
            }
        };
        MatchService rainy = new MatchService(matchRepository,
                new InningsCalculator(new OverCalculator(ballCalculator)), new RulebookCaptain(),
                unsaved());
        MatchSetup rainySetup = new MatchSetup(rainy, matchRepository, coin, wet);

        assertEquals(List.of(delay), rainySetup.createMatch(client, you, them, MatchType.TEST).weather().stoppages());
        assertEquals(List.of(delay), rainySetup.createMatch(client, UUID.randomUUID(), you, them, MatchType.TWENTY_OVER)
                .weather().stoppages());
    }

    @Test
    void aLeagueMatchIsTossedTheWayItsFixtureSaysWhateverTheCoin() {
        landing = Toss.Coin.TAILS;
        UUID token = UUID.randomUUID();

        Match made = setup.createLeagueMatch(client, token, you, them, MatchType.TWENTY_OVER, MatchWeather.NEUTRAL,
                PitchSurface.NEUTRAL, Toss.Coin.HEADS, MatchFitness.NONE, MatchGround.NEUTRAL, Category.WOMEN, Reserves.NONE);
        Match again = setup.createLeagueMatch(client, token, you, them, MatchType.TWENTY_OVER, MatchWeather.NEUTRAL,
                PitchSurface.NEUTRAL, Toss.Coin.HEADS, MatchFitness.NONE, MatchGround.NEUTRAL, Category.WOMEN, Reserves.NONE);

        assertEquals(made.id(), again.id());
        assertEquals(Category.WOMEN, made.category());
        assertEquals(Toss.Coin.HEADS, setup.toss(client, made.id(), Toss.Coin.HEADS).toss().landed());
        assertTrue(matchRepository.fixedCoin(client, made.id()).isEmpty(), "the coin is only fixed until it's tossed");
    }

    @Test
    void aLeagueMatchStartsWithThePlayersCarriedTiredness() {
        long id = leagueMatch(new MatchFitness(Map.of("Them2", 30.0), Map.of()));
        setup.startInnings(client, id, you.id(), them.id());

        Workload workload = Workload.of(service.match(client, id));
        assertEquals(30.0, workload.tiredness(them.players().get(1), List.of()).workload());
        assertEquals(0, workload.tiredness(them.players().get(2), List.of()).workload(), "the rest start fresh");
    }

    @Test
    void theUserForfeitsAnInningsOnce() {
        long id = afterFirstInningses(you, 300, 250);

        assertTrue(setup.forfeit(client, id).getLatestInnings().isForfeited());
        Match again = setup.forfeit(client, id);

        assertEquals(3, again.inningses().size(), "posting it again changes nothing");
        setup.startInnings(client, id, them.id(), you.id());
        assertEquals(51, matchRepository.getMatch(client, id).getLatestInnings().getRunsToWin());
    }

    @Test
    void anInningsThatSetsNothingUpCantBeForfeited() {
        long id = afterFirstInningses(you, 200, 250);
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT, refusedToStart(() -> setup.forfeit(client, id)));
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT,
                refusedToStart(() -> setup.forfeit(client, newMatch())));
    }

    @Test
    void aSideThatForfeitedItsFirstInningsCanFollowOn() {
        long id = newMatch();
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.TEST).runs(600).wickets(10).build()));
        setup.forfeit(client, id);

        assertNotNull(setup.startInnings(client, id, you.id(), them.id()));

        assertEquals(3, matchRepository.getMatch(client, id).inningses().size());
        assertEquals(you, latestBattingTeam(id));
    }

    @Test
    void theOppositionForfeitsWhenItsLeadIsEnoughForTheTimeLeft() {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST, MatchWeather.NEUTRAL.withStoppages(
                List.of(new Stoppage(Stoppage.Cause.RAIN, 100, 215)))).id();
        setup.toss(client, id, landing);
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(them, you, MatchType.TEST).runs(449).wickets(10).overs(100).build())
                .withInnings(InningsFixtures.innings(you, them, MatchType.TEST).runs(300).wickets(10).overs(100)
                        .build()));
        assertEquals(them, matchRepository.getMatch(client, id).nextBattingTeam());
        InningsView view = setup.startInnings(client, id, them.id(), you.id());
        Match match = matchRepository.getMatch(client, id);

        assertNull(view, "there's no innings to play");
        assertTrue(match.getLatestInnings().isForfeited());
        assertNull(setup.startInnings(client, id, them.id(), you.id()), "asking again changes nothing");
        assertEquals(3, matchRepository.getMatch(client, id).inningses().size());
    }

    @Test
    void theOppositionMayBatAgainAfterTheUsersSideForfeitsItsFirstInnings() {
        long id = newMatch();
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.TEST).runs(200).wickets(10).build()));
        Match forfeited = setup.forfeit(client, id);
        assertTrue(forfeited.isFollowOnAvailable());
        FollowOn choice = service.followOn(forfeited).orElseThrow();
        assertFalse(choice.usersChoice());

        Team next = choice.batsNext();
        assertNotNull(setup.startInnings(client, id, next.id(), next.equals(you) ? them.id() : you.id()));

        assertEquals(next, latestBattingTeam(id));
    }

    @Test
    void aMatchWithAForfeitedInningsIsPlayedOutToItsResult() {
        long id = newMatch();
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.TEST).runs(600).wickets(10).build()));
        setup.forfeit(client, id);
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);

        Match over = setup.playOut(client, id);

        assertEquals(List.of(them, you, you), over.inningses().stream().map(i -> i.getBattingTeam()).toList());
        assertEquals(them, over.result().winner());
        assertTrue(over.result().margin().contains("an innings and 600"), over.result().margin());
    }
}
