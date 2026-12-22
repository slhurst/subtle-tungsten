package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Advance;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Decision;
import org.merrihurst.career.UserEvents;
import org.merrihurst.career.Worlds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecondElevenControllerTest {

    private static Career playTo(int week) {
        Career career = Worlds.founded();
        while (career.week() < week) {
            Advance advance = Worlds.QUICK.advance(career, UserEvents.NONE);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        return career;
    }

    @Test
    void beforeTheSeasonThePageShowsWhatsToCome() {
        Career career = Worlds.founded();
        SecondElevenController.SecondElevenPage page = SecondElevenController.page(career,
                new Clubs(Worlds.CLUBS, career));

        assertEquals(12, page.table().size());
        assertTrue(page.table().stream().allMatch(r -> r.played() == 0));
        assertEquals(1, page.table().stream().filter(SecondElevenController.Row::mine).count());
        assertEquals(11, page.matches().size());
        assertTrue(page.matches().stream().allMatch(m -> m.result().equals("To be played")));
        assertTrue(page.players().isEmpty());
    }

    @Test
    void afterARoundThePageShowsItsResultAndWhoPlayed() {
        Career career = playTo(3);
        SecondElevenController.SecondElevenPage page = SecondElevenController.page(career,
                new Clubs(Worlds.CLUBS, career));

        SecondElevenController.Match first = page.matches().getFirst();
        assertEquals(2, first.week());
        assertFalse(first.result().equals("To be played"), first.result());
        assertTrue(page.table().stream().mapToInt(SecondElevenController.Row::played).sum() > 0);
        assertEquals(first.result().equals("Not played") ? 0L : 11L,
                page.players().stream().filter(p -> p.matches() == 1).count());
        assertTrue(page.players().stream().allMatch(p -> p.academy() == (p.link() == null)));
        assertFalse(page.players().stream().anyMatch(p -> p.cells().isEmpty()));
    }
}
