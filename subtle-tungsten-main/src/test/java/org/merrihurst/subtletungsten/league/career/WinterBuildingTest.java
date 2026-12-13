package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.BuildingProject;
import org.merrihurst.subtletungsten.league.finance.BuildingWork;
import org.merrihurst.subtletungsten.league.finance.Stadium;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The builders don't stop when the cricket does: the weeks between one season and the next count towards a project.
 */
class WinterBuildingTest {

    @Test
    void buildingGoesOnThroughTheWinter() {
        Career career = Worlds.founded();
        int season = career.season();
        while (career.week() < Weekly.SEASON_WEEKS) {
            Advance advance = Worlds.QUICK.advance(career, _ -> Optional.empty());
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        int club = career.userClub().orElseThrow();
        Stadium stadium = career.money().stadiums().get(club);
        int pavilion = stadium.ground().pavilion();
        // The last week of the season, the winter's and a few more besides
        BuildingProject longJob = BuildingProject.hospitality(3);
        Stadium building = new Stadium(stadium.ground(), List.of(
                new BuildingWork(BuildingProject.pavilion(), 20),
                new BuildingWork(longJob, 1 + Rollover.WINTER_WEEKS + 5)));
        Map<Integer, Stadium> stadiums = new HashMap<>(career.money().stadiums());
        stadiums.put(club, building);
        career = career.withMoney(career.money().withStadiums(stadiums));

        while (career.season() == season) {
            Advance advance = Worlds.QUICK.advance(career, _ -> Optional.empty());
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }

        Stadium after = career.money().stadiums().get(club);
        assertEquals(pavilion + 1, after.ground().pavilion());
        List<BuildingWork> left = after.works().stream().filter(w -> w.project().equals(longJob)).toList();
        assertEquals(List.of(new BuildingWork(longJob, 5)), left);
        assertTrue(career.news().stream().anyMatch(n -> n.text().contains("pavilion") && n.text().contains("finished")
                        && n.season() == season + 1 && n.week() == 0), career.news().toString());
    }

    @Test
    void aSeasonHeldForTheHubBuildsOnlyThroughTheWinterAtItsEnd() {
        Career held = Worlds.endOfFirstSeason();
        int club = held.userClub().orElseThrow();
        Stadium stadium = held.money().stadiums().get(club);
        int pavilion = stadium.ground().pavilion();
        BuildingProject longJob = BuildingProject.hospitality(3);
        // The last week was played at the tick before, so only the winter's are left to pass
        Stadium building = new Stadium(stadium.ground(), List.of(
                new BuildingWork(BuildingProject.pavilion(), Rollover.WINTER_WEEKS),
                new BuildingWork(longJob, Rollover.WINTER_WEEKS + 1)));
        Map<Integer, Stadium> stadiums = new HashMap<>(held.money().stadiums());
        stadiums.put(club, building);

        Career career = Worlds.QUICK.advance(held.withMoney(held.money().withStadiums(stadiums)),
                _ -> Optional.empty()).career();

        Stadium after = career.money().stadiums().get(club);
        assertEquals(pavilion + 1, after.ground().pavilion());
        assertEquals(List.of(new BuildingWork(longJob, 1)),
                after.works().stream().filter(w -> w.project().equals(longJob)).toList());
        assertTrue(career.news().stream().anyMatch(n -> n.text().contains("pavilion") && n.text().contains("finished")
                && n.season() == held.season() + 1 && n.week() == 0), career.news().toString());
    }
}
