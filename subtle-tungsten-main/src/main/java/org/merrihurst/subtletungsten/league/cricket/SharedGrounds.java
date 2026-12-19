package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A club's two sides share its ground, which holds one match a day ({@code docs/womens-cricket.md}, "The calendar and
 * shared grounds"). The men's fixtures are drawn first and keep their days; a women's home fixture that falls on a day
 * its club's men are at home is played at the other side's ground instead, where that's free.
 * <p>
 * Two T20s on the same evening aren't a clash but a double-header, one crowd watching both.
 * <p>
 * Only the men's days need checking: a fixture moved to the away side's ground can't meet another women's fixture
 * there, since the only women's side that ground is home to is playing in it.
 */
public final class SharedGrounds {

    private SharedGrounds() {
    }

    /**
     * @param womens the women's league fixtures, as the scheduler drew them
     * @param mens   the men's fixtures of the same season
     * @return the women's fixtures, with home and away swapped where the home ground is taken and the away ground isn't
     */
    public static List<Fixture> arranged(List<Fixture> womens, List<Fixture> mens) {
        Map<Integer, Set<Integer>> busy = new HashMap<>();
        Map<Integer, Set<Integer>> evenings = new HashMap<>();
        for (Fixture fixture : mens) {
            if (fixture.neutralVenue()) {
                continue;
            }
            int club = Sides.home(fixture);
            busy.computeIfAbsent(club, _ -> new HashSet<>()).addAll(days(fixture));
            if (doubleHeader(fixture)) {
                evenings.computeIfAbsent(club, _ -> new HashSet<>()).add(start(fixture));
            }
        }
        List<Fixture> arranged = new ArrayList<>(womens.size());
        for (Fixture fixture : womens) {
            int home = ClubIds.clubOf(Sides.home(fixture));
            int away = ClubIds.clubOf(Sides.away(fixture));
            boolean clash = clashes(fixture, home, busy, evenings);
            arranged.add(clash && !clashes(fixture, away, busy, evenings) ? swapped(fixture) : fixture);
        }
        return List.copyOf(arranged);
    }

    /**
     * @return whether the fixture is a league T20, which can be played on the same evening as another as a
     * double-header
     */
    public static boolean doubleHeader(Fixture fixture) {
        return !fixture.isCup() && CricketFormats.T20.equals(fixture.format());
    }

    private static boolean clashes(Fixture fixture, int club, Map<Integer, Set<Integer>> busy,
                                   Map<Integer, Set<Integer>> evenings) {
        Set<Integer> taken = busy.getOrDefault(club, Set.of());
        if (doubleHeader(fixture) && evenings.getOrDefault(club, Set.of()).contains(start(fixture))) {
            return false;
        }
        return days(fixture).stream().anyMatch(taken::contains);
    }

    private static Fixture swapped(Fixture fixture) {
        return new Fixture(fixture.id(), fixture.season(), fixture.week(), fixture.format(), fixture.division(),
                fixture.cupRound(), Sides.away(fixture), Sides.home(fixture), fixture.neutralVenue());
    }

    private static int start(Fixture fixture) {
        return days(fixture).getFirst();
    }

    private static List<Integer> days(Fixture fixture) {
        return SeasonCalendar.days(fixture);
    }
}
