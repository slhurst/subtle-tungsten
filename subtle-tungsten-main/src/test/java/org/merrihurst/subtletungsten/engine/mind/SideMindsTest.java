package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.NEUTRAL;

class SideMindsTest {

    private final Team team = team("Side");
    private final Captain captain = new RulebookCaptain();

    private static Team team(String name) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(player(name + i));
        }
        return new Team(players.build(), name, 1);
    }

    private static Player player(String name) {
        return new Player(name, new BattingAttributes(50), new BowlingAttributes(50), false);
    }

    private SideMinds minds() {
        return new SideMinds(team, captain, p -> new PlayerMind(p, NEUTRAL, 0));
    }

    @Test
    void holdsAMindForEachPlayerInTheXI() {
        SideMinds minds = minds();

        assertEquals(team.players(), minds.minds().stream().map(PlayerMind::player).toList());
        for (Player player : team.players()) {
            assertTrue(minds.includes(player));
            assertSame(player, minds.mind(player).player());
        }
    }

    @Test
    void knowsItsTeamAndCaptain() {
        SideMinds minds = minds();

        assertSame(team, minds.team());
        assertSame(captain, minds.captain());
    }

    @Test
    void hasNoMindForSomeoneOutsideTheXI() {
        SideMinds minds = minds();
        Player outsider = player("Outsider");

        assertFalse(minds.includes(outsider));
        assertThrows(IllegalArgumentException.class, () -> minds.mind(outsider));
    }

    @Test
    void refusesAMindMadeForSomeoneElse() {
        Player outsider = player("Outsider");

        assertThrows(IllegalArgumentException.class,
                () -> new SideMinds(team, captain, _ -> new PlayerMind(outsider, NEUTRAL, 0)));
    }

    @Test
    void everyPlayerSeesTheBallAndTheBreak() {
        SideMinds minds = minds();
        Player batter = team.players().getFirst();
        BallResult four = new BallResult(4, false, batter, null);

        minds.observe(four);
        minds.observeBreak();

        assertEquals(new BatterState(1, 0, 4), minds.mind(batter).batterState());
        for (PlayerMind mind : minds.minds()) {
            assertEquals(0, mind.pressure().dotBalls());
            assertEquals(1, mind.pressure().partnershipBalls());
        }
    }
}
