package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InningsNewBallTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl");

    private Innings bowled(int overs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).overs(overs).inProgress().build();
    }

    @Test
    void theEnginesRuleTakesASidesNewBallsUnlessItChoosesThem() {
        Innings innings = bowled(85);
        assertNull(innings.getNewBallCalls());
        assertThrows(IllegalStateException.class, innings::takeNewBall);

        innings.chooseNewBalls();
        assertEquals(new NewBallCalls(List.of(), 85), innings.getNewBallCalls());
    }

    @Test
    void aNewBallIsTakenOnceBetweenOvers() {
        Innings innings = bowled(85).chooseNewBalls();
        innings.takeNewBall();
        innings.takeNewBall();
        assertEquals(new NewBallCalls(List.of(85), 85), innings.getNewBallCalls());

        innings.setPartOver(new PartOver(bowling.players().getLast(), ImmutableList.of(),
                batting.players().get(0), batting.players().get(1)));
        assertThrows(IllegalStateException.class, innings::takeNewBall);
        assertThrows(IllegalStateException.class, () -> bowled(0).chooseNewBalls().takeNewBall());
    }

    @Test
    void aCopyKeepsTheCallsMadeUpToItAndLeavesTheRestToTheRule() {
        Innings innings = bowled(90).chooseNewBalls();
        // As saved after the side took one after 85 overs
        Innings restored = Innings.restore(bowling, batting, _ -> false, MatchType.TEST,
                new Innings.State(innings.getOvers(), null, InningsStatus.IN_PROGRESS, false, null,
                        innings.getMaxOvers(),
                        java.util.Map.of(), List.of(), java.util.Map.of(), java.util.Set.of(), List.of(85)));

        assertEquals(new NewBallCalls(List.of(85), 90), restored.getNewBallCalls());
        assertEquals(new NewBallCalls(List.of(), 84), restored.copyAt(84, null, _ -> false).getNewBallCalls());
        Innings copy = restored.copyAt(88, null, _ -> false);
        assertEquals(new NewBallCalls(List.of(85), 88), copy.getNewBallCalls());
        copy.addOver(innings.getOvers().get(88));
        assertEquals(88, copy.getNewBallCalls().through());
        assertNull(bowled(90).copyAt(85, null, _ -> false).getNewBallCalls());
    }

    @Test
    void callsAreForOversBowledInOrder() {
        assertThrows(IllegalArgumentException.class, () -> new NewBallCalls(List.of(90, 85), 100));
        assertThrows(IllegalArgumentException.class, () -> new NewBallCalls(List.of(0), 100));
        assertThrows(IllegalArgumentException.class, () -> new NewBallCalls(List.of(), -1));
    }
}
