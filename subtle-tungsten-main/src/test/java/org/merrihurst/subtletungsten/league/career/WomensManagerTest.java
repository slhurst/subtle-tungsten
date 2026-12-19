package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Press;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.Appointment;
import org.merrihurst.subtletungsten.league.board.JobOffer;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A career managing Kent Women, played through its first season with {@link QuickFixtures}.
 */
class WomensManagerTest {

    private static final int KENT_WOMEN = ClubIds.sideOf(18, Category.WOMEN);

    private static final class Season {
        static final Career FOUNDED = Worlds.QUICK.found("Sam", OptionalInt.of(KENT_WOMEN), 42);
        static final List<Fixture> OWN = new ArrayList<>();
        static final Career AFTER;

        static {
            Career career = FOUNDED;
            while (career.season() == FOUNDED.season()) {
                Advance advance = Worlds.QUICK.advance(career, _ -> java.util.Optional.empty());
                career = advance.career();
                if (advance.decision() instanceof Decision.OwnFixture own) {
                    OWN.add(own.fixture());
                    career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
                }
            }
            AFTER = career;
        }
    }

    @Test
    void aWomensManagerReadsOfTheirSidesResults() {
        // Looked for as the season goes, as the winter's news pushes it out
        Career career = Season.FOUNDED;
        while (career.season() == Season.FOUNDED.season() && career.news().stream()
                .noneMatch(n -> n.text().contains("Kent Women") && n.text().contains(" v "))) {
            Advance advance = Worlds.QUICK.advance(career, _ -> java.util.Optional.empty());
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        assertEquals(Season.FOUNDED.season(), career.season(), career.news().toString());
    }

    @Test
    void aWomensManagerIsPreviewedTheirSidesNextFixture() {
        Career seen = WomensSeason.forUser(Season.FOUNDED);

        Press.Preview preview = Press.preview(seen, new Clubs(Worlds.CLUBS, seen), KENT_WOMEN).orElseThrow();

        assertTrue(preview.text().contains("Kent Women"), preview.text());
    }

    @Test
    void aWomensSideIsManagedWhileItsClubKeepsTheBusiness() {
        Career career = Season.FOUNDED;
        assertEquals(KENT_WOMEN, career.userClub().orElseThrow());
        assertEquals(18, career.userBusiness().orElseThrow());
        assertEquals(Category.WOMEN, career.userCategory());
        assertTrue(career.women().competition().divisions().containsKey(KENT_WOMEN));
        assertEquals(career.management().userManagerId(),
                career.management().appointment(KENT_WOMEN).orElseThrow().managerId());
        // Kent's men are the computer's
        assertNotEquals(career.management().userManagerId(),
                career.management().appointment(18).map(Appointment::managerId).orElse(-1));
    }

    @Test
    void aJobOfferTakesTheManagerBetweenTheGames() {
        Career mens = Worlds.founded();
        Career women = Worlds.QUICK.accept(offered(mens, KENT_WOMEN), KENT_WOMEN);
        assertEquals(OptionalInt.of(KENT_WOMEN), women.userClub());
        assertEquals(Category.WOMEN, women.userCategory());
        assertEquals(18, women.userBusiness().orElseThrow());
        assertTrue(women.management().appointment(18).map(a -> a.managerId() != women.management().userManagerId())
                .orElse(true), "the men's job is left behind");

        Career back = Worlds.QUICK.accept(offered(women, 18), 18);
        assertEquals(OptionalInt.of(18), back.userClub());
        assertEquals(Category.MEN, back.userCategory());
    }

    @Test
    void aSideIsInItsOwnGamesCompetition() {
        Career career = Season.FOUNDED;
        assertSame(career.women().competition(), career.competitionFor(KENT_WOMEN));
        assertSame(career.competition(), career.competitionFor(18));
    }

    private static Career offered(Career career, int side) {
        ManagementState m = career.management();
        List<JobOffer> offers = new ArrayList<>(m.offers());
        offers.add(new JobOffer(side, career.season(), career.week()));
        return career.withManagement(new ManagementState(m.season(), m.userManagerId(), m.managers(),
                m.appointments(), m.targets(), m.vacancies(), offers, m.jobs(), m.seasons()));
    }

    @Test
    void everyWomensSideHasAManager() {
        Career career = Season.FOUNDED;
        career.women().competition().divisions().keySet().forEach(side ->
                assertTrue(career.management().appointment(side).isPresent(), side + " has a manager"));
        // Once they have, there's no one to appoint, so nothing changes
        assertSame(career, WomensSides.managed(career));
    }

    @Test
    void theUserPlaysTheWomensFixturesAndTheResultsAreTheWomens() {
        assertFalse(Season.OWN.isEmpty());
        assertTrue(Season.OWN.stream().allMatch(f -> WomensSeason.isWomens(f.id()) && f.involves(KENT_WOMEN)));
        // A league fixture against each of the nine others in each format, and whatever cup ties they reached
        assertTrue(Season.OWN.stream().filter(f -> !f.isCup()).count() >= 27);
    }

    @Test
    void theSeasonGoesOnTheManagersCv() {
        List<UserSeason> seasons = Season.AFTER.management().seasons();
        assertEquals(1, seasons.size());
        assertEquals(KENT_WOMEN, seasons.getFirst().clubId());
        assertEquals(Category.WOMEN, seasons.getFirst().division().category());
    }

    @Test
    void theBoardSetsTargetsForTheWomensSide() {
        Career career = Season.AFTER;
        assertTrue(career.management().targetsFor(KENT_WOMEN).isPresent());
    }

    @Test
    void theWeekIsDecidedAheadAroundTheUsersWomensFixtureAndPlaysAsItWouldHaveWithout() {
        Career career = Season.FOUNDED;
        for (int stop = 0; stop < 40 && career.week() <= 6; stop++) {
            Advance advance = Worlds.QUICK.advance(career, _ -> java.util.Optional.empty());
            career = advance.career();
            if (!(advance.decision() instanceof Decision.OwnFixture own)) {
                continue;
            }
            Career ahead = Worlds.QUICK.wantsDecidingAhead(career)
                    ? Worlds.QUICK.withDecided(career, career, Worlds.QUICK.decideAhead(career, () -> false)) : career;
            Set<Long> decided = ahead.decided().stream().map(d -> d.result().fixtureId()).collect(Collectors.toSet());
            assertFalse(decided.contains(own.fixture().id()), "the user's own fixture waits for them");
            // The men's week waits on no one of the user's
            Career at = ahead;
            assertTrue(at.competition().fixtures().stream().filter(f -> f.week() == at.week())
                    .allMatch(f -> decided.contains(f.id())));

            Advance withDecided = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(ahead, own.fixture().id()),
                    _ -> java.util.Optional.empty());
            Advance afresh = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(ahead.withoutDecided(), own.fixture().id()),
                    _ -> java.util.Optional.empty());
            if (withDecided.career().week() != ahead.week()) {
                assertEquals(afresh.career().women(), withDecided.career().women(), "week " + ahead.week());
                assertEquals(afresh.career().competition(), withDecided.career().competition());
                assertEquals(afresh.career().squads(), withDecided.career().squads());
            }
            career = Worlds.QUICK.simulateOwn(ahead, own.fixture().id());
        }
    }
}
