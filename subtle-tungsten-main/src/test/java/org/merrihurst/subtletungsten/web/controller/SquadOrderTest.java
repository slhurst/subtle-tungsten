package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.CareerLine;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.sport.StatBook.Rated;
import org.merrihurst.career.sport.StatBook.Rating;
import org.merrihurst.career.model.LeaguePlayer;

import com.samskivert.mustache.Mustache;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class SquadOrderTest {

    private static final Rating PACE = new Rating("PACE", "Pace", "Pace rating", "pace");
    private static final Rating CRAFT = new Rating("CRAFT", "Craft", "Racecraft rating", "racecraft");

    /** A sport's book of two ratings, so the orders are seen to come from whatever the sport rates. */
    private static final StatBook BOOK = new StatBook() {
        @Override
        public List<Part> parts() {
            return List.of(new Part("DRIVER", "Driver"));
        }

        @Override
        public Part part(LeaguePlayer player) {
            return parts().getFirst();
        }

        @Override
        public List<Rating> ratings() {
            return List.of(PACE, CRAFT);
        }

        @Override
        public List<Rated> rate(LeaguePlayer player) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public String speciality(LeaguePlayer player) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public Style style(LeaguePlayer player) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public List<String> summary(LeaguePlayer player) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public List<Rating> searched() {
            return List.of(PACE, CRAFT);
        }

        @Override
        public List<Rating> finer() {
            return List.of();
        }

        @Override
        public OptionalInt scout(LeaguePlayer player, Rating rating) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public List<StatBook.Column> scoutColumns() {
            return List.of();
        }

        @Override
        public List<StatBook.Cell> scoutCells(LeaguePlayer player) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public List<StatBook.Column> briefColumns() {
            return List.of();
        }

        @Override
        public CareerLine line(PlayerPerformance performance) {
            throw new UnsupportedOperationException("no fixtures are played here");
        }

        @Override
        public List<StatBook.Cell> brief(CareerLine line) {
            throw new UnsupportedOperationException("the rows are made up here");
        }

        @Override
        public List<StatBook.Column> figureColumns() {
            return List.of();
        }

        @Override
        public List<StatBook.Cell> figures(CareerLine line) {
            throw new UnsupportedOperationException("the rows are made up here");
        }
    };

    private static SquadController.PlayerRow row(String name, int age, int ability, String form, int expires,
                                                 int pace, int craft) {
        return new SquadController.PlayerRow(1, name, "Batter", null, age, "England", false, ability,
                List.of(new Rated(PACE, pace), new Rated(CRAFT, craft)),
                "Full-time to " + expires, true, false, false, false, form, "Steady", "Settled", "Fresh", "Low", "Fit", false, "0",
                List.of(), expires);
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

    @Test
    void aRatingIsFoundByItsKeyWhereverTheRowListsIt() {
        SquadController.PlayerRow listedTheOtherWay = new SquadController.PlayerRow(1, "Dale", "Batter", null, 30, "England",
                false, 50, List.of(new Rated(CRAFT, 90), new Rated(PACE, 20)), "Full-time to 2028", true, false, false,
                false, "+0", "Steady", "Settled", "Fresh", "Low", "Fit", false, "0", List.of(), 2028);
        assertEquals(List.of("Ames", "Bains", "Cole", "Dale"),
                sorted("PACE", List.of(squad.get(0), squad.get(1), squad.get(2), listedTheOtherWay)));
        assertEquals(List.of("Dale", "Cole", "Bains", "Ames"),
                sorted("CRAFT", List.of(squad.get(0), squad.get(1), squad.get(2), listedTheOtherWay)));
    }

    @Test
    void noneOfTheSportsRatingsIsKeyedAsAnOrderEverySquadHas() {
        // A rating keyed as a fixed order would be shadowed by it, so its column's link would order by something else
        for (Rating rating : CricketStatBook.INSTANCE.ratings()) {
            assertFalse(SquadController.SquadOrder.FIXED.containsKey(rating.key()), rating.key());
        }
    }

    @Test
    void cricketsRatingsOrderTheSquadRatherThanBeingShadowed() {
        for (Rating rating : CricketStatBook.INSTANCE.ratings()) {
            assertEquals("best " + rating.noun() + " first",
                    SquadController.SquadOrder.of(rating.key(), CricketStatBook.INSTANCE).label());
        }
        assertNotEquals("best first", SquadController.SquadOrder.of("BATTING", CricketStatBook.INSTANCE).label());
    }

    @Test
    void aPlayerOutOnLoanIsDescribedWithTheSportsRatings() throws IOException {
        // The squad page's own line for a player lent out, rendered as the page renders it, since a key Mustache
        // can't find is left blank rather than failing
        String page = Files.readString(Path.of("src/main/resources/templates/careerSquad.mustache"),
                StandardCharsets.UTF_8);
        String line = page.lines().filter(l -> l.contains("{{#lentOut}}")).findFirst().orElseThrow().strip();
        String rendered = Mustache.compiler().compile(line).execute(Map.of("lentOut",
                List.of(row("Cole", 31, 60, "-2", 2028, 40, 70))));
        assertEquals("<li><a href=\"/career/squad/player?id=1\">Cole</a> (Batter, 31, pace 40, racecraft 70)</li>",
                rendered);
    }

    @Test
    void eachOfCricketsMarketRatingsHasAParameterAndAKeyOfItsOwn() {
        // A market's filter's parameter is made from its rating's noun, so two alike would ask for the same figure
        List<Rating> all = new ArrayList<>(CricketStatBook.INSTANCE.searched());
        all.addAll(CricketStatBook.INSTANCE.finer());
        assertEquals(all.size(), all.stream().map(MarketController::minimumParam).distinct().count());
        assertEquals(all.size(), all.stream().map(Rating::key).distinct().count());
        assertEquals("minBatting", MarketController.minimumParam(all.getFirst()));
    }
}
