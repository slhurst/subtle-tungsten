package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CareerFilesTest {

    @Test
    void aHistoryTooLongForAFileLosesItsOldestFixtures() {
        List<StoredResult> results = List.of(new StoredResult(1, 1, 1, 1, "aaaa"),
                new StoredResult(2, 1, 2, 1, "bbbb"), new StoredResult(3, 2, 1, 1, "cccc"));
        assertEquals(results, CareerFiles.latest(results, 12));
        assertEquals(results.subList(1, 3), CareerFiles.latest(results, 11));
        assertEquals(List.of(), CareerFiles.latest(results, 3));
    }
}
