package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.persistence.MatchStore.Progress;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredOver;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a save has stored decides what the next one writes, so a mistake here would lose overs without any error.
 */
class MatchStoreTest {

    private static StoredMatch writing(StoredInnings... inningses) {
        return new StoredMatch("alice", 1, null, MatchMapper.FORMAT_VERSION, "{}", List.of(inningses));
    }

    private static StoredInnings innings(int index, int... overs) {
        return new StoredInnings(index, "{}",
                Arrays.stream(overs).mapToObj(over -> new StoredOver(over, "{}")).toList());
    }

    @Test
    void aMatchWithoutInningsesStaysWhereItWas() {
        assertEquals(Progress.NOTHING, writing().after(Progress.NOTHING));
    }

    @Test
    void newOversMoveItOnToTheLastOfThem() {
        assertEquals(new Progress(0, 5), writing(innings(0, 3, 4)).after(new Progress(0, 3)));
    }

    @Test
    void anInningsWrittenWithoutNewOversKeepsTheOversStoredBefore() {
        assertEquals(new Progress(2, 7), writing(innings(2)).after(new Progress(2, 7)));
    }

    @Test
    void aNewInningsWithoutOversStartsFromItsFirstOver() {
        assertEquals(new Progress(1, 0), writing(innings(0), innings(1)).after(new Progress(0, 4)));
    }

    @Test
    void theLatestInningsCountsEvenWhenAnEarlierOneHadOversToo() {
        assertEquals(new Progress(1, 0), writing(innings(0, 4, 5), innings(1)).after(new Progress(0, 4)));
        assertEquals(new Progress(2, 2), writing(innings(0, 4), innings(1, 0), innings(2, 0, 1))
                .after(new Progress(0, 4)));
    }
}
