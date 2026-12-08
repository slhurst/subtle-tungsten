package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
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
}
