package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.league.sport.StatBook.Rated;
import org.merrihurst.subtletungsten.league.sport.StatBook.Rating;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SquadOrderTest {

    private static final Rating PACE = new Rating("PACE", "Pace", "Pace rating", "pace");
    private static final Rating CRAFT = new Rating("CRAFT", "Craft", "Racecraft rating", "racecraft");

    /** A sport's book of two ratings, so the orders are seen to come from whatever the sport rates. */
    private static final StatBook BOOK = new StatBook() {
        @Override
        public List<Rating> ratings() {
            return List.of(PACE, CRAFT);
        }

        @Override
        public List<Rated> rate(LeaguePlayer player) {
            throw new UnsupportedOperationException("the rows are made up here");
        }
    };

    private static SquadController.PlayerRow row(String name, int age, int ability, String form, int expires,
                                                 int pace, int craft) {
        return new SquadController.PlayerRow(1, name, "Batter", age, "England", false, ability,
                List.of(new Rated(PACE, pace), new Rated(CRAFT, craft)),
                "Full-time to " + expires, true, false, false, false, form, "Steady", "Settled", "Fresh", "Low", "Fit", false, "0",
                "0", "0", expires);
    }

    private static List<String> sorted(String order, List<SquadController.PlayerRow> rows) {
        Comparator<SquadController.PlayerRow> by = SquadController.SquadOrder.of(order, BOOK).comparator();
        return rows.stream().sorted(by).map(SquadController.PlayerRow::name).toList();
    }

    private final List<SquadController.PlayerRow> squad = List.of(row("Cole", 31, 60, "-2", 2028, 40, 70),
            row("Ames", 19, 45, "+5", 2030, 80, 10), row("Bains", 25, 70, "+0", 2027, 60, 50));

    @Test
    void theSquadIsBestFirstUnlessAskedOtherwise() {
        assertEquals("best first", SquadController.SquadOrder.of(null, BOOK).label());
        assertEquals("best first", SquadController.SquadOrder.of("NONSENSE", BOOK).label());
        assertEquals(List.of("Bains", "Cole", "Ames"), sorted("ABILITY", squad));
        assertEquals(List.of("Bains", "Cole", "Ames"), sorted(null, squad));
    }

    @Test
    void eachHeadingOrdersByItsColumn() {
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted("AGE", squad));
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted("FORM", squad));
        assertEquals(List.of("Bains", "Cole", "Ames"), sorted("CONTRACT", squad));
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted("NAME", squad));
    }

    @Test
    void eachOfTheSportsRatingsOrdersByItsOwnColumn() {
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted("PACE", squad));
        assertEquals(List.of("Cole", "Bains", "Ames"), sorted("CRAFT", squad));
        assertEquals("best racecraft first", SquadController.SquadOrder.of("CRAFT", BOOK).label());
    }
}
