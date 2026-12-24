package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.NewBallRule.BallInUse;
import org.merrihurst.subtletungsten.engine.ball.BallCondition;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class NewBallRuleTest {

    private static final Team BATTING = team(1);
    private static final Team BOWLING = team(2);
    /** Wickets late in the first ball's life, a run out among them, and too few to reach the tail. */
    private static final Map<Integer, WicketType> SOME_WICKETS = Map.of(40, WicketType.CAUGHT, 78, WicketType.BOWLED,
            83, WicketType.RUN_OUT, 150, WicketType.LBW, 171, WicketType.BOWLED, 176, WicketType.CAUGHT);

    private static Team team(long id) {
        return Teams.numbered("Team " + id, id, id + "-");
    }

    /**
     * @param wickets how the wicket falls in each over that has one, counting overs from 1
     */
    private static BallInUse after(MatchType type, int overs, Map<Integer, WicketType> wickets) {
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, type);
        for (int over = 1; over <= overs; over++) {
            innings.addOver(over(over, wickets.get(over)));
        }
        return NewBallRule.ballFor(innings);
    }

    /**
     * @param wicket how a wicket falls to the over's first ball, or {@code null} for an over without one
     */
    private static Over over(int number, WicketType wicket) {
        Player striker = BATTING.players().get(0);
        List<BallResult> balls = new ArrayList<>();
        balls.add(new BallResult(0, wicket != null, striker, wicket));
        for (int i = 0; i < 5; i++) {
            balls.add(new BallResult(0, false, striker, null));
        }
        return new Over(BOWLING.players().get(9 + number % 2), ImmutableList.copyOf(balls), striker,
                BATTING.players().get(1));
    }

    @Test
    void anInningsFollowedOverByOverHasTheBallThatReadingAllOfItGives() {
        NewBallRule.Following following = new NewBallRule.Following();
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);

        for (int over = 1; over <= 260; over++) {
            innings.addOver(over(over, SOME_WICKETS.get(over)));
            assertEquals(NewBallRule.ballFor(innings), following.ballFor(innings), "after " + over + " overs");
            // Asked again before another over, as it is several times
            assertEquals(NewBallRule.ballFor(innings), following.ballFor(innings), "again after " + over + " overs");
        }
        assertEquals(3, following.ballFor(innings).earlierBalls());
    }

    @Test
    void shownOversThatDoNotCarryOnItStartsAgain() {
        NewBallRule.Following following = new NewBallRule.Following();
        Innings first = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);
        Innings second = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);
        for (int over = 1; over <= 90; over++) {
            first.addOver(over(over, SOME_WICKETS.get(over)));
            // As long, with no wickets, so only the overs themselves tell the two apart
            second.addOver(over(over, null));
        }
        assertEquals(NewBallRule.ballFor(first), following.ballFor(first));

        assertEquals(new BallInUse(10, 1), following.ballFor(second));
        // Fewer overs than it has counted, as a new innings has
        assertEquals(new BallInUse(79, 0), following.ballFor(MatchType.TEST, second.getOvers().subList(0, 79)));
        assertEquals(new BallInUse(0, 0), following.ballFor(new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST)));
        assertEquals(NewBallRule.ballFor(first), following.ballFor(first));
    }

    private static Innings bowled(int overs, Map<Integer, WicketType> wickets) {
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);
        for (int over = 1; over <= overs; over++) {
            innings.addOver(over(over, wickets.get(over)));
        }
        return innings;
    }

    /**
     * @param startElapsed how far into the match's time the innings started, which decides when its lights come on
     */
    private static Innings dayNight(int overs, Map<Integer, WicketType> wickets, int startElapsed) {
        return bowled(overs, wickets).withDayNight(new DayNight(startElapsed, 90, List.of()));
    }

    @Test
    void aNewBallDueShortlyBeforeTheLightsIsKeptForThem() {
        // Twilight is 50 overs into a day of 90, so an innings that started at 50 has it at its 90th over
        assertEquals(new BallInUse(80, 0), NewBallRule.ballFor(dayNight(80, Map.of(), 50)));
        assertTrue(NewBallRule.waitsForLights(dayNight(80, Map.of(), 50)));
        assertFalse(NewBallRule.advises(dayNight(80, Map.of(), 50), new BallInUse(80, 0)));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(dayNight(90, Map.of(), 50)));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(dayNight(80, Map.of(), 0)), "too long to wait");
        assertFalse(NewBallRule.waitsForLights(bowled(80, Map.of())));
    }

    @Test
    void aNewBallDueUnderTheLightsIsTakenEvenIfTheOldOneIsWorking() {
        Map<Integer, WicketType> late = Map.of(78, WicketType.BOWLED);
        assertEquals(new BallInUse(80, 0), NewBallRule.ballFor(bowled(80, late)), "by day the rule keeps it");
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(dayNight(80, late, 65)));
    }

    @Test
    void anInningsWithEveningsFollowedOverByOverHasTheBallThatReadingAllOfItGives() {
        NewBallRule.Following following = new NewBallRule.Following();
        for (int overs = 1; overs <= 200; overs++) {
            Innings innings = dayNight(overs, SOME_WICKETS, 50);
            assertEquals(NewBallRule.ballFor(innings), following.ballFor(innings), "after " + overs + " overs");
        }
        Innings byDay = bowled(200, SOME_WICKETS);
        assertEquals(NewBallRule.ballFor(byDay), following.ballFor(byDay), "the same overs without evenings");
    }

    @Test
    void aCaptainWhoMissesEveryCallKeepsTheOldBallUntilNoCaptainWouldKeepItLonger() {
        NewBallRule.Judgement missesEverything = (_, _, _) -> true;

        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, Map.of())), "the rule takes it when due");
        assertEquals(new BallInUse(80, 0), NewBallRule.ballFor(bowled(80, Map.of()), missesEverything, false));
        assertEquals(new BallInUse(99, 0), NewBallRule.ballFor(bowled(99, Map.of()), missesEverything, false));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(100, Map.of()), missesEverything, false));
    }

    @Test
    void aCaptainWhoMissesTheCallTakesTheNewBallWhileTheOldOneIsStillTakingWickets() {
        Map<Integer, WicketType> late = Map.of(78, WicketType.BOWLED);
        NewBallRule.Judgement missesEverything = (_, _, _) -> true;

        assertEquals(new BallInUse(80, 0), NewBallRule.ballFor(bowled(80, late)), "the rule keeps it");
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, late), missesEverything, false));
    }

    @Test
    void theCallIsOnlyAskedAboutOnceTheNewBallIsDue() {
        List<Integer> asked = new ArrayList<>();
        NewBallRule.Judgement recording = (overs, _, _) -> {
            asked.add(overs.size());
            return false;
        };

        assertEquals(NewBallRule.ballFor(bowled(90, SOME_WICKETS)), NewBallRule.ballFor(bowled(90, SOME_WICKETS),
                recording, false));
        assertEquals(80, asked.getFirst());
        assertTrue(asked.stream().allMatch(overs -> overs >= 80 && overs <= 90));
    }

    @Test
    void anInningsFollowedOverByOverWithACaptainsJudgementHasTheBallThatReadingAllOfItGives() {
        // Misses now and then, by the overs and the score, as a captain's judgement does
        NewBallRule.Judgement now = (overs, runs, wickets) -> (overs.size() * 7 + runs + wickets) % 3 == 0;
        NewBallRule.Following following = new NewBallRule.Following();
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);
        for (int over = 1; over <= 260; over++) {
            innings.addOver(over(over, SOME_WICKETS.get(over)));
            assertEquals(NewBallRule.ballFor(innings, now, false), following.ballFor(innings, now, false), "after " + over);
        }
        // And starts again for another captain, whose calls may have been different all along
        assertEquals(NewBallRule.ballFor(innings), following.ballFor(innings));
    }

    @Test
    void aFollowerLeavesLimitedOversBallsAlone() {
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, MatchType.FIFTY_OVER);
        for (int over = 1; over <= 40; over++) {
            innings.addOver(over(over, null));
        }
        assertEquals(new BallInUse(20, 0), new NewBallRule.Following().ballFor(innings));
    }

    @Test
    void theNewBallIsTakenAsSoonAsItIsDueWhenTheOldOneIsDoingNothing() {
        assertEquals(new BallInUse(79, 0), after(MatchType.TEST, 79, Map.of()));
        assertEquals(new BallInUse(0, 1), after(MatchType.TEST, 80, Map.of()));
        assertEquals(new BallInUse(0, 2), after(MatchType.TEST, 160, Map.of()));
    }

    @Test
    void theOldBallIsKeptWhileItTakesWickets() {
        Map<Integer, WicketType> late = Map.of(78, WicketType.BOWLED);
        assertEquals(new BallInUse(83, 0), after(MatchType.TEST, 83, late));
        assertEquals(new BallInUse(0, 1), after(MatchType.TEST, 84, late));
    }

    @Test
    void aRunOutDoesNotKeepTheOldBallGoing() {
        assertEquals(new BallInUse(0, 1), after(MatchType.TEST, 80, Map.of(79, WicketType.RUN_OUT)));
    }

    @Test
    void theTailGetsTheNewBallAtOnce() {
        Map<Integer, WicketType> wickets = IntStream.rangeClosed(74, 80).boxed()
                .collect(java.util.stream.Collectors.toMap(i -> i, _ -> WicketType.BOWLED));
        assertEquals(new BallInUse(0, 1), after(MatchType.TEST, 80, wickets));
    }

    @Test
    void noBallIsKeptForEver() {
        Map<Integer, WicketType> wickets = Map.of(78, WicketType.BOWLED, 83, WicketType.BOWLED,
                88, WicketType.BOWLED, 93, WicketType.BOWLED, 98, WicketType.BOWLED);
        assertEquals(new BallInUse(99, 0), after(MatchType.TEST, 99, wickets));
        assertEquals(new BallInUse(0, 1), after(MatchType.TEST, 100, wickets));
    }

    @Test
    void limitedOversBallsAreNotTheCaptainsToChange() {
        assertEquals(new BallInUse(20, 0), after(MatchType.FIFTY_OVER, 40, Map.of()));
    }

    @Test
    void theConditionsSayWhenADueBallIsBeingHeldBack() {
        assertTrue(BallCondition.of(MatchType.TEST, 82, 0).detail().contains("the captain is keeping this one for now"));
        assertEquals("Second new ball", BallCondition.of(MatchType.TEST, 0, 1).name());
    }

    private static final Player SPINNER = Players.named("Spinner").batting(20)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build();

    /**
     * @param spin    the overs, counting from 1, bowled by a spinner; the rest are bowled by seamers
     * @param runs    the runs off each over
     * @param wickets how the wicket falls in each over that has one
     */
    private static Innings bowled(int overs, java.util.Set<Integer> spin, int runs, Map<Integer, WicketType> wickets) {
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);
        for (int number = 1; number <= overs; number++) {
            Over seam = over(number, wickets.get(number));
            List<BallResult> balls = new ArrayList<>(seam.ballResults());
            balls.set(1, new BallResult(runs, false, balls.get(1).batter(), null));
            innings.addOver(new Over(spin.contains(number) ? SPINNER : seam.bowler(), ImmutableList.copyOf(balls),
                    seam.nextOverStriker(), seam.nextOverNonStriker()));
        }
        return innings;
    }

    @Test
    void whereWearCountsTheOldBallIsKeptForLongerAfterASpinnersWicket() {
        java.util.Set<Integer> spin = java.util.Set.of(72);
        Map<Integer, WicketType> wicket = Map.of(72, WicketType.CAUGHT);

        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, spin, 4, wicket), NewBallRule.Judgement.RULEBOOK,
                false), "as calibrated, it's only a wicket");
        assertEquals(new BallInUse(83, 0), NewBallRule.ballFor(bowled(83, spin, 4, wicket),
                NewBallRule.Judgement.RULEBOOK, true));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(84, spin, 4, wicket),
                NewBallRule.Judgement.RULEBOOK, true));
    }

    @Test
    void whereWearCountsTheOldBallIsKeptWhileTheSpinnersHoldTheBatters() {
        java.util.Set<Integer> holding = java.util.Set.of(75, 76, 77, 79);
        java.util.Set<Integer> tooFew = java.util.Set.of(76, 77, 79);

        assertEquals(new BallInUse(80, 0), NewBallRule.ballFor(bowled(80, holding, 2, Map.of()),
                NewBallRule.Judgement.RULEBOOK, true));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, holding, 3, Map.of()),
                NewBallRule.Judgement.RULEBOOK, true), "too expensive");
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, tooFew, 2, Map.of()),
                NewBallRule.Judgement.RULEBOOK, true), "too few overs of spin");
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, holding, 2, Map.of()),
                NewBallRule.Judgement.RULEBOOK, false), "as calibrated");
    }

    @Test
    void theTailGetsTheNewBallEvenWithTheSpinnersOnTop() {
        Map<Integer, WicketType> wickets = IntStream.rangeClosed(66, 72).boxed()
                .collect(java.util.stream.Collectors.toMap(i -> i, _ -> WicketType.BOWLED));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(bowled(80, java.util.Set.of(72), 0, wickets),
                NewBallRule.Judgement.RULEBOOK, true));
    }

    @Test
    void aSideThatMakesItsOwnCallsKeepsTheOldBallUntilItTakesANewOne() {
        Innings innings = bowled(0, Map.of()).chooseNewBalls();
        for (int over = 1; over <= 130; over++) {
            innings.addOver(over(over, null));
        }
        assertEquals(new BallInUse(130, 0), NewBallRule.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true));

        innings.takeNewBall();
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true));
        innings.addOver(over(131, null));
        assertEquals(new BallInUse(1, 1), NewBallRule.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true));
    }

    @Test
    void aCopyThatTheComputerPlaysOnHasItsBallsTakenByTheRuleFromThere() {
        Innings innings = bowled(0, Map.of()).chooseNewBalls();
        for (int over = 1; over <= 85; over++) {
            innings.addOver(over(over, null));
        }
        Innings copy = innings.copyAt(85, null, _ -> false);
        assertEquals(new BallInUse(85, 0), NewBallRule.ballFor(copy, NewBallRule.Judgement.RULEBOOK, true));

        copy.addOver(over(86, null));
        assertEquals(new BallInUse(0, 1), NewBallRule.ballFor(copy, NewBallRule.Judgement.RULEBOOK, true));
        innings.addOver(over(86, null));
        assertEquals(new BallInUse(86, 0), NewBallRule.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true));
    }

    @Test
    void anInningsWithItsOwnCallsFollowedOverByOverHasTheBallThatReadingAllOfItGives() {
        NewBallRule.Following following = new NewBallRule.Following();
        Innings innings = bowled(0, Map.of()).chooseNewBalls();
        for (int over = 1; over <= 200; over++) {
            innings.addOver(over(over, SOME_WICKETS.get(over)));
            if (over % 90 == 0) {
                innings.takeNewBall();
            }
            assertEquals(NewBallRule.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true),
                    following.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true), "after " + over);
        }
        assertEquals(new BallInUse(20, 2), following.ballFor(innings, NewBallRule.Judgement.RULEBOOK, true));
    }

    @Test
    void theRuleAdvisesANewBallOnlyOnceOneIsDueAndTheOldOneIsDoingNothing() {
        Innings innings = bowled(0, Map.of()).chooseNewBalls();
        for (int over = 1; over <= 79; over++) {
            innings.addOver(over(over, null));
        }
        assertFalse(NewBallRule.advises(innings, new BallInUse(79, 0)));
        innings.addOver(over(80, null));
        assertTrue(NewBallRule.advises(innings, new BallInUse(80, 0)));
        assertFalse(NewBallRule.advises(bowled(80, Map.of(78, WicketType.BOWLED)), new BallInUse(80, 0)),
                "it's taking wickets");
        assertFalse(NewBallRule.advises(bowled(80, java.util.Set.of(72), 4, Map.of(72, WicketType.CAUGHT)),
                new BallInUse(80, 0)), "the spinners are on top");
        assertTrue(NewBallRule.advises(bowled(100, Map.of(98, WicketType.BOWLED)), new BallInUse(100, 0)),
                "it's as old as any ball is kept");
        Innings limited = new Innings(BOWLING, BATTING, _ -> false, MatchType.FIFTY_OVER);
        assertFalse(NewBallRule.advises(limited, new BallInUse(100, 0)));
    }
}
