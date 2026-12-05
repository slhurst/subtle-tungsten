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

class MilestonesTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final Player first = you.players().get(0);
    private final Player second = you.players().get(1);
    private final Innings innings = new Innings(them, you, overs -> false, MatchType.TEST);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private static BallResult ball(int runs, Player batter) {
        return new BallResult(runs, false, batter, null);
    }

    private static List<BallResult> sixes(int count, Player batter) {
        return new ArrayList<>(Collections.nCopies(count, ball(6, batter)));
    }

    private void bowl(List<BallResult> balls) {
        innings.addOver(new Over(them.players().get(10), ImmutableList.copyOf(balls), first, second));
    }

    @Test
    void nothingBowledReachesNothing() {
        assertNull(Milestones.reached(innings));
    }

    @Test
    void aBatterReachingFiftyIsReportedOnlyInTheOverItHappens() {
        bowl(sixes(6, first));
        assertNull(Milestones.reached(innings), "36 is short of fifty");
        bowl(sixes(3, first));
        assertEquals("You1 reaches 50", Milestones.reached(innings), "54 passes fifty without landing on it");
        bowl(List.of(ball(1, first)));
        assertNull(Milestones.reached(innings));
    }

    @Test
    void laterFiftiesAndTheSidesHundredsCountToo() {
        bowl(sixes(6, first));
        bowl(sixes(6, first));
        bowl(sixes(5, first));
        assertEquals("You1 reaches 100, You reach 100", Milestones.reached(innings));
        bowl(sixes(9, second));
        assertEquals("You2 reaches 50", Milestones.reached(innings), "150 isn't a landmark for the side");
    }

    @Test
    void extrasCountForTheSideButNotTheBatter() {
        bowl(sixes(8, first));
        bowl(sixes(8, second));
        bowl(List.of(BallResult.extra(Extra.BYE, 4, first)));
        assertEquals("You reach 100", Milestones.reached(innings));
    }

    @Test
    void anOverStoppedPartWayCounts() {
        bowl(sixes(8, first));
        innings.setPartOver(new PartOver(them.players().get(9), ImmutableList.of(ball(2, first)), first, second));
        assertEquals("You1 reaches 50", Milestones.reached(innings));
    }
}
