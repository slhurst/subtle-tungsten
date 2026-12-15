package org.merrihurst.subtletungsten.league.squad;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ByIdTest {

    @Test
    void aCopyKeepsMenAndWomenAndCannotBeChanged() {
        Map<Integer, String> players = new HashMap<>();
        for (int id = 1; id <= 1000; id++) {
            players.put(id, "man " + id);
            players.put(5_000_000 + id, "woman " + id);
        }
        Map<Integer, String> copy = ById.copyOf(players);
        players.clear();

        assertEquals(2000, copy.size());
        assertEquals("man 7", copy.get(7));
        assertEquals("woman 7", copy.get(5_000_007));
        assertThrows(UnsupportedOperationException.class, () -> copy.put(8, "another"));
    }

    @Test
    void nullsAreRefusedAsMapCopyOfRefusesThem() {
        Map<Integer, String> withNull = new HashMap<>();
        withNull.put(1, null);
        assertThrows(NullPointerException.class, () -> ById.copyOf(withNull));
    }
}
