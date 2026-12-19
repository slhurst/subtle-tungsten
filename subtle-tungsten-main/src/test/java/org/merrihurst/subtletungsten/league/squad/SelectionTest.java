package org.merrihurst.subtletungsten.league.squad;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SelectionTest {

    private static final List<Integer> XI = IntStream.rangeClosed(1, 11).boxed().toList();
    private static final List<Integer> SQUAD = IntStream.rangeClosed(1, 13).boxed().toList();

    @Test
    void aClubCaptainInTheXiCaptainsIt() {
        Selection theirs = new Selection(SQUAD, XI, 1);
        assertEquals(7, theirs.captainedBy(7).captainId());
        Selection named = new Selection(SQUAD, XI, 1, 3);
        assertEquals(7, named.captainedBy(7).captainId(), "over whoever was named for the fixture");
        assertEquals(XI, named.captainedBy(7).xi());
        assertEquals(1, named.captainedBy(7).specialistId());
    }

    @Test
    void aClubCaptainOutsideTheXiLeavesTheFixturesChoice() {
        Selection named = new Selection(SQUAD, XI, 1, 3);
        assertSame(named, named.captainedBy(12), "a reserve");
        assertSame(named, named.captainedBy(99), "not in the squad at all");
        Selection theirs = new Selection(SQUAD, XI, 1);
        assertNull(theirs.captainedBy(12).captainId(), "the selectors still choose");
    }

    @Test
    void noClubCaptainChangesNothing() {
        Selection named = new Selection(SQUAD, XI, 1, 3);
        assertSame(named, named.captainedBy(null));
        assertSame(named, named.captainedBy(3), "already captaining");
    }
}
