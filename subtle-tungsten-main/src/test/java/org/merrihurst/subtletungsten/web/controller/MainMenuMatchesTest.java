package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.web.controller.MainController.MatchGroup;
import org.merrihurst.subtletungsten.web.controller.MainController.MatchRow;

import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainMenuMatchesTest {

    @Test
    void aFewMatchesAreAllShown() {
        MatchGroup group = MatchGroup.of("finished", "Finished", rows(MatchGroup.SHOWN));
        assertEquals(rows(MatchGroup.SHOWN), group.latest());
        assertFalse(group.anyEarlier());
    }

    @Test
    void aLongListFoldsAllButTheLatest() {
        List<MatchRow> all = rows(MatchGroup.SHOWN + 3);
        MatchGroup group = MatchGroup.of("finished", "Finished", all);
        assertEquals(all.subList(0, MatchGroup.SHOWN), group.latest());
        assertEquals(all.subList(MatchGroup.SHOWN, all.size()), group.earlier());
        assertTrue(group.anyEarlier());
        assertEquals(3, group.earlierCount());
    }

    private static List<MatchRow> rows(int matches) {
        return LongStream.range(0, matches).mapToObj(id -> new MatchRow(id, "Us v Them", "T20", "1st innings")).toList();
    }
}
