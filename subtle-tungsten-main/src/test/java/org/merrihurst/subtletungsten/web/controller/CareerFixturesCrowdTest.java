package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.commerce.Commerce;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class CareerFixturesCrowdTest {

    private static final CareerFixturesController.Line PLAYED = new CareerFixturesController.Line(1, 3, "Division One",
            "four day", "Kent", "Essex", true, true, "300/10 v 200/10. Kent won.");

    @Test
    void aOneDayMatchShowsItsCrowd() {
        assertEquals("300/10 v 200/10. Kent won. Crowd 4,500 (45% full).",
                CareerFixturesController.crowded(PLAYED, new Commerce.Crowd(4_500, 10_000)).result());
    }

    @Test
    void aFourDayMatchShowsEachDaysCrowd() {
        assertEquals("300/10 v 200/10. Kent won. Crowds 5,000, 4,000, 3,000 (40% full on average).",
                CareerFixturesController.crowded(PLAYED,
                        new Commerce.Crowd(4_000, 10_000, List.of(5_000, 4_000, 3_000))).result());
    }

    @Test
    void anUnplayedFixtureHasNoCrowd() {
        assertSame(PLAYED, CareerFixturesController.crowded(PLAYED, null));
    }
}
