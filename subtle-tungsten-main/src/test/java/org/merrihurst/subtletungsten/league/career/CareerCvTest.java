package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.JobEvent;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.board.SeasonOutcome;
import org.merrihurst.subtletungsten.league.board.UserJob;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CareerCvTest {

    private static final Career CAREER = Worlds.founded();
    private static final int CLUB = CAREER.userClub().orElseThrow();

    private static SeasonOutcome outcome(int club, int position, boolean champions, boolean promoted) {
        return new SeasonOutcome(club, position, 8, champions, promoted, false, false, 2);
    }

    @Test
    void theSeasonJustPlayedIsAddedForTheClubTheUserEndedItAt() {
        ManagementState after = CareerCv.afterSeason(CAREER, CAREER.management(),
                List.of(outcome(CLUB + 1, 1, true, false), outcome(CLUB, 3, false, true)));
        UserSeason season = after.seasons().getLast();
        assertEquals(CLUB, season.clubId());
        assertEquals(CAREER.season(), season.season());
        assertEquals(3, season.finalPosition());
        assertTrue(season.promoted());
        assertFalse(season.champions());
        assertEquals(CAREER.competition().divisions().get(CLUB), season.division());
        assertEquals(CAREER.management().targetsFor(CLUB).orElseThrow().targetFinish(), season.targetFinish());
    }

    @Test
    void aSeasonKeepsTheAfterStateOtherwise() {
        ManagementState after = CAREER.management();
        assertSame(after, CareerCv.afterSeason(CAREER, after, List.of(outcome(CLUB + 1, 1, false, false))),
                "no outcome for the user's club leaves it");
    }

    @Test
    void anUnemployedUserAddsNothing() {
        ManagementState m = CAREER.management();
        Career out = CAREER.withManagement(new ManagementState(m.season(), m.userManagerId(), m.managers(),
                m.appointments().stream().filter(a -> a.managerId() != m.userManagerId()).toList(), m.targets(),
                m.vacancies(), m.offers(), m.jobs(), m.seasons()));
        assertTrue(out.userClub().isEmpty());
        assertSame(out.management(), CareerCv.afterSeason(out, out.management(), List.of(outcome(CLUB, 1, true, false))));
    }

    private static ManagementState cv(List<UserJob> jobs, List<UserSeason> seasons) {
        ManagementState m = CAREER.management();
        return new ManagementState(m.season(), m.userManagerId(), m.managers(), m.appointments(), m.targets(),
                m.vacancies(), m.offers(), jobs, seasons);
    }

    private static UserSeason season(int year, int club) {
        return new UserSeason(year, club, CountyPyramid.ONE, 5, 8, 4, false, false, false, false);
    }

    @Test
    void aSeasonBelongsToOneStintWhenTheUserReturnsToAClubInTheSameYear() {
        UserJob first = new UserJob(CLUB, 2020, 0, 2022, 5, JobEvent.Type.SACKED);
        UserJob back = new UserJob(CLUB, 2022, 20, 0, 0, null);
        ManagementState state = cv(List.of(first, back),
                List.of(season(2020, CLUB), season(2021, CLUB), season(2022, CLUB), season(2023, CLUB)));
        assertEquals(List.of(2020, 2021), state.seasonsIn(first).stream().map(UserSeason::season).toList());
        assertEquals(List.of(2022, 2023), state.seasonsIn(back).stream().map(UserSeason::season).toList());
    }

    @Test
    void anotherClubsSeasonsAreNotInAStint() {
        UserJob here = new UserJob(CLUB, 2020, 0, 2021, 3, JobEvent.Type.RESIGNED);
        ManagementState state = cv(new ArrayList<>(List.of(here)), List.of(season(2020, CLUB + 1), season(2021, CLUB)));
        assertEquals(List.of(2021), state.seasonsIn(here).stream().map(UserSeason::season).toList());
        assertTrue(here.covers(2021));
        assertFalse(here.covers(2022));
        assertTrue(new UserJob(CLUB, 2020, 0, 0, 0, null).covers(2099));
    }
}
