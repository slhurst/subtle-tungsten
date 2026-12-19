package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CareerFixturesGroupsTest {

    private static CareerFixturesController.Line line(long id, String competition, boolean mine) {
        return new CareerFixturesController.Line(id, 3, competition, "one day", "A", "B", mine, false, "");
    }

    @Test
    void theUsersDivisionComesFirstThenTheCupThenTheRestClosed() {
        List<CareerFixturesController.Line> week = List.of(line(1, CountyPyramid.ONE.label(), false),
                line(2, "First round", false), line(3, CountyPyramid.THREE.label(), true),
                line(4, CountyPyramid.THREE.label(), false), line(5, CountyPyramid.NATIONAL_SOUTH.label(), false),
                line(6, CountyPyramid.TWO.label(), false));

        List<CareerFixturesController.Group> groups = CareerFixturesController.groups(week, CountyPyramid.THREE);

        assertEquals(List.of(CountyPyramid.THREE.label(), "First round", CountyPyramid.ONE.label(), CountyPyramid.TWO.label(),
                CountyPyramid.NATIONAL_SOUTH.label()), groups.stream().map(CareerFixturesController.Group::competition).toList());
        assertEquals(List.of(true, true, false, false, false),
                groups.stream().map(CareerFixturesController.Group::open).toList());
        assertEquals(List.of(4L), groups.getFirst().lines().stream().map(CareerFixturesController.Line::id).toList(),
                "the user's own fixture is shown above the groups, not in them");
    }

    @Test
    void withoutAClubEveryDivisionIsAClickAway() {
        List<CareerFixturesController.Group> groups = CareerFixturesController.groups(
                List.of(line(1, CountyPyramid.ONE.label(), false)), null);
        assertEquals(List.of(new CareerFixturesController.Group(CountyPyramid.ONE.label(),
                List.of(line(1, CountyPyramid.ONE.label(), false)), false)), groups);
    }
}
