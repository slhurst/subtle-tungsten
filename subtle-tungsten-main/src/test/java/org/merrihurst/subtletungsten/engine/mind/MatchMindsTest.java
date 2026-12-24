package org.merrihurst.subtletungsten.engine.mind;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.engine.TargetChooser;
import org.merrihurst.subtletungsten.engine.BowlingSituation;
import org.merrihurst.subtletungsten.engine.BowlingPlan;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.OverOutcome;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.TestCaptains;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.NEUTRAL;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class MatchMindsTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Captain battingCaptain = new RulebookCaptain();
    private final Captain bowlingCaptain = new RulebookCaptain();

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1));
    }

    private MatchMinds minds(Innings innings, MatchStage stage) {
        return MatchMinds.of(innings, stage, battingCaptain, bowlingCaptain);
    }

    private Player batter(int number) {
        return batting.players().get(number - 1);
    }

    @Test
    void eachSideHasItsOwnCaptain() {
        MatchMinds minds = minds(innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build(),
                MatchStage.NO_MATCH);

        assertSame(batting, minds.batting().team());
        assertSame(bowling, minds.bowling().team());
        assertSame(battingCaptain, minds.batting().captain());
        assertSame(bowlingCaptain, minds.bowling().captain());
        assertSame(battingCaptain, minds.sideOf(Appeal.Side.BATTING).captain());
        assertSame(bowlingCaptain, minds.sideOf(Appeal.Side.BOWLING).captain());
    }

    @Test
    void aNameOnBothSidesFindsTheBatter() {
        // Players are equal by name, so a bowler who shares a batter's name can't be told apart from them
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        players.add(Players.named(batter(1).name()).bowling(90).keeper().build());
        players.addAll(bowling.players().subList(1, 11));
        Team namesake = new Team(players.build(), "Namesake", 3);
        MatchMinds minds = MatchMinds.of(innings(batting, namesake, MatchType.TEST).overs(1).inProgress().build(),
                MatchStage.NO_MATCH, battingCaptain, bowlingCaptain);

        assertSame(batter(1), minds.mind(namesake.players().getFirst()).player());
    }

    @Test
    void findsAMindOnEitherSide() {
        MatchMinds minds = minds(innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build(),
                MatchStage.NO_MATCH);

        assertSame(batter(1), minds.mind(batter(1)).player());
        assertSame(bowling.players().getLast(), minds.mind(bowling.players().getLast()).player());
        Player outsider = Players.player("Outsider");
        assertThrows(IllegalArgumentException.class, () -> minds.mind(outsider));
    }

    @Test
    void battersRememberTheirInningsFromTheScorecard() {
        // Ten dots to the first opener, then the batters change ends and the second hits a 6 and a 4
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(10).overs(2).inProgress().build();

        MatchMinds minds = minds(innings, MatchStage.NO_MATCH);

        assertEquals(new BatterState(6, 6, 0), minds.mind(batter(1)).batterState());
        assertEquals(new BatterState(6, 6, 10), minds.mind(batter(2)).batterState());
        assertEquals(BatterState.NEW, minds.mind(batter(3)).batterState());
    }

    @Test
    void everyoneFeelsThePressureOfTheInningsSoFar() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(3).inProgress().build();
        Pressure expected = Pressure.of(innings.getOvers().stream().flatMap(o -> o.ballResults().stream()).toList());

        MatchMinds minds = minds(innings, MatchStage.NO_MATCH);

        assertEquals(new Pressure(18, 18), expected);
        minds.batting().minds().forEach(m -> assertEquals(expected, m.pressure()));
        minds.bowling().minds().forEach(m -> assertEquals(expected, m.pressure()));
    }

    @Test
    void countsTheOverInProgress() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build();
        innings.setPartOver(new PartOver(bowling.players().get(9),
                ImmutableList.of(new BallResult(1, false, batter(2), null)), batter(1), batter(2)));

        MatchMinds minds = minds(innings, MatchStage.NO_MATCH);

        assertEquals(new BatterState(1, 1, 1), minds.mind(batter(2)).batterState());
        assertEquals(new Pressure(0, 7), minds.mind(batter(1)).pressure());
    }

    @Test
    void theLatestBreakUnsettlesTheBatters() {
        // Lunch falls after 30 overs, and two more have been bowled since, one to each opener
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(32).inProgress().build();
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(new Workload(ImmutableMap.of(), 0, 30));

        MatchMinds minds = minds(innings, stage);

        assertEquals(new BatterState(96, 6, 0), minds.mind(batter(1)).batterState());
        assertEquals(new BatterState(96, 6, 0), minds.mind(batter(2)).batterState());
    }

    @Test
    void aBreakAfterTheLatestOverUnsettlesTheBattersBeforeTheNextBall() {
        // Lunch falls straight after the 32nd over, and the 33rd hasn't started
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(32).inProgress().build();
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(new Workload(ImmutableMap.of(), 0, 32));

        MatchMinds minds = minds(innings, stage);

        assertEquals(0, minds.mind(batter(1)).batterState().ballsSinceBreak());
        assertEquals(0, minds.mind(batter(2)).batterState().ballsSinceBreak());
    }

    @Test
    void theOverInProgressCountsFromTheBreakBeforeIt() {
        // Lunch falls after 30 overs, and the opener has faced two balls of the 31st since
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(30).inProgress().build();
        innings.setPartOver(new PartOver(bowling.players().get(9), ImmutableList.of(
                new BallResult(0, false, batter(1), null), new BallResult(4, false, batter(1), null)),
                batter(1), batter(2)));
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(new Workload(ImmutableMap.of(), 0, 30));

        MatchMinds minds = minds(innings, stage);

        assertEquals(new BatterState(92, 2, 4), minds.mind(batter(1)).batterState());
        assertEquals(new BatterState(90, 0, 0), minds.mind(batter(2)).batterState());
    }

    @Test
    void theBatterWhoComesInAfterAWicketStartsNew() {
        // Eleven dots, then the striker is bowled with the last ball of the second over
        Innings innings = innings(batting, bowling, MatchType.TEST).wickets(1).overs(2).inProgress().build();
        BallResult wicket = innings.getOvers().getLast().ballResults().getLast();
        assertTrue(wicket.wicket());

        MatchMinds minds = minds(innings, MatchStage.NO_MATCH);

        assertEquals(new BatterState(6, 6, 0), minds.mind(wicket.batter()).batterState());
        assertEquals(BatterState.NEW, minds.mind(batter(3)).batterState());
        assertEquals(new Pressure(12, 0, 0, 1), minds.mind(batter(3)).pressure(), "the partnership starts again");
    }

    @Test
    void theOverBeingBowledCountsRatherThanTheInnings() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build();
        innings.setPartOver(new PartOver(bowling.players().get(9),
                ImmutableList.of(new BallResult(1, false, batter(2), null)), batter(1), batter(2)));
        PartOver current = new PartOver(bowling.players().get(9),
                ImmutableList.of(new BallResult(4, false, batter(2), null)), batter(2), batter(1));

        MatchMinds minds = MatchMinds.of(innings, current, Workload.NONE, battingCaptain, bowlingCaptain);

        assertEquals(new BatterState(1, 1, 4), minds.mind(batter(2)).batterState());
    }

    /**
     * Balls that depend only on how many have been bowled: a wicket every 23rd, a four every 5th, a wide every 7th
     * and a single every 3rd, and otherwise a dot.
     */
    private static BallCalculator countingBalls() {
        int[] bowled = {0};
        return d -> {
            int ball = ++bowled[0];
            if (ball % 23 == 0) {
                return new BallResult(0, true, d.batter(), WicketType.BOWLED);
            }
            if (ball % 7 == 0 && ball % 5 != 0) {
                return new BallResult(1, false, d.batter(), null, null, Extra.WIDE);
            }
            return new BallResult(ball % 5 == 0 ? 4 : ball % 3 == 0 ? 1 : 0, false, d.batter(), null);
        };
    }

    @Test
    void catchingUpCountsAsTheScorecardCountDid() {
        // Recorded from the count InningsCalculator made from the scorecard before minds replaced it: eight overs
        // with a break every four, and a wicket every 23rd ball, a four every 5th and a single every 3rd
        int[] bowled = {0};
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(d -> {
            int ball = ++bowled[0];
            if (ball % 23 == 0) {
                return new BallResult(0, true, d.batter(), WicketType.BOWLED);
            }
            return new BallResult(ball % 5 == 0 ? 4 : ball % 3 == 0 ? 1 : 0, false, d.batter(), null);
        }));
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(workload);
        for (int over = 0; over < 8; over++) {
            calculator.calculateNextOver(innings, bowling.players().get(9 + over % 2), TestCaptains.COMPUTER,
                    PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
        }

        MatchMinds afterEight = minds(innings, stage);
        assertEquals(new BatterState(24, 0, 26), afterEight.mind(batter(1)).batterState());
        assertEquals(new BatterState(8, 0, 6), afterEight.mind(batter(2)).batterState());
        assertEquals(new BatterState(14, 0, 16), afterEight.mind(batter(3)).batterState());
        assertEquals(new BatterState(2, 0, 1), afterEight.mind(batter(4)).batterState());
        assertEquals(BatterState.NEW, afterEight.mind(batter(5)).batterState());
        assertEquals(new Pressure(0, 2, 0, 1), afterEight.mind(batter(1)).pressure());

        for (int over = 8; over < 10; over++) {
            calculator.calculateNextOver(innings, bowling.players().get(9 + over % 2), TestCaptains.COMPUTER,
                    PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
        }

        MatchMinds afterTen = minds(innings, stage);
        assertEquals(new BatterState(30, 6, 32), afterTen.mind(batter(1)).batterState());
        assertEquals(new BatterState(8, 0, 6), afterTen.mind(batter(2)).batterState());
        assertEquals(new BatterState(14, 0, 16), afterTen.mind(batter(3)).batterState());
        assertEquals(new BatterState(8, 6, 10), afterTen.mind(batter(4)).batterState());
        assertEquals(new Pressure(0, 14, 0, 1), afterTen.mind(batter(1)).pressure());
    }

    /**
     * How {@code InningsCalculator} counted a batter's innings from the scorecard before minds replaced it, kept as
     * the yardstick that minds must match, so that the balls are drawn exactly as they were.
     */
    private static BatterState scorecardCount(Innings innings, PartOver current, Player batter, Workload workload) {
        List<List<BallResult>> overs = new ArrayList<>();
        innings.getOvers().forEach(o -> overs.add(o.ballResults()));
        overs.add(current == null ? List.of() : current.balls());
        int oversBeforeBreak = workload.oversBeforeLatestBreak(innings.getOvers().size());
        BatterState state = BatterState.NEW;
        for (int i = 0; i < overs.size(); i++) {
            if (i == oversBeforeBreak && i > 0) {
                state = state.afterBreak();
            }
            for (BallResult ball : overs.get(i)) {
                if (batter.equals(ball.batter())) {
                    state = state.after(ball);
                }
            }
        }
        return state;
    }

    /**
     * Checks every mind against the old scorecard count, and against minds that followed the innings ball by ball.
     */
    private void assertCaughtUp(Innings innings, PartOver current, Workload workload) {
        MatchMinds minds = MatchMinds.of(innings, current, workload, battingCaptain, bowlingCaptain);
        MatchMinds following = new MatchMinds(new SideMinds(batting, battingCaptain, p -> new PlayerMind(p, NEUTRAL, 0)),
                new SideMinds(bowling, bowlingCaptain, p -> new PlayerMind(p, NEUTRAL, 0)));
        int oversBeforeBreak = workload.oversBeforeLatestBreak(innings.getOvers().size());
        List<BallResult> balls = new ArrayList<>();
        for (int i = 0; i < innings.getOvers().size(); i++) {
            if (i == oversBeforeBreak && i > 0) {
                following.observeBreak();
            }
            innings.getOvers().get(i).ballResults().forEach(following::observe);
            balls.addAll(innings.getOvers().get(i).ballResults());
        }
        if (oversBeforeBreak == innings.getOvers().size() && oversBeforeBreak > 0) {
            following.observeBreak();
        }
        if (current != null) {
            current.balls().forEach(following::observe);
            balls.addAll(current.balls());
        }
        for (Player player : batting.players()) {
            assertEquals(scorecardCount(innings, current, player, workload), minds.mind(player).batterState());
            assertEquals(following.mind(player).batterState(), minds.mind(player).batterState());
        }
        Pressure pressure = Pressure.of(balls);
        minds.batting().minds().forEach(m -> assertEquals(pressure, m.pressure()));
        minds.bowling().minds().forEach(m -> assertEquals(pressure, m.pressure()));
        assertEquals(following.mind(batter(1)).pressure(), pressure);
    }

    @Test
    void catchingUpMatchesTheScorecardCountWhereverTheBreaksFall() {
        // Sessions of 1 to 7 overs, starting at different points of the day, so breaks fall within the innings and
        // straight after its latest over. Batters are chosen, so the over stops part way at each wicket
        for (int session = 1; session <= 7; session++) {
            for (int start = 0; start < session; start++) {
                Workload workload = new Workload(ImmutableMap.of(), start, session);
                InningsCalculator calculator = new InningsCalculator(new OverCalculator(countingBalls()));
                Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
                for (int over = 0; over < 30 && innings.getStatus() != InningsStatus.COMPLETE; over++) {
                    assertCaughtUp(innings, null, workload);
                    OverOutcome outcome = calculator.calculateNextOver(innings, bowling.players().get(9 + over % 2),
                            TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
                    while (outcome instanceof OverOutcome.NeedsBatter(PartOver stopped)) {
                        assertCaughtUp(innings, stopped, workload);
                        outcome = calculator.sendInBatter(innings, innings.yetToBat().getLast(), null,
                                TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
                    }
                }
            }
        }
    }

    private void assertFollows(MatchMinds.Following following, Innings innings, PartOver current, Workload workload) {
        MatchMinds read = MatchMinds.of(innings, current, workload, battingCaptain, bowlingCaptain);
        MatchMinds followed = MatchMinds.of(innings, current, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        for (Team team : List.of(batting, bowling)) {
            for (Player player : team.players()) {
                String who = player.name() + " after " + innings.getOvers().size() + " overs";
                assertEquals(read.mind(player).batterState(), followed.mind(player).batterState(), who);
                assertEquals(read.mind(player).pressure(), followed.mind(player).pressure(), who);
                assertEquals(read.mind(player).fatigue(), followed.mind(player).fatigue(), who);
                assertEquals(read.mind(player).intent(), followed.mind(player).intent(), who);
                assertEquals(read.mind(player).bowlingRatingLost(), followed.mind(player).bowlingRatingLost(), who);
                assertEquals(read.mind(player).bowledLately(), followed.mind(player).bowledLately(), who);
            }
        }
    }

    @Test
    void followingAnInningsGivesTheMindsThatReadingAllOfItDoesWhereverTheBreaksFall() {
        for (int session = 1; session <= 7; session++) {
            for (int start = 0; start < session; start++) {
                Workload workload = new Workload(ImmutableMap.of(), start, session);
                InningsCalculator calculator = new InningsCalculator(new OverCalculator(countingBalls()));
                Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
                MatchMinds.Following following = new MatchMinds.Following();
                for (int over = 0; over < 30 && innings.getStatus() != InningsStatus.COMPLETE; over++) {
                    assertFollows(following, innings, null, workload);
                    OverOutcome outcome = calculator.calculateNextOver(innings, bowling.players().get(9 + over % 2),
                            TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
                    while (outcome instanceof OverOutcome.NeedsBatter(PartOver stopped)) {
                        assertFollows(following, innings, stopped, workload);
                        outcome = calculator.sendInBatter(innings, innings.yetToBat().getLast(), null,
                                TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
                    }
                }
                assertFollows(following, innings, null, workload);
            }
        }
    }

    @Test
    void followingAnInningsWithRetirementsGivesTheMindsThatReadingAllOfItDoes() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 7);
        Player reserve = Players.player("Reserve");
        Player another = Players.player("Another");
        // Batters retire hurt often, in every way, and the concussed are replaced
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(countingBalls(), Fielding.unseeded(),
                Umpiring.perfect(), Delivering.unseeded(), Strokeplay.unseeded(),
                Knocks.seeded(new SplittableRandom(3))))
                .knocking(0.15)
                .replacingFrom(new Reserves(Map.of(batting.id(), List.of(reserve, another))));
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        MatchMinds.Following following = new MatchMinds.Following();
        for (int over = 0; over < 40 && innings.getStatus() != InningsStatus.COMPLETE; over++) {
            assertFollowsAsTheSidesStand(following, innings, null, workload);
            OverOutcome outcome = calculator.calculateNextOver(innings, bowling.players().get(9 + over % 2),
                    TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
            while (outcome instanceof OverOutcome.NeedsBatter || outcome instanceof OverOutcome.NeedsReplacement) {
                PartOver stopped = innings.getPartOver();
                assertFollowsAsTheSidesStand(following, innings, stopped, workload);
                outcome = outcome instanceof OverOutcome.NeedsReplacement
                        ? calculator.replaceConcussed(innings, reserve, TestCaptains.USER_BATTING,
                        PitchAttributes.MIDWAY, workload, Weather.NEUTRAL)
                        : calculator.sendInBatter(innings, innings.yetToBat().getLast(), null,
                        TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, workload, Weather.NEUTRAL);
            }
        }
        assertFollowsAsTheSidesStand(following, innings, null, workload);
        assertTrue(innings.getBattingTeam().players().contains(reserve), "the test needs a replacement");
        assertTrue(innings.getOvers().stream().flatMap(o -> o.ballResults().stream())
                .anyMatch(b -> b.retired() != null && b.retired().injury().resumes()), "and a knock");
    }

    private void assertFollowsAsTheSidesStand(MatchMinds.Following following, Innings innings, PartOver current,
                                              Workload workload) {
        MatchMinds read = MatchMinds.of(innings, current, workload, battingCaptain, bowlingCaptain);
        MatchMinds followed = MatchMinds.of(innings, current, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        for (Team team : List.of(innings.battingSide(current), bowling)) {
            for (Player player : team.players()) {
                String who = player.name() + " after " + innings.getOvers().size() + " overs";
                assertEquals(read.mind(player).batterState(), followed.mind(player).batterState(), who);
                assertEquals(read.mind(player).pressure(), followed.mind(player).pressure(), who);
                assertEquals(read.mind(player).fatigue(), followed.mind(player).fatigue(), who);
                assertEquals(read.mind(player).intent(), followed.mind(player).intent(), who);
            }
        }
    }

    @Test
    void anInningsKeepsItsMindsWhichForgetWhatTheyWereShown() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build();
        MatchMinds.Following following = new MatchMinds.Following();
        MatchMinds first = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        // What an over does to its minds, and an instruction from the captain, before they're asked for again
        Player striker = batter(1);
        for (int ball = 0; ball < 6; ball++) {
            first.observe(new BallResult(0, false, striker, null));
        }
        first.observeBreak();
        innings.setAggression(striker, ATTACK);
        // One for a player in the field too, who keeps it for when they bat
        Player bowler = bowling.players().getLast();
        innings.setAggression(bowler, ATTACK);

        assertFollows(following, innings, null, workload);
        assertEquals(ATTACK, first.mind(bowler).intent());
        assertSame(first, MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following));
        assertEquals(ATTACK, first.mind(striker).intent());
    }

    @Test
    void anInningsWithOtherCaptainsOrAtAnotherGroundGetsNewMinds() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build();
        MatchMinds.Following following = new MatchMinds.Following();
        MatchMinds first = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);

        Captain other = new RulebookCaptain();
        MatchMinds captained = MatchMinds.of(innings, null, workload, other, bowlingCaptain, OptionalLong.empty(),
                following);
        assertNotSame(first, captained);
        assertSame(other, captained.batting().captain());
        MatchMinds atHome = MatchMinds.of(innings, null, workload, other, bowlingCaptain,
                OptionalLong.of(bowling.id()), following);
        Player bowler = bowling.players().getLast();
        assertEquals(-MatchMinds.homeEdge(MatchType.TEST), atHome.mind(bowler).bowlingRatingLost()
                - captained.mind(bowler).bowlingRatingLost(), 1e-12, "the home bowlers know their ground");
        MatchMinds another = MatchMinds.of(innings(batting, bowling, MatchType.TEST).overs(2).inProgress().build(),
                null, workload, other, bowlingCaptain, OptionalLong.of(bowling.id()), following);
        assertNotSame(atHome, another);
    }

    @Test
    void aFollowerShownAnotherInningsStartsAgain() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        MatchMinds.Following following = new MatchMinds.Following();
        assertFollows(following, innings(batting, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build(),
                null, workload);

        assertFollows(following, innings(batting, bowling, MatchType.TEST).runs(7).overs(9).inProgress().build(),
                null, workload);
        assertFollows(following, innings(batting, bowling, MatchType.TEST).overs(2).inProgress().build(), null,
                workload);
    }

    @Test
    void aFollowerShownBreaksThatFallElsewhereStartsAgain() {
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build();
        MatchMinds.Following following = new MatchMinds.Following();
        // A break after every fourth over, then one after every ninth: the earlier breaks are no longer breaks
        assertFollows(following, innings, null, new Workload(ImmutableMap.of(), 0, 4));

        assertFollows(following, innings, null, new Workload(ImmutableMap.of(), 0, 30));
        assertFollows(following, innings, null, new Workload(ImmutableMap.of(), 0, 3));
    }

    @Test
    void anInningsPlayedWithAFollowerIsBowledAsOneWithout() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        Innings plain = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        Innings followed = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(countingBalls()));
        InningsCalculator following = new InningsCalculator(new OverCalculator(countingBalls()))
                .following(new MatchMinds.Following());
        for (int over = 0; over < 12; over++) {
            Player bowler = bowling.players().get(9 + over % 2);
            calculator.calculateNextOver(plain, bowler, TestCaptains.COMPUTER, PitchAttributes.MIDWAY, workload,
                    Weather.NEUTRAL);
            following.calculateNextOver(followed, bowler, TestCaptains.COMPUTER, PitchAttributes.MIDWAY, workload,
                    Weather.NEUTRAL);
        }

        assertEquals(plain.getOvers(), followed.getOvers());
    }

    @Test
    void aBowlerRemembersWhatTheyBowledLatelyWhetherFollowedOrNot() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 30);
        MatchMinds.Following following = new MatchMinds.Following();
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        Player bowler = bowling.players().getLast();
        PitchSpot spot = new PitchSpot(5, 0);
        BallResult arm = new BallResult(0, false, batter(1), null).withNonStriker(batter(2))
                .withTrajectory(new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE,
                        new Variation(Variation.Kind.ARM_BALL, false)));
        BallResult unmodelled = new BallResult(0, false, batter(1), null).withNonStriker(batter(2));
        innings.addOver(new Over(bowler, ImmutableList.of(arm, unmodelled, arm, unmodelled, unmodelled, unmodelled),
                batter(2), batter(1)));
        assertFollows(following, innings, null, workload);
        PartOver current = new PartOver(bowler, ImmutableList.of(arm), batter(1), batter(2));
        assertFollows(following, innings, current, workload);

        MatchMinds minds = MatchMinds.of(innings, current, workload, battingCaptain, bowlingCaptain);
        assertEquals(3, minds.mind(bowler).bowledLately().count(Variation.Kind.ARM_BALL));
        assertEquals(RecentBalls.NONE, minds.mind(bowling.players().getFirst()).bowledLately());
        minds.mind(bowler).observeBowled(arm);
        assertEquals(4, minds.mind(bowler).bowledLately().count(Variation.Kind.ARM_BALL));
    }

    @Test
    void bowlersFeelTheirWorkload() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(12).inProgress().build();
        Workload workload = Workload.NONE;

        MatchMinds minds = minds(innings, MatchStage.NO_MATCH.withWorkload(workload));

        Player opening = bowling.players().getLast();
        double fatigue = minds.mind(opening).fatigue();
        assertEquals(workload.ratingCost(opening, innings.getOvers()), fatigue);
        assertTrue(fatigue > 0, "six overs in a row tire a bowler");
        assertEquals(0, minds.mind(bowling.players().getFirst()).fatigue(), "one who hasn't bowled is fresh");
        minds.batting().minds().forEach(m -> assertEquals(0, m.fatigue()));
    }

    @Test
    void battersIntendWhatTheirCaptainSaid() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build();
        innings.setAggression(batter(1), ATTACK);

        MatchMinds minds = minds(innings, MatchStage.NO_MATCH);

        assertEquals(ATTACK, minds.mind(batter(1)).intent());
        assertEquals(NEUTRAL, minds.mind(batter(2)).intent());
    }

    @Test
    void bothSidesSeeEachBallAndBreak() {
        MatchMinds minds = minds(innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build(),
                MatchStage.NO_MATCH);

        minds.observe(new BallResult(4, false, batter(2), null));
        minds.observeBreak();

        assertEquals(new BatterState(1, 0, 4), minds.mind(batter(2)).batterState());
        assertEquals(new Pressure(0, 7), minds.mind(bowling.players().getLast()).pressure());
        assertEquals(new BatterState(6, 0, 0), minds.mind(batter(1)).batterState());
    }

    @Test
    void sidesAreNeeded() {
        SideMinds side = new SideMinds(batting, battingCaptain, p -> new PlayerMind(p, NEUTRAL, 0));

        assertThrows(NullPointerException.class, () -> new MatchMinds(null, side));
        assertThrows(NullPointerException.class, () -> new MatchMinds(side, null));
    }

    @Test
    void homeBowlersBowlBetterAndVisitorsWorse() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(2).inProgress().build();
        Player bowler = bowling.players().get(10);
        Player batter = batter(1);

        MatchMinds bowlingAtHome = MatchMinds.of(innings, null, Workload.NONE, battingCaptain, bowlingCaptain,
                OptionalLong.of(bowling.id()));
        MatchMinds battingAtHome = MatchMinds.of(innings, null, Workload.NONE, battingCaptain, bowlingCaptain,
                OptionalLong.of(batting.id()));

        assertEquals(-MatchMinds.homeEdge(MatchType.TEST), bowlingAtHome.mind(bowler).bowlingRatingLost());
        assertEquals(MatchMinds.homeEdge(MatchType.TEST), battingAtHome.mind(bowler).bowlingRatingLost());
        // The batting side's minds know the ground as well, should they bowl in the next innings
        assertEquals(MatchMinds.homeEdge(MatchType.TEST), bowlingAtHome.mind(batter).bowlingRatingLost());
    }

    @Test
    void aGroundThatsNeitherSidesChangesNothing() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(2).inProgress().build();
        Player bowler = bowling.players().get(10);
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);

        PlayerMind neutral = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain).mind(bowler);
        PlayerMind elsewhere = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.of(99)).mind(bowler);

        assertEquals(neutral.fatigue(), neutral.bowlingRatingLost());
        assertEquals(neutral.fatigue(), elsewhere.bowlingRatingLost());
        PlayerMind batter = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.of(99)).mind(batter(1));
        assertEquals(0, batter.bowlingRatingLost(), "nor the side batting");
    }

    @Test
    void eachPlayerFeelsTheirOwnNervesWhetherFollowedOrNot() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build();
        Player bowler = bowling.players().getLast();
        Map<String, Double> nerves = Map.of(batter(1).name(), 0.1, bowler.name(), 0.05);
        MatchMinds.Following following = new MatchMinds.Following();
        MatchMinds calm = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        for (MatchMinds minds : List.of(
                MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain, OptionalLong.empty(), nerves,
                        null),
                MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain, OptionalLong.empty(), nerves,
                        following))) {
            assertEquals(0.1, minds.mind(batter(1)).pressure().nerves());
            assertEquals(0, minds.mind(batter(2)).pressure().nerves());
            assertEquals(0.05, minds.mind(bowler).nerves());
        }
        // Nerves that change are new minds, as the captains and the ground are
        MatchMinds again = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        assertNotSame(calm, again);
        assertEquals(0, again.mind(batter(1)).pressure().nerves());
    }

    @Test
    void eachPlayerBringsTheirOwnConfidenceWhetherFollowedOrNot() {
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build();
        Player bowler = bowling.players().getLast();
        Map<String, Double> confidence = Map.of(batter(1).name(), 0.6, bowler.name(), -0.3);
        MatchMinds.Following following = new MatchMinds.Following();
        MatchMinds unsure = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        for (MatchMinds minds : List.of(
                MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain, OptionalLong.empty(), Map.of(),
                        confidence, null),
                MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain, OptionalLong.empty(), Map.of(),
                        confidence, following))) {
            assertEquals(0.6, minds.mind(batter(1)).confidence());
            assertEquals(0, minds.mind(batter(2)).confidence());
            assertEquals(-0.3, minds.mind(bowler).confidence());
            assertNotSame(unsure, minds);
        }
        // Confidence that changes is new minds, as nerves are
        MatchMinds again = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                OptionalLong.empty(), following);
        assertEquals(0, again.mind(batter(1)).confidence());
    }

    @Test
    void eachPlayerPlaysUnderTheirSidesCaptainWhetherFollowedOrNot() {
        Team captained = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.bowling(40 + i).keeper(i == 1)
                .captaincy(i == 2 ? 100 : 50, 50));
        Team withCaptain = captained.captainedBy(captained.players().get(1));
        Workload workload = new Workload(ImmutableMap.of(), 0, 4);
        Innings innings = innings(withCaptain, bowling, MatchType.TEST).runs(40).overs(9).inProgress().build();
        for (MatchMinds.Following following : java.util.Arrays.asList(null, new MatchMinds.Following())) {
            MatchMinds minds = MatchMinds.of(innings, null, workload, battingCaptain, bowlingCaptain,
                    OptionalLong.empty(), Map.of(), Map.of(), following);
            assertEquals(Captaincy.lift(withCaptain, withCaptain.players().getFirst()),
                    minds.mind(withCaptain.players().getFirst()).lift());
            assertTrue(minds.mind(withCaptain.players().getFirst()).lift() > 0);
            // The bowling side has no captain, so nobody in it is lifted
            bowling.players().forEach(p -> assertEquals(0, minds.mind(p).lift()));
        }
    }

    @Test
    void aBowlerRemembersWhomTheyHaveGotOutWhetherOrNotTheMindsFollowTheInnings() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(1).inProgress().build();
        Player bowler = bowling.players().get(5);
        Player striker = batter(3);
        HeadToHead history = new HeadToHead(Map.of(striker.name(), Map.of(bowler.name(), new Dismissals(3, 3))));
        BowlingSituation situation = BowlingSituation.of(bowler, striker);
        BowlingPlan usual = minds(innings, MatchStage.NO_MATCH).mind(bowler).plan(situation);

        for (MatchMinds.Following following : new MatchMinds.Following[]{null, new MatchMinds.Following()}) {
            MatchMinds minds = MatchMinds.of(innings, null, Workload.NONE, battingCaptain, bowlingCaptain,
                    OptionalLong.empty(), Map.of(), Map.of(), history, following);
            BowlingPlan plan = minds.mind(bowler).plan(situation);

            assertEquals(TargetChooser.choose(situation.withHistory(new Dismissals(3, 3))), plan);
            assertNotEquals(usual, plan);
        }
    }

    @Test
    void aBatterIsJudgedByWhereTheyCameInWhetherFollowedOrNot() {
        // Everyone would rather open, so only the openers are in their place
        Team openers = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.bowling(40 + i).keeper(i == 1)
                .prefers(BattingRole.OPENER, BattingPreference.MOST));
        // Each wicket bowls the striker, and the next in the order comes in, so the first five bat in order
        Innings innings = innings(openers, bowling, MatchType.TEST).runs(10).wickets(3).overs(5).inProgress()
                .build();
        for (MatchMinds.Following following : java.util.Arrays.asList(null, new MatchMinds.Following())) {
            MatchMinds minds = MatchMinds.of(innings, null, Workload.NONE, battingCaptain, bowlingCaptain,
                    OptionalLong.empty(), Map.of(), Map.of(), following);
            for (int i = 0; i < openers.players().size(); i++) {
                Player player = openers.players().get(i);
                // Those yet to come in are judged where the next in will bat, which is sixth
                int position = Math.min(i + 1, 6);
                assertEquals(player.preference().ratingPoints(position), minds.mind(player).roleFit(),
                        player.name());
            }
            assertEquals(BattingPreference.IN_ROLE_POINTS, minds.mind(openers.players().getFirst()).roleFit());
            // Nobody bowling minds where they bat, and their own preferences wouldn't count while they bowl
            bowling.players().forEach(p -> assertEquals(0, minds.mind(p).roleFit()));
        }
    }

    @Test
    void followingAnInningsFindsEachBattersPlaceAsReadingItDoes() {
        Team mixed = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.bowling(40 + i).keeper(i == 1)
                .prefers(BattingRole.values()[i % 4], 9 * i));
        Innings played = innings(mixed, bowling, MatchType.TEST).runs(30).wickets(6).overs(12).inProgress()
                .build();
        // Played over by over, as a simulator follows it
        Innings sofar = new Innings(bowling, mixed, _ -> false, MatchType.TEST);
        MatchMinds.Following following = new MatchMinds.Following();
        for (int overs = 0; overs <= played.getOvers().size(); overs++) {
            if (overs > 0) {
                sofar.addOver(played.getOvers().get(overs - 1));
            }
            MatchMinds read = MatchMinds.of(sofar, null, Workload.NONE, battingCaptain, bowlingCaptain,
                    OptionalLong.empty(), Map.of(), Map.of(), null);
            MatchMinds followed = MatchMinds.of(sofar, null, Workload.NONE, battingCaptain, bowlingCaptain,
                    OptionalLong.empty(), Map.of(), Map.of(), following);
            for (Player player : mixed.players()) {
                assertEquals(read.mind(player).roleFit(), followed.mind(player).roleFit(),
                        player.name() + " after " + overs + " overs");
            }
        }
    }
}
