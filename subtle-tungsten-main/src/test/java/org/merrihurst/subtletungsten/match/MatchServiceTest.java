package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.api.dto.toclient.FieldControls;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class MatchServiceTest extends MatchFixture {

    private long youBatting() {
        long id = newMatch();
        setup.startInnings(client, id, you.id(), them.id());
        return id;
    }

    private long youBowling() {
        long id = newMatch();
        setup.startInnings(client, id, them.id(), you.id());
        return id;
    }

    @Test
    void aPageThatHasFallenBehindCantPlayOn() {
        long id = youBowling();
        Position before = at(id);
        service.handle(client, id, before, new MatchCommand.Bowl("You2"));
        Position after = at(id);

        assertEquals(MatchService.PLAYED_ELSEWHERE, refusal(service.handle(client, id, before, new MatchCommand.Bowl("You3"))));
        assertEquals(MatchService.PLAYED_ELSEWHERE, refusal(service.handle(client, id, null, new MatchCommand.Bowl("You3"))));
        assertEquals(after, at(id), "nothing was bowled");
        assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, before, new MatchCommand.State()), "it can still catch up");
    }

    @Test
    void aPageShowingAFinishedInningsIsToldTheMatchHasMovedOn() {
        long id = youBatting();
        Position first = at(id);
        service.handle(client, id, first, new MatchCommand.Declare());
        assertInstanceOf(MatchService.Reply.MovedOn.class, service.handle(client, id, first, new MatchCommand.NextOver()));
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, first, new MatchCommand.State()));

        setup.startInnings(client, id, them.id(), you.id());
        assertInstanceOf(MatchService.Reply.MovedOn.class, service.handle(client, id, first, new MatchCommand.NextOver()));
        assertInstanceOf(MatchService.Reply.MovedOn.class, service.handle(client, id, first, new MatchCommand.State()));
    }

    /**
     * Bowls dot balls in the user's side's innings until the ball is as old as a new one is due.
     */
    private Innings bowledUntilTheNewBallIsDue(long id) {
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        for (org.merrihurst.subtletungsten.model.scorekeeping.Over over : org.merrihurst.subtletungsten.model
                .scorekeeping.InningsFixtures.innings(them, you, MatchType.TEST).overs(MatchType.OVERS_PER_TEST_BALL)
                .inProgress().build().getOvers()) {
            innings.addOver(over);
        }
        return innings;
    }

    @Test
    void theUserTakesTheNewBallWhenTheyChooseOnceItIsDue() {
        long id = youBowling();
        assertEquals("A new ball isn't due until the old one has bowled 80 overs",
                refusal(service.handle(client, id, at(id), new MatchCommand.TakeNewBall())));
        Innings innings = bowledUntilTheNewBallIsDue(id);

        MatchState due = state(service.handle(client, id, at(id), new MatchCommand.State()));
        assertEquals(80, due.controls().newBall().age());
        assertTrue(due.controls().newBall().advised(), "the old ball is doing nothing");
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        assertEquals(81, state(service.handle(client, id, at(id), new MatchCommand.State())).controls().newBall().age(),
                "the old ball is kept until the user takes a new one");

        MatchState taken = state(service.handle(client, id, at(id), new MatchCommand.TakeNewBall()));
        assertNull(taken.controls().newBall());
        assertEquals(List.of(81), innings.getNewBallCalls().takenAfter());
        assertEquals("Second new ball", taken.insight().conditions().ball());
    }

    @Test
    void onlyTheSideBowlingInAMultiDayMatchTakesANewBall() {
        long batting = youBatting();
        assertEquals("Your side isn't bowling",
                refusal(service.handle(client, batting, at(batting), new MatchCommand.TakeNewBall())));

        long limited = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, limited, them.id(), you.id());
        assertEquals("Only a multi-day match has a new ball to take",
                refusal(service.handle(client, limited, at(limited), new MatchCommand.TakeNewBall())));

    }

    @Test
    void anInningsSavedBeforeTheUserTookTheirOwnNewBallsLeavesThemToTheRule() {
        long id = newMatch();
        setup.startInnings(client, id, them.id(), you.id());
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        Innings old = Innings.restore(innings.getBowlingTeam(), innings.getBattingTeam(), _ -> false, MatchType.TEST,
                new Innings.State(innings.getOvers(), null, InningsStatus.IN_PROGRESS, false, null,
                        innings.getMaxOvers(), Map.of()));
        assertNull(old.getNewBallCalls());
        assertNull(org.merrihurst.subtletungsten.match.InningsView.newBall(old, new RulebookCaptain()));
    }

    @Test
    void playingTheInningsOutTakesTheNewBallsTheComputersCaptainWouldForTheUser() {
        long id = youBowling();
        Innings innings = bowledUntilTheNewBallIsDue(id);
        service.playOut(client, id);
        assertEquals(List.of(80, 160), innings.getNewBallCalls().takenAfter().subList(0, 2));
    }

    private static String refusal(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.Refused.class, reply).reason();
    }

    @Test
    void refusesRequestsWithoutAClientOrMatch() {
        String noMatch = "No match in progress. Please start a match from the home page";
        assertEquals(noMatch, refusal(service.handle(null, 1L, null, new MatchCommand.State())));
        assertEquals(noMatch, refusal(service.handle(client, null, null, new MatchCommand.State())));
        assertEquals("No innings in progress for match 99", refusal(service.handle(client, 99L, null, new MatchCommand.State())));
        assertEquals("No innings in progress for match " + newMatch(), refusal(service.handle(client, 1L, null, new MatchCommand.State())),
                "a match with no innings yet");
        assertEquals("No innings in progress for match 1", refusal(service.handle(UUID.randomUUID(), 1L, null, new MatchCommand.State())),
                "another client's match");
    }

    @Test
    void eachSideOnlyDoesWhatItsTurnAllows() {
        long batting = youBatting();
        assertEquals("Your side is batting! The bowlers are chosen for you", refusal(service.handle(client, batting, at(batting), new MatchCommand.Bowl("You2"))));

        long bowling = youBowling();
        assertEquals("Your side is bowling! Please choose a bowler", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.NextOver())));
        assertEquals("Your side isn't batting", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.NextBatter("You3", null))));
        assertEquals("Your side isn't batting", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.SetAggression("Them1", BattingAggression.ATTACK))));
        assertEquals("Your side isn't batting", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.Declare())));
    }

    @Test
    void refusesMissingOrUnknownNames() {
        long bowling = youBowling();
        assertEquals("Please choose a bowler", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.Bowl(null))));
        assertEquals("Them2 isn't in the You XI! Please choose someone else", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.Bowl("Them2"))));

        long batting = youBatting();
        assertEquals("Please choose who goes in next", refusal(service.handle(client, batting, at(batting), new MatchCommand.NextBatter(null, null))));
        assertEquals("Them3 isn't in the You XI! Please choose someone still to bat",
                refusal(service.handle(client, batting, at(batting), new MatchCommand.NextBatter("Them3", null))));
        assertEquals("Please say which batter", refusal(service.handle(client, batting, at(batting), new MatchCommand.SetAggression(null, BattingAggression.ATTACK))));
        assertEquals("Please choose attack, neutral or defend", refusal(service.handle(client, batting, at(batting), new MatchCommand.SetAggression("You1", null))));
        assertEquals("You5 isn't at the crease", refusal(service.handle(client, batting, at(batting), new MatchCommand.SetAggression("You5", BattingAggression.ATTACK))));
    }

    @Test
    void theUserSetsTheFieldWhileBowling() {
        long id = youBowling();
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        MatchState before = state(service.handle(client, id, at(id), new MatchCommand.State()));
        assertEquals(FieldPreset.STANDARD, choice(before, "You2").current(), "until one is set");
        assertNull(before.fieldControls().bowler(), "between overs");

        MatchState set = state(service.handle(client, id, at(id), new MatchCommand.SetField(FieldPreset.ATTACKING, "You2")));
        assertEquals(FieldPreset.ATTACKING, choice(set, "You2").current());
        assertEquals("Attacking", choice(set, "You2").field().label());
        assertEquals(FieldPreset.ATTACKING, innings.getField().orElseThrow().preset());

        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        assertEquals(FieldPreset.ATTACKING, innings.getField().orElseThrow().preset(), "it stays");
    }

    private static FieldControls.Choice choice(MatchState state, String bowler) {
        return state.fieldControls().bowlers().get(bowler);
    }

    private static List<org.merrihurst.subtletungsten.model.field.Position> adjustedAttacking() {
        return FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST)
                .move(org.merrihurst.subtletungsten.model.field.Position.COVER,
                        org.merrihurst.subtletungsten.model.field.Position.POINT).positions();
    }

    @Test
    void theUserMovesFielders() {
        long id = youBowling();
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();

        MatchState moved = state(service.handle(client, id, at(id), new MatchCommand.SetCustomField(adjustedAttacking(), FieldPreset.ATTACKING, "You2")));

        assertEquals("Custom (from Attacking)", choice(moved, "You2").field().label());
        assertNull(choice(moved, "You2").current(), "no preset button is checked");
        assertEquals(adjustedAttacking(), innings.getField().orElseThrow().field().positions());

        MatchState back = state(service.handle(client, id, at(id), new MatchCommand.SetCustomField(FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST).positions(), FieldPreset.ATTACKING, "You2")));
        assertEquals(FieldPreset.ATTACKING, choice(back, "You2").current(), "put back where the preset has them");
    }

    @Test
    void aKeptFieldComesBackWhenItsBowlerBowls() {
        long id = youBowling();
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        service.handle(client, id, at(id), new MatchCommand.SetCustomField(adjustedAttacking(), FieldPreset.ATTACKING, "You2"));
        assertTrue(choice(state(service.handle(client, id, at(id), new MatchCommand.KeepField("You2", true))), "You2").kept());
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));

        service.handle(client, id, at(id), new MatchCommand.SetField(FieldPreset.DEFENSIVE, "You3"));
        MatchState between = state(service.handle(client, id, at(id), new MatchCommand.State()));
        assertEquals("Defensive", choice(between, "You3").field().label());
        assertEquals("Custom (from Attacking)", choice(between, "You2").field().label(), "what You2 would have");

        service.handle(client, id, at(id), new MatchCommand.Bowl("You3"));
        MatchState changed = state(service.handle(client, id, at(id), new MatchCommand.SetField(FieldPreset.STANDARD, "You2")));
        assertEquals(FieldPreset.STANDARD, choice(changed, "You2").current(), "changing it changes what's kept");
        assertEquals(FieldPreset.STANDARD, innings.getKeptFields().values().iterator().next().preset());

        MatchState forgotten = state(service.handle(client, id, at(id), new MatchCommand.KeepField("You2", false)));
        assertTrue(innings.getKeptFields().isEmpty());
        assertEquals(FieldPreset.STANDARD, choice(forgotten, "You2").current(), "the field stays as shown");
    }

    @Test
    void refusesAnAdjustedFieldThatCantBeSet() {
        long batting = youBatting();
        assertEquals("Your side isn't bowling", refusal(service.handle(client, batting, at(batting), new MatchCommand.KeepField("Them2", true))));

        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        assertEquals("No more than 2 fielders may be outside the circle now.", refusal(service.handle(client,
                id, at(id), new MatchCommand.SetCustomField(FieldPreset.DEATH.field(InningsPhase.DEATH_OVERS, BowlingStyle.FAST).positions(), null, "You2"))));
        assertEquals("A field needs 9 fielders in different positions",
                refusal(service.handle(client, id, at(id), new MatchCommand.SetCustomField(adjustedAttacking().subList(0, 8), null, "You2"))));
        assertEquals("A field needs 9 fielders in different positions",
                refusal(service.handle(client, id, at(id), new MatchCommand.SetCustomField(null, null, "You2"))));
        assertEquals("Please choose a bowler",
                refusal(service.handle(client, id, at(id), new MatchCommand.SetCustomField(adjustedAttacking(), null, null))));
        assertTrue(matchRepository.getMatch(client, id).getLatestInnings().getFieldChanges().isEmpty());
    }

    @Test
    void refusesAFieldThatCantBeSet() {
        long batting = youBatting();
        assertEquals("Your side isn't bowling",
                refusal(service.handle(client, batting, at(batting), new MatchCommand.SetField(FieldPreset.STANDARD, "Them2"))));
        assertNull(state(service.handle(client, batting, at(batting), new MatchCommand.State())).fieldControls());

        long id = youBowling();
        assertEquals("Please choose a field", refusal(service.handle(client, id, at(id), new MatchCommand.SetField(null, "You2"))));
        assertEquals("Please choose a bowler",
                refusal(service.handle(client, id, at(id), new MatchCommand.SetField(FieldPreset.STANDARD, null))));
        assertEquals("The Spin attacking field doesn't suit You2 now",
                refusal(service.handle(client, id, at(id), new MatchCommand.SetField(FieldPreset.SPIN_ATTACKING, "You2"))));
        assertTrue(matchRepository.getMatch(client, id).getLatestInnings().getFieldChanges().isEmpty());
    }

    @Test
    void refusesAFieldThatBreaksTheRestrictions() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        assertEquals("No more than 2 fielders may be outside the circle now.",
                refusal(service.handle(client, id, at(id), new MatchCommand.SetField(FieldPreset.DEATH, "You2"))));
    }

    @Test
    void theInningsRejectsWhatItsRulesDontAllow() {
        long bowling = youBowling();
        assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, bowling, at(bowling), new MatchCommand.Bowl("You2")));
        assertEquals("You2 bowled the last over! Please choose someone else", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.Bowl("You2"))));
    }

    private long completedWhileBatting() {
        long id = youBatting();
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Declare()));
        return id;
    }

    private long completedWhileBowling() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You3")), "all out for 0");
        ballCalculator = d -> new BallResult(0, false, d.batter(), null);
        return id;
    }

    /**
     * A request can land on an innings that has just finished, because a new one started after the match was looked up.
     * Each action must then say the match has moved on, without changing the innings.
     */
    private void assertCompleteAndUnchanged(long id, Supplier<MatchService.Reply> action) {
        assertCompleteAndUnchanged(id, action, "");
    }

    private void assertCompleteAndUnchanged(long id, Supplier<MatchService.Reply> action, String message) {
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        List<?> oversBefore = List.copyOf(innings.getOvers());
        Object partOverBefore = innings.getPartOver();
        // Every ball would be a four, so any change to the innings would show up in the overs
        ballCalculator = d -> new BallResult(4, false, d.batter(), null);

        assertEquals(new MatchService.Reply.MovedOn(id), action.get(), message);

        assertEquals(oversBefore, innings.getOvers());
        assertEquals(partOverBefore, innings.getPartOver());
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void bowlingOnACompletedInningsChangesNothing() {
        long id = completedWhileBowling();
        assertCompleteAndUnchanged(id, () -> service.handle(client, id, at(id), new MatchCommand.Bowl("You4")));
    }

    @Test
    void nextOverOnACompletedInningsChangesNothing() {
        long id = completedWhileBatting();
        assertCompleteAndUnchanged(id, () -> service.handle(client, id, at(id), new MatchCommand.NextOver()));
    }

    @Test
    void sendingInABatterToACompletedInningsChangesNothing() {
        long id = completedWhileBatting();
        assertCompleteAndUnchanged(id, () -> service.handle(client, id, at(id), new MatchCommand.NextBatter("You3", BattingAggression.ATTACK)));
    }

    @Test
    void settingAggressionInACompletedInningsChangesNothing() {
        long id = completedWhileBatting();
        assertCompleteAndUnchanged(id, () -> service.handle(client, id, at(id), new MatchCommand.SetAggression("You1", BattingAggression.ATTACK)));
    }

    @Test
    void declaringACompletedInningsChangesNothing() {
        long id = completedWhileBatting();
        assertCompleteAndUnchanged(id, () -> service.handle(client, id, at(id), new MatchCommand.Declare()));
    }

    @Test
    void aCompletedInningsIsLeftAloneWhateverTheRequest() {
        long batting = completedWhileBatting();
        assertCompleteAndUnchanged(batting, () -> service.handle(client, batting, at(batting), new MatchCommand.NextBatter(null, null)));
        assertCompleteAndUnchanged(batting, () -> service.handle(client, batting, at(batting), new MatchCommand.NextBatter("Them3", null)));
        assertCompleteAndUnchanged(batting, () -> service.handle(client, batting, at(batting), new MatchCommand.SetAggression(null, null)));
        assertCompleteAndUnchanged(batting, () -> service.handle(client, batting, at(batting), new MatchCommand.SetAggression("You5", BattingAggression.ATTACK)));

        long bowling = completedWhileBowling();
        assertCompleteAndUnchanged(bowling, () -> service.handle(client, bowling, at(bowling), new MatchCommand.Bowl(null)));
        assertCompleteAndUnchanged(bowling, () -> service.handle(client, bowling, at(bowling), new MatchCommand.Bowl("Them2")));
        assertCompleteAndUnchanged(bowling, () -> service.handle(client, bowling, at(bowling), new MatchCommand.NextOver()), "the wrong side");
        assertCompleteAndUnchanged(bowling, () -> service.handle(client, bowling, at(bowling), new MatchCommand.Declare()), "the wrong side");
        assertCompleteAndUnchanged(batting, () -> service.handle(client, batting, at(batting), new MatchCommand.Bowl("You2")), "the wrong side");
    }

    @Test
    void askingAboutACompletedInningsSaysItIsComplete() {
        long id = completedWhileBatting();
        assertEquals(new MatchService.Reply.InningsComplete(id, List.of()), service.handle(client, id, null, new MatchCommand.State()));
    }

    @Test
    void theReplyThatEndsAnInningsCarriesTheLastOver() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        List<MatchState.Ball> balls = assertInstanceOf(MatchService.Reply.InningsComplete.class,
                service.handle(client, id, at(id), new MatchCommand.Bowl("You3"))).balls();
        assertEquals(4, balls.size(), "the six wickets of the first over leave four");
        MatchState.Ball last = balls.getLast();
        assertEquals(2, last.over());
        assertEquals(4, last.ball());
        assertEquals("You3", last.bowler());
        assertEquals("W", last.symbol());
        assertEquals(10, last.wickets());
        assertEquals("1.4", last.overs());
        assertEquals("1.4", last.commentary().label(), "the last over is commentated on too");
        assertTrue(last.striker() == null ^ last.nonStriker() == null, "one batter is left not out");
    }

    @Test
    void winningTheMatchCarriesTheBallThatWonIt() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        service.handle(client, id, at(id), new MatchCommand.Bowl("You3"));
        setup.startInnings(client, id, you.id(), them.id());
        ballCalculator = d -> new BallResult(1, false, d.batter(), null);
        List<MatchState.Ball> balls = assertInstanceOf(MatchService.Reply.InningsComplete.class,
                service.handle(client, id, at(id), new MatchCommand.NextOver())).balls();
        assertEquals(1, balls.size());
        assertEquals(1, balls.getFirst().runs());
        assertEquals("You2", balls.getFirst().striker().name(), "the batters crossed for the run");
    }

    @Test
    void declaringAfterAnOverHasNothingToReplay() {
        long id = youBatting();
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertEquals(new MatchService.Reply.InningsComplete(id, List.of()), service.handle(client, id, at(id), new MatchCommand.Declare()));
    }

    @Test
    void declaringInTheMiddleOfAnOverIsRefused() {
        long id = youBatting();
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertEquals("You can't declare now", refusal(service.handle(client, id, at(id), new MatchCommand.Declare())));
    }

    @Test
    void theViewIsASnapshotOfTheInnings() {
        long id = youBatting();
        InningsView before = assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, null, new MatchCommand.State())).view();
        ballCalculator = d -> new BallResult(1, false, d.batter(), null);
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertEquals(0, before.runs(), "bowling on doesn't change a view already taken");
        assertEquals(0, before.oversBowled());
        assertEquals(6, assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, null, new MatchCommand.State())).view().runs());
    }

    @Test
    void theOppositionChoosesItsBowlerForTheStageOfTheMatch() {
        List<MatchStage> seen = new ArrayList<>();
        Captain recording = new RulebookCaptain() {
            @Override
            public Player chooseBowler(Innings innings, MatchStage stage) {
                seen.add(stage);
                return super.chooseBowler(innings, stage);
            }
        };
        MatchService recorded = new MatchService(matchRepository,
                new InningsCalculator(new OverCalculator(ballCalculator)), recording, unsaved());
        MatchSetup recordedSetup = new MatchSetup(recorded, matchRepository, coin);
        long id = newMatch();
        recordedSetup.startInnings(client, id, you.id(), them.id());
        // Nobody bowled before this innings, so the bowlers carry nothing into it
        Workload fresh = Workload.freshAtStartOf(MatchType.TEST);
        assertEquals(List.of(new MatchStage(0, true, fresh)), seen, "the first over of a Test");

        seen.clear();
        recorded.handle(client, id, at(id), new MatchCommand.NextOver());
        Match match = recorded.match(client, id);
        assertEquals(new MatchStage(0, true, fresh), seen.getFirst(), "choosing who bowls the over");
        assertEquals(new MatchStage(match.progress(), true, fresh).withFootmarks(match.footmarks()), seen.getLast(), "choosing who bowls the next one");
    }

    @Test
    void theOppositionBatsAsTheSituationSuggests() {
        List<BattingAggression> seen = new ArrayList<>();
        ballCalculator = d -> {
            seen.add(d.aggression());
            return new BallResult(0, false, d.batter(), null);
        };
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        // Five bowlers in turn, as each may bowl only four overs in a T20
        for (int over = 0; over < 17; over++) {
            service.handle(client, id, at(id), new MatchCommand.Bowl("You" + (over % 5 + 2)));
        }
        assertEquals(List.of(BattingAggression.ATTACK), seen.subList(0, 6 * 6).stream().distinct().toList(),
                "the openers in the powerplay");
        assertEquals(List.of(BattingAggression.NEUTRAL), seen.subList(6 * 6, 16 * 6).stream().distinct().toList());
        assertEquals(List.of(BattingAggression.ATTACK), seen.subList(16 * 6, 17 * 6).stream().distinct().toList(),
                "the death overs");
        InningsView view = assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, null, new MatchCommand.State())).view();
        assertEquals(BattingAggression.ATTACK, view.striker().aggression(), "the view shows how they're playing");
    }

    @Test
    void theOppositionChoosesItsBowlerForTheBattersAtTheCrease() {
        List<List<Player>> seen = new ArrayList<>();
        Captain recording = new RulebookCaptain() {
            @Override
            public Player chooseBowler(Innings innings, MatchStage stage) {
                seen.add(innings.battersAtTheCrease());
                return super.chooseBowler(innings, stage);
            }
        };
        MatchService recorded = new MatchService(matchRepository,
                new InningsCalculator(new OverCalculator(ballCalculator)), recording, unsaved());
        MatchSetup recordedSetup = new MatchSetup(recorded, matchRepository, coin);
        long id = newMatch();
        recordedSetup.startInnings(client, id, you.id(), them.id());
        assertEquals(List.of(you.players().subList(0, 2)), seen, "the openers");
    }

    @Test
    void theOppositionDeclaresOnABigTotal() {
        ballCalculator = d -> new BallResult(6, false, d.batter(), null);
        long id = youBowling();
        // 36 an over passes the big total for the start of a Test in the 18th over
        for (int over = 1; over < 18; over++) {
            assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You" + (10 + over % 2))));
        }
        assertEquals(6, assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You10")))
                .balls().size(), "the over that brought the declaration is still to be seen");
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        assertTrue(innings.isDeclared());
        assertEquals(648, innings.getRuns());
    }

    @Test
    void theUsersSideIsNeverDeclaredForThem() {
        ballCalculator = d -> new BallResult(6, false, d.batter(), null);
        long id = youBatting();
        for (int over = 1; over <= 30; over++) {
            assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, at(id), new MatchCommand.NextOver()));
        }
    }

    @Test
    void ballsAreBowledOnTheMatchsPitchAsItWears() {
        List<PitchAttributes> seen = new ArrayList<>();
        ballCalculator = d -> {
            seen.add(d.pitch());
            return new BallResult(0, false, d.batter(), null);
        };
        long batting = youBatting();
        for (int over = 0; over < 10; over++) {
            PitchAttributes expected = service.match(client, batting).pitch();
            service.handle(client, batting, at(batting), new MatchCommand.NextOver());
            assertEquals(expected, seen.getLast());
        }
        assertEquals(PitchAttributes.FRESH, seen.getFirst());
        assertTrue(seen.getLast().spin() > PitchAttributes.FRESH.spin(), "the pitch wears as overs are bowled");

        seen.clear();
        service.handle(client, youBowling(), at(youBowling()), new MatchCommand.Bowl("You2"));
        assertEquals(List.of(PitchAttributes.FRESH), seen.stream().distinct().toList(), "bowling");

        // A wicket off the first ball stops the over, and the new batter faces the rest of it
        seen.clear();
        ballCalculator = d -> {
            seen.add(d.pitch());
            return seen.size() == 1 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                    : new BallResult(0, false, d.batter(), null);
        };
        long chosen = youBatting();
        service.handle(client, chosen, at(chosen), new MatchCommand.NextOver());
        service.handle(client, chosen, at(chosen), new MatchCommand.NextBatter("You3", null));
        assertEquals(6, seen.size());
        assertEquals(List.of(PitchAttributes.FRESH), seen.stream().distinct().toList(), "sending in a batter");
    }

    @Test
    void requestsFromTheSameBallBowlOnlyOneOver() throws Exception {
        long id = youBatting();
        AtomicInteger bowling = new AtomicInteger();
        AtomicInteger overlaps = new AtomicInteger();
        ballCalculator = d -> {
            if (bowling.incrementAndGet() > 1) {
                overlaps.incrementAndGet();
            }
            Thread.onSpinWait();
            bowling.decrementAndGet();
            return new BallResult(0, false, d.batter(), null);
        };
        int requests = 8;
        Position shown = at(id);
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
            List<Future<MatchService.Reply>> replies = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                replies.add(executor.submit(() -> {
                    go.await();
                    return service.handle(client, id, shown, new MatchCommand.NextOver());
                }));
            }
            go.countDown();
            int played = 0;
            for (Future<MatchService.Reply> reply : replies) {
                if (reply.get() instanceof MatchService.Reply.InPlay) {
                    played++;
                } else {
                    assertEquals(MatchService.PLAYED_ELSEWHERE, refusal(reply.get()));
                }
            }
            assertEquals(1, played);
        }
        assertEquals(0, overlaps.get());
        assertEquals(1, matchRepository.getMatch(client, id).getLatestInnings().getOvers().size());
    }

    private long rainedOn(MatchType type, Stoppage... stoppages) {
        long id = matchRepository.createMatch(client, you, them, type,
                MatchWeather.NEUTRAL.withStoppages(List.of(stoppages))).id();
        setup.toss(client, id, landing);
        setup.startInnings(client, id, them.id(), you.id());
        return id;
    }

    @Test
    void aStoppageHoldsUpPlayAndTakesOversFromTheInnings() {
        long id = rainedOn(MatchType.TEST, new Stoppage(Stoppage.Cause.RAIN, 2, 10));
        MatchState first = state(service.handle(client, id, at(id), new MatchCommand.Bowl("You2")));
        assertNull(first.intervalTitle());

        MatchState second = state(service.handle(client, id, at(id), new MatchCommand.Bowl("You3")));

        assertEquals("Rain stopped play", second.intervalTitle());
        assertEquals("10 overs lost to rain.", second.breakDetail());
        assertEquals("Resume play", second.resumeLabel());
        assertEquals(440, matchRepository.getMatch(client, id).getLatestInnings().getMaxOvers());
    }

    private static MatchState state(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply).view().toMatchState();
    }

    @Test
    void rainAfterAnOverAWicketStoppedIsTakenOnceTheOverIsFinished() {
        ballCalculator = d -> d.batter().equals(you.players().getFirst())
                ? new BallResult(0, true, d.batter(), WicketType.BOWLED) : new BallResult(0, false, d.batter(), null);
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST,
                MatchWeather.NEUTRAL.withStoppages(List.of(new Stoppage(Stoppage.Cause.RAIN, 1, 449)))).id();
        setup.toss(client, id, landing);
        setup.startInnings(client, id, you.id(), them.id());
        MatchState stopped = state(service.handle(client, id, at(id), new MatchCommand.NextOver()));
        assertTrue(stopped.needsBatter());
        assertNull(stopped.intervalTitle(), "the over isn't finished, so no time has gone");

        assertInstanceOf(MatchService.Reply.InningsComplete.class,
                service.handle(client, id, at(id), new MatchCommand.NextBatter("You3", null)));

        assertTrue(matchRepository.getMatch(client, id).result().drawn());
    }

    @Test
    void rainThatTakesTheRestOfTheMatchEndsItInADraw() {
        long id = rainedOn(MatchType.TEST, new Stoppage(Stoppage.Cause.RAIN, 2, 448));
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));

        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You3")));

        Match match = matchRepository.getMatch(client, id);
        assertEquals(InningsStatus.COMPLETE, match.getLatestInnings().getStatus());
        assertTrue(match.result().drawn());
    }

    @Test
    void aDelayedLimitedOversInningsIsShorter() {
        long id = rainedOn(MatchType.TWENTY_OVER, new Stoppage(Stoppage.Cause.RAIN, 0, 15));

        assertEquals(5, matchRepository.getMatch(client, id).getLatestInnings().getMaxOvers());
    }

    @Test
    void aBowlerHurtInALeagueMatchBowlsNoMoreInIt() {
        long id = leagueMatch(new MatchFitness(Map.of(), Map.of("You2", 1.0)));
        setup.startInnings(client, id, them.id(), you.id());
        Player hurt = you.players().get(1);

        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));

        assertEquals(Set.of(hurt), service.match(client, id).injured());
        String refused = "You2 is injured and can't bowl again in this match";
        assertEquals(refused, refusal(service.handle(client, id, at(id), new MatchCommand.Bowl("You2"))));

        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        service.handle(client, id, at(id), new MatchCommand.Bowl("You3"));
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You4")));
        setup.startInnings(client, id, you.id(), them.id());
        service.handle(client, id, at(id), new MatchCommand.Declare());
        setup.startInnings(client, id, them.id(), you.id());

        assertEquals(Set.of(hurt), service.match(client, id).getLatestInnings().getUnfit(), "nor in a later innings");
        assertEquals(refused, refusal(service.handle(client, id, at(id), new MatchCommand.Bowl("You2"))));
    }

    @Test
    void injuriesLeaveASideSixFitBowlers() {
        Map<String, Double> certain = new HashMap<>();
        you.players().forEach(p -> certain.put(p.name(), 1.0));
        long id = leagueMatch(new MatchFitness(Map.of(), certain));
        setup.startInnings(client, id, them.id(), you.id());

        for (int i = 2; i <= 11; i++) {
            service.handle(client, id, at(id), new MatchCommand.Bowl("You" + i));
        }

        assertEquals(4, service.match(client, id).injured().size(), "ten bowlers, less the six the side keeps");
    }

    @Test
    void aMatchWithoutInjuriesHurtsNobody() {
        long id = leagueMatch(MatchFitness.NONE);
        setup.startInnings(client, id, them.id(), you.id());

        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));

        assertEquals(Set.of(), service.match(client, id).injured());
    }
}
