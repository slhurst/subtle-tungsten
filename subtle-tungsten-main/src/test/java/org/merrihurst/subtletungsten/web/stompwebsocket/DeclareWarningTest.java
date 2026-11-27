package org.merrihurst.subtletungsten.web.stompwebsocket;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import static org.junit.jupiter.api.Assertions.*;

class DeclareWarningTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        return new Team(players.build(), name, id);
    }

    private static Innings innings(Team batting, Team bowling, int runs, InningsStatus status) {
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TEST);
        innings.setRuns(runs);
        innings.setStatus(status);
        return innings;
    }

    private Match match(Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), you, them, MatchType.TEST);
    }

    @Test
    void noWarningWhenLevelOrAhead() {
        assertNull(MatchStateController.declareWarning(match(innings(you, them, 120, InningsStatus.IN_PROGRESS))),
                "nobody has a lead in the first innings of the match");
        assertNull(MatchStateController.declareWarning(match(
                innings(them, you, 300, InningsStatus.COMPLETE), innings(you, them, 300, InningsStatus.IN_PROGRESS))));
        assertNull(MatchStateController.declareWarning(match(
                innings(them, you, 300, InningsStatus.COMPLETE), innings(you, them, 301, InningsStatus.IN_PROGRESS))));
    }

    @Test
    void behindOnFirstInningsHandsTheOtherSideALead() {
        String warning = MatchStateController.declareWarning(match(
                innings(them, you, 300, InningsStatus.COMPLETE), innings(you, them, 299, InningsStatus.IN_PROGRESS)));
        assertEquals("You're 1 run behind on first innings. If you declare now, Them will start their second innings 1 run ahead.",
                warning);
    }

    @Test
    void behindInTheSecondInningsLosesByAnInnings() {
        String warning = MatchStateController.declareWarning(match(
                innings(you, them, 200, InningsStatus.COMPLETE), innings(them, you, 400, InningsStatus.COMPLETE),
                innings(you, them, 150, InningsStatus.IN_PROGRESS)));
        assertEquals("You're 50 runs behind. Declaring now loses the match: Them win by an innings and 50 runs.", warning);
    }
}
