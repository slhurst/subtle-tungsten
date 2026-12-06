package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlayAlertsTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final Player first = you.players().get(0);
    private final Player second = you.players().get(1);
    private final Player anderson = them.players().get(10);
    private final Player broad = them.players().get(9);
    private final Player swann = them.players().get(8);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private Innings innings(MatchType type) {
        return new Innings(them, you, overs -> false, type);
    }

    /**
     * An over of six balls, which between them score the runs.
     */
    private void bowl(Innings innings, Player bowler, int runs) {
        List<BallResult> balls = new ArrayList<>(Collections.nCopies(5, new BallResult(0, false, first, null)));
        balls.add(new BallResult(runs, false, first, null));
        innings.addOver(new Over(bowler, ImmutableList.copyOf(balls), first, second));
    }

    @Test
    void noOverFromThisEndMeansNoChange() {
        Innings innings = innings(MatchType.TEST);
        assertNull(PlayAlerts.bowlingChange(innings, anderson));
        bowl(innings, anderson, 0);
        assertNull(PlayAlerts.bowlingChange(innings, broad), "nobody has bowled from the other end yet");
    }

    @Test
    void aNewBowlerFromThisEndIsAChange() {
        Innings innings = innings(MatchType.TEST);
        bowl(innings, broad, 0);
        bowl(innings, anderson, 0);
        assertEquals("Bowling change: Them9 replaces Them10", PlayAlerts.bowlingChange(innings, swann));
        assertNull(PlayAlerts.bowlingChange(innings, broad), "the same bowler carries on");
        assertNull(PlayAlerts.bowlingChange(innings, null), "the next bowler isn't known");
    }

    @Test
    void noChangeIsReportedMidOver() {
        Innings innings = innings(MatchType.TEST);
        bowl(innings, broad, 0);
        bowl(innings, anderson, 0);
        innings.setPartOver(new PartOver(swann, ImmutableList.of(new BallResult(0, false, first, null)), first, second));
        assertNull(PlayAlerts.bowlingChange(innings, swann));
    }

    @Test
    void anOverIsExpensiveByTheFormatsStandards() {
        Innings test = innings(MatchType.TEST);
        assertNull(PlayAlerts.expensiveOver(test), "nothing bowled yet");
        bowl(test, anderson, 9);
        assertNull(PlayAlerts.expensiveOver(test));
        bowl(test, broad, 10);
        assertEquals("10 off the over", PlayAlerts.expensiveOver(test));

        Innings oneDay = innings(MatchType.FIFTY_OVER);
        bowl(oneDay, anderson, 11);
        assertNull(PlayAlerts.expensiveOver(oneDay));
        bowl(oneDay, broad, 12);
        assertEquals("12 off the over", PlayAlerts.expensiveOver(oneDay));

        Innings t20 = innings(MatchType.TWENTY_OVER);
        bowl(t20, anderson, 14);
        assertNull(PlayAlerts.expensiveOver(t20));
        bowl(t20, broad, 18);
        assertEquals("18 off the over", PlayAlerts.expensiveOver(t20));
    }

    @Test
    void extrasCountTowardsAnExpensiveOver() {
        Innings innings = innings(MatchType.TEST);
        List<BallResult> balls = new ArrayList<>(Collections.nCopies(6, BallResult.extra(Extra.BYE, 2, first)));
        innings.addOver(new Over(anderson, ImmutableList.copyOf(balls), first, second));
        assertEquals("12 off the over", PlayAlerts.expensiveOver(innings));
    }

    @Test
    void aPartOverIsNeverExpensive() {
        Innings innings = innings(MatchType.TEST);
        bowl(innings, anderson, 20);
        innings.setPartOver(new PartOver(broad, ImmutableList.of(new BallResult(0, false, first, null)), first, second));
        assertNull(PlayAlerts.expensiveOver(innings));
    }
}
