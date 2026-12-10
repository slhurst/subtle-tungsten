package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class FieldPlacementTest {

    private static final Field FIELD = FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST);

    private static List<Player> players(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> new Player("Player " + i, new BattingAttributes(50), new BowlingAttributes(50), false))
                .toList();
    }

    @Test
    void equalCatchersAreTakenInTheOrderOfTheSide() {
        List<Player> players = players(11);
        FieldPlacement placement = FieldPlacement.of(FIELD, new Team(players, "fielders", 1), players.getFirst());
        assertEquals(players.get(1), placement.players().get(Position.FIRST_SLIP));
        assertEquals(players.get(2), placement.players().get(Position.SECOND_SLIP));
    }

    private static Player rated(String name, int catching, int speed) {
        return new Player(name, new BattingAttributes(50), new BowlingAttributes(50), false)
                .withFielding(new FieldingAttributes(catching, 0, speed));
    }

    /**
     * @return a bowler, a keeper and nine fielders, with these in place of the last of them
     */
    private static Team withKeeper(Player... last) {
        List<Player> players = new ArrayList<>(players(11));
        for (int i = 0; i < last.length; i++) {
            players.set(11 - last.length + i, last[i]);
        }
        Player keeper = new Player("Keeper", new BattingAttributes(50), new BowlingAttributes(50), true);
        players.set(1, keeper);
        return new Team(players, "fielders", 1, keeper);
    }

    @Test
    void theQuickestOfThoseNotCloseInGoToTheDeep() {
        // A sure but slow catcher, and a quick one no surer than the rest, who'd otherwise be in the ring
        Player slowCatcher = rated("Slow catcher", 90, 40);
        Player quick = rated("Quick", FieldingAttributes.AVERAGE_RATING, 95);
        Team team = withKeeper(quick, slowCatcher, players(11).getLast());

        FieldPlacement placement = FieldPlacement.of(FIELD, team, team.players().getFirst());

        assertEquals(Optional.of(Depth.CLOSE), placement.positionOf(slowCatcher).map(Position::depth));
        assertEquals(Optional.of(Position.LONG_LEG), placement.positionOf(quick));
        assertEquals(Field.SIZE, placement.players().size());
    }

    @Test
    void betweenEquallyQuickFieldersTheWeakerCatcherGoesToTheDeep() {
        Player weak = rated("Weak", 40, FieldingAttributes.AVERAGE_RATING);
        Team team = withKeeper(weak, rated("Sure", 90, FieldingAttributes.AVERAGE_RATING));

        FieldPlacement placement = FieldPlacement.of(FIELD, team, team.players().getFirst());

        assertEquals(Optional.of(Position.LONG_LEG), placement.positionOf(weak));
    }
}
