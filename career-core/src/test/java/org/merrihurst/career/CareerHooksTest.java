package org.merrihurst.career;

import org.merrihurst.career.motorsport.Careers;
import org.merrihurst.career.sport.Sport;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class CareerHooksTest {

    private static final Career FOUNDED = Careers.founded();

    @Test
    void wagesAddUpOverEveryHook() {
        Career career = FOUNDED.withSport(with(List.of(new Staffed(300, "Ann"), new Staffed(40, "Bo"))));
        int club = career.competition().divisions().keySet().iterator().next();
        assertEquals(340, CareerHooks.annualWages(career, club));
    }

    @Test
    void namesComeFromEveryHook() {
        Career career = FOUNDED.withSport(with(List.of(new Staffed(1, "Ann"), new Staffed(1, "Bo"))));
        assertEquals(Set.of("Ann", "Bo"), CareerHooks.allNames(career).collect(Collectors.toSet()));
    }

    @Test
    void aSportWithoutHooksPaysNoOneAndNamesNoOne() {
        Career career = FOUNDED.withSport(with(List.of()));
        assertEquals(0, CareerHooks.annualWages(career, 1));
        assertEquals(0, CareerHooks.allNames(career).count());
    }

    @Test
    void aHookThatOverridesNothingChangesNothing() {
        CareerHooks nothing = new CareerHooks() {
        };
        List<NewsItem> news = new ArrayList<>();
        assertSame(FOUNDED, nothing.founded(FOUNDED));
        assertSame(FOUNDED, nothing.afterFixtures(FOUNDED, List.of(), Map.of()));
        assertSame(FOUNDED, nothing.winter(FOUNDED, news));
        assertSame(FOUNDED, nothing.newSeason(FOUNDED, FOUNDED));
        assertEquals(List.of(), nothing.weekNews(FOUNDED, FOUNDED, null));
        assertEquals(List.of(), nothing.verdictNews(FOUNDED, FOUNDED, 2027, 24));
        assertEquals(List.of(), news);
        assertEquals(0, nothing.annualWage(FOUNDED, 1));
        assertEquals(0, nothing.names(FOUNDED).count());
    }

    private static Sport with(List<CareerHooks> hooks) {
        Sport sport = FOUNDED.sport();
        return new Sport(sport.name(), sport.pyramid(), sport.formats(), sport.structure(), sport.table(),
                sport.points(), sport.championship(), sport.players(), sport.conditioning(), sport.lineUp(), sport.squads(),
                sport.athletes(), sport.statBook(), sport.glossary(), sport.coachRoles(), sport.sponsorSlots(), sport.extensions(),
                sport.weeklySteps(), sport.honours(), hooks);
    }

    /**
     * A feature with one member of staff on the same wage at every club.
     */
    private record Staffed(long wage, String name) implements CareerHooks {

        @Override
        public long annualWage(Career career, int clubId) {
            return wage;
        }

        @Override
        public Stream<String> names(Career career) {
            return Stream.of(name);
        }
    }
}
