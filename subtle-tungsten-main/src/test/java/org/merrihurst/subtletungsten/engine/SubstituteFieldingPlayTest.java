package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubstituteFieldingPlayTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl");
    private final Player hurt = bowling.players().get(3);
    private final Player substitute = Players.named("Substitute").fielding(90, 0).build();

    @Test
    void aSubstituteTakesCatchesForSomeoneHurtAndTheyTakeNone() {
        // Every ball is caught, by whoever the fielding picks
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(
                d -> new BallResult(0, true, d.batter(), WicketType.CAUGHT, null, null), Fielding.unseeded(),
                Umpiring.perfect(), Delivering.unseeded(), Strokeplay.unseeded(), Knocks.unseeded()));
        Set<Player> catchers = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST)
                    .withSubstitutes(List.of(substitute));
            innings.injure(hurt);
            while (innings.getStatus() != InningsStatus.COMPLETE) {
                Player bowler = bowling.players().get(9 + innings.getOvers().size() % 2);
                calculator.calculateNextOver(innings, bowler, TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                        Workload.NONE, Weather.NEUTRAL);
            }
            innings.getOvers().forEach(over -> over.ballResults().forEach(ball -> catchers.add(ball.fielder())));
        }
        assertTrue(catchers.contains(substitute), catchers.toString());
        assertFalse(catchers.contains(hurt), "they're off the field");
    }
}
