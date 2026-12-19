package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.finance.BuildingWork;
import org.merrihurst.career.finance.Stadium;
import org.merrihurst.career.motorsport.Careers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The builders don't stop when the season does: the weeks between one season and the next count towards a project.
 */
class WinterBuildingTest {

    @Test
    void buildingGoesOnThroughTheWinter() {
        Career career = Careers.founded();
        int season = career.season();
        while (career.week() < Weekly.SEASON_WEEKS) {
            Advance advance = Careers.ENGINE.advance(career, UserEvents.NONE);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Careers.ENGINE.simulateOwn(career, own.fixture().id());
            }
        }
        int club = career.userClub().orElseThrow();
        Stadium stadium = career.money().stadiums().get(club);
        int facilities = stadium.ground().facilities();
        // The last week of the season, the winter's and a few more besides
        BuildingProject longJob = BuildingProject.hospitality(3);
        Stadium building = new Stadium(stadium.ground(), List.of(
                new BuildingWork(BuildingProject.facilities(), 20),
                new BuildingWork(longJob, 1 + Rollover.WINTER_WEEKS + 5)));
        Map<Integer, Stadium> stadiums = new HashMap<>(career.money().stadiums());
        stadiums.put(club, building);
        career = career.withMoney(career.money().withStadiums(stadiums));

        while (career.season() == season) {
            Advance advance = Careers.ENGINE.advance(career, UserEvents.NONE);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Careers.ENGINE.simulateOwn(career, own.fixture().id());
            }
        }

        Stadium after = career.money().stadiums().get(club);
        assertEquals(facilities + 1, after.ground().facilities());
        List<BuildingWork> left = after.works().stream().filter(w -> w.project().equals(longJob)).toList();
        assertEquals(List.of(new BuildingWork(longJob, 5)), left);
        assertTrue(career.news().stream().anyMatch(n -> n.text().contains("a better factory") && n.text().contains("finished")
                        && n.season() == season + 1 && n.week() == 0), career.news().toString());
    }

    @Test
    void aSeasonHeldForTheHubBuildsOnlyThroughTheWinterAtItsEnd() {
        Career held = Careers.endOfFirstSeason();
        int club = held.userClub().orElseThrow();
        Stadium stadium = held.money().stadiums().get(club);
        int facilities = stadium.ground().facilities();
        BuildingProject longJob = BuildingProject.hospitality(3);
        // The last week was played at the tick before, so only the winter's are left to pass
        Stadium building = new Stadium(stadium.ground(), List.of(
                new BuildingWork(BuildingProject.facilities(), Rollover.WINTER_WEEKS),
                new BuildingWork(longJob, Rollover.WINTER_WEEKS + 1)));
        Map<Integer, Stadium> stadiums = new HashMap<>(held.money().stadiums());
        stadiums.put(club, building);

        Career career = Careers.ENGINE.advance(held.withMoney(held.money().withStadiums(stadiums)),
                UserEvents.NONE).career();

        Stadium after = career.money().stadiums().get(club);
        assertEquals(facilities + 1, after.ground().facilities());
        assertEquals(List.of(new BuildingWork(longJob, 1)),
                after.works().stream().filter(w -> w.project().equals(longJob)).toList());
        assertTrue(career.news().stream().anyMatch(n -> n.text().contains("a better factory") && n.text().contains("finished")
                && n.season() == held.season() + 1 && n.week() == 0), career.news().toString());
    }
}
