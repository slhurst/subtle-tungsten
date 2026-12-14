package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class InningsRestoreTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        List<Player> players = IntStream.rangeClosed(1, 11)
                .mapToObj(i -> Players.named(name + i).keeper(i == 1).build())
                .toList();
        return new Team(players, name, id);
    }

    /**
     * Restores an innings whose side declares after the next over it's asked about.
     */
    private Innings restore(Innings.State state) {
        return Innings.restore(bowling, batting, _ -> true, MatchType.TEST, state);
    }

    @Test
    void restoredInningsHasTheScoreOfItsOversAndPartOver() {
        Innings played = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(20).overs(2).inProgress().build();
        Player striker = played.nextStriker();
        Player nonStriker = played.nextNonStriker();
        PartOver partOver = new PartOver(bowling.players().getLast(),
                ImmutableList.of(new BallResult(4, false, striker, null),
                        new BallResult(0, true, striker, WicketType.BOWLED)), null, nonStriker);

        Innings restored = restore(new Innings.State(played.getOvers(), partOver, InningsStatus.IN_PROGRESS, false, 100,
                40, Map.of(nonStriker, BattingAggression.ATTACK)));

        assertEquals(24, restored.getRuns());
        assertEquals(20, restored.getRunsInFinishedOvers(), "leaving out the over in progress");
        assertEquals(1, restored.getWickets());
        assertEquals(played.getOvers(), restored.getOvers());
        assertEquals(partOver, restored.getPartOver());
        assertEquals(InningsStatus.IN_PROGRESS, restored.getStatus());
        assertEquals(100, restored.getRunsToWin());
        assertEquals(40, restored.getMaxOvers());
        assertEquals(BattingAggression.ATTACK, restored.getAggression(nonStriker));
        assertEquals(BattingAggression.NEUTRAL, restored.getAggression(striker));
    }

    @Test
    void restoringDoesNotAskAboutDeclaringUntilAnotherOverIsBowled() {
        Innings played = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(20).inProgress().build();

        Innings restored = restore(new Innings.State(played.getOvers(), null, InningsStatus.IN_PROGRESS, false, null,
                MatchType.TEST.getMaxOvers(), Map.of()));

        assertFalse(restored.isDeclared());
        restored.addOver(played.getOvers().getLast());
        assertTrue(restored.isDeclared());
    }

    @Test
    void declaredInningsStaysDeclared() {
        Innings restored = restore(new Innings.State(List.of(), null, InningsStatus.COMPLETE, true, null, 90, Map.of()));

        assertTrue(restored.isDeclared());
        assertEquals(InningsStatus.COMPLETE, restored.getStatus());
    }

    @Test
    void onlyAnInningsInProgressCanHaveAPartOver() {
        PartOver partOver = PartOver.start(bowling.players().getLast(), batting.players().get(0),
                batting.players().get(1));

        assertThrows(IllegalArgumentException.class,
                () -> new Innings.State(List.of(), partOver, InningsStatus.COMPLETE, false, null, 90, Map.of()));
    }

    @Test
    void declaredInningsMustBeComplete() {
        assertThrows(IllegalArgumentException.class,
                () -> new Innings.State(List.of(), null, InningsStatus.IN_PROGRESS, true, null, 90, Map.of()));
    }

    @Test
    void restoredInningsCountsItsOversAsThePlayedOneDid() {
        Innings played = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(60).overs(12).wickets(3)
                .inProgress().build();

        Innings restored = restore(new Innings.State(played.getOvers(), null, InningsStatus.IN_PROGRESS, false, null,
                MatchType.TEST.getMaxOvers(), Map.of()));

        assertEquals(played.getRuns(), restored.getRuns());
        assertEquals(played.getWickets(), restored.getWickets());
        assertEquals(played.yetToBat(), restored.yetToBat());
        assertEquals(played.ballsBowled(null), restored.ballsBowled(null));
        assertEquals(played.getOvers().stream().mapToInt(o -> o.ballResults().size()).sum(),
                restored.ballsBowled(null));
        for (Player batter : batting.players()) {
            assertEquals(played.ballsFaced(batter, null), restored.ballsFaced(batter, null), batter.name());
        }
        for (Player bowler : bowling.players()) {
            assertEquals(played.hasBowledOutAllowance(bowler), restored.hasBowledOutAllowance(bowler), bowler.name());
        }
        // Three are out and two are in, and everyone who has been in has faced a ball or stood at the other end
        assertEquals(6, restored.yetToBat().size());
    }
}
