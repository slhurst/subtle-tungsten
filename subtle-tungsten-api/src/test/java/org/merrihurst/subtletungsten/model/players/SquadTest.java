package org.merrihurst.subtletungsten.model.players;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SquadTest {

    /** P1..Pn, with P7 and P12 as wicketkeepers. */
    private static List<Player> players(int n) {
        return IntStream.rangeClosed(1, n)
                .mapToObj(i -> new Player("P" + i, new BattingAttributes(50), new BowlingAttributes(50), i == 7 || i == 12))
                .toList();
    }

    private static Set<String> names(int... numbers) {
        return IntStream.of(numbers).mapToObj(i -> "P" + i).collect(java.util.stream.Collectors.toSet());
    }

    private static final Set<String> FIRST_ELEVEN = names(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);

    @Test
    void picksAnXiInTheOrderGiven() {
        Squad squad = new Squad(players(16), "s", 3, FIRST_ELEVEN);
        List<String> order = List.of("P16", "P12", "P1", "P2", "P3", "P4", "P5", "P6", "P8", "P9", "P10");
        Team team = squad.pick(order);
        assertEquals(order, team.players().stream().map(Player::name).toList());
        assertEquals("s", team.name());
        assertEquals(3, team.id());
        assertEquals(List.of("P1", "P2", "P3", "P4", "P5", "P6", "P7", "P8", "P9", "P10", "P11"),
                squad.defaultTeam().players().stream().map(Player::name).toList());
        assertEquals(FIRST_ELEVEN, Set.copyOf(squad.defaultTeam().players().stream().map(Player::name).toList()));
    }

    @Test
    void theChosenKeeperKeepsThoughLowerInTheOrder() {
        Squad squad = new Squad(players(16), "s", 3, FIRST_ELEVEN);
        List<String> order = List.of("P7", "P12", "P1", "P2", "P3", "P4", "P5", "P6", "P8", "P9", "P10");
        assertEquals("P12", squad.pick(order, "P12").wicketkeeper().name());
        assertEquals("P7", squad.pick(order, null).wicketkeeper().name());
    }

    @Test
    void theKeeperMustBeAWicketkeeperInTheXi() {
        Squad squad = new Squad(players(16), "s", 3, FIRST_ELEVEN);
        assertThrows(IllegalArgumentException.class, () -> squad.pick(FIRST_ELEVEN, "P1"), "not a keeper");
        assertThrows(IllegalArgumentException.class, () -> squad.pick(FIRST_ELEVEN, "P12"), "not picked");
    }

    @Test
    void squadsHave15To18Players() {
        assertThrows(IllegalArgumentException.class, () -> new Squad(players(14), "s", 1, FIRST_ELEVEN));
        assertThrows(IllegalArgumentException.class, () -> new Squad(players(19), "s", 1, FIRST_ELEVEN));
        new Squad(players(15), "s", 1, FIRST_ELEVEN);
        new Squad(players(18), "s", 1, FIRST_ELEVEN);
    }

    @Test
    void rejectsXisThatCantPlay() {
        Squad squad = new Squad(players(16), "s", 1, FIRST_ELEVEN);
        assertThrows(IllegalArgumentException.class, () -> squad.pick(names(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)), "too few");
        assertThrows(IllegalArgumentException.class, () -> squad.pick(names(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)), "too many");
        assertThrows(IllegalArgumentException.class, () -> squad.pick(names(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 99)), "not in squad");
        assertThrows(IllegalArgumentException.class, () -> squad.pick(names(1, 2, 3, 4, 5, 6, 8, 9, 10, 11, 13)), "no keeper");
        assertThrows(IllegalArgumentException.class, () -> new Squad(players(16), "s", 1, names(1, 2, 3)), "bad default XI");
    }
}
