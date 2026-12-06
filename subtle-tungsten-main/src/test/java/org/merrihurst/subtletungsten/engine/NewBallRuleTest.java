package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.NewBallRule.BallInUse;
import org.merrihurst.subtletungsten.engine.ball.BallCondition;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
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

    private static Team team(long id) {
        return new Team(IntStream.range(0, 11)
                .mapToObj(i -> new Player(id + "-" + i, new BattingAttributes(50), new BowlingAttributes(50)))
                .toList(), "Team " + id, id);
    }

    /**
     * @param wickets how the wicket falls in each over that has one, counting overs from 1
     */
    private static BallInUse after(MatchType type, int overs, Map<Integer, WicketType> wickets) {
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, type);
        Player striker = BATTING.players().get(0);
        Player nonStriker = BATTING.players().get(1);
        for (int over = 1; over <= overs; over++) {
            List<BallResult> balls = new ArrayList<>();
            WicketType wicket = wickets.get(over);
            balls.add(new BallResult(0, wicket != null, striker, wicket));
            for (int i = 0; i < 5; i++) {
                balls.add(new BallResult(0, false, striker, null));
            }
            innings.addOver(new Over(BOWLING.players().get(9 + over % 2), ImmutableList.copyOf(balls), striker,
                    nonStriker));
        }
        return NewBallRule.ballFor(innings);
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
        assertTrue(BallCondition.of(MatchType.TEST, 82, 0).detail().contains("the captain is keeping this one"));
        assertEquals("Second new ball", BallCondition.of(MatchType.TEST, 0, 1).name());
    }
}
