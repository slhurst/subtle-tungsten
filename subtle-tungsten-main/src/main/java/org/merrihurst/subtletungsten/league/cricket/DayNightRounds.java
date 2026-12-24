package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.CareerHooks;
import org.merrihurst.career.extension.Extension;
import org.merrihurst.career.finance.Stadium;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.versus.Sides;

import java.util.List;
import java.util.Map;

/**
 * The County Championship's day-night round: once a season, in the high summer, the professional divisions' four-day
 * matches at grounds with floodlights are played into the evening with a pink ball ({@code docs/day-night.md}). The
 * League says which grounds they are before the season starts, so lights put up during it wait for the next one, and a
 * fixture is never moved: it's the match that would have been played there anyway.
 * <p>
 * Only the season's grounds are kept, from which its day-night fixtures follow. A career saved before there were any has
 * none until its next season starts, so the season it's in plays out as it was drawn up.
 *
 * @param season  the season the grounds were named for
 * @param grounds the clubs whose grounds host the round's matches with a pink ball, in order
 */
public record DayNightRounds(int season, List<Integer> grounds) {

    /** The week of the round: late July, the last of the four-day weeks before the evenings draw in. */
    public static final int WEEK = 17;

    private static final DayNightRounds NONE = new DayNightRounds(0, List.of());

    /**
     * The rounds' slot on a career, which only cricket's careers have.
     */
    public static final Extension<DayNightRounds> EXTENSION = new Extension<>("dayNight", DayNightRounds.class, NONE);

    /** Names the grounds as a career is founded and as each season starts. */
    static final CareerHooks HOOKS = new CareerHooks() {
        @Override
        public Career founded(Career career) {
            return named(career);
        }

        @Override
        public Career newSeason(Career ended, Career career) {
            return named(career);
        }
    };

    public DayNightRounds {
        grounds = grounds == null ? List.of() : List.copyOf(grounds);
    }

    /**
     * @return the career with its season's grounds named: every professional club's that has floodlights now
     */
    private static Career named(Career career) {
        List<Integer> lit = career.competition().divisions().entrySet().stream()
                .filter(e -> e.getValue().professional())
                .map(Map.Entry::getKey)
                .filter(club -> {
                    Stadium stadium = career.money().stadiums().get(club);
                    return stadium != null && stadium.ground().floodlights();
                }).sorted().toList();
        return career.withExtension(EXTENSION, new DayNightRounds(career.season(), lit));
    }

    /**
     * @return a day-night fixture's badge in a list of them, or {@code null} for any other fixture
     */
    public static String badge(Career career, Fixture fixture) {
        return isDayNight(career, fixture) ? "Day-night, pink ball" : null;
    }

    /**
     * @return a sentence on a day-night fixture for the user about to play it, or {@code null} for any other fixture
     */
    public static String note(Career career, Fixture fixture) {
        return isDayNight(career, fixture) ? "It's a day-night match with a pink ball, which swings and seams the most"
                + " under the floodlights." : null;
    }

    /**
     * @return whether the fixture is a day-night match
     */
    public static boolean isDayNight(Career career, Fixture fixture) {
        if (fixture.isCup() || fixture.neutralVenue() || fixture.week() != WEEK
                || !CricketFormats.FOUR_DAY.equals(fixture.format())) {
            return false;
        }
        DayNightRounds rounds = career.extension(EXTENSION);
        return rounds.season() == fixture.season() && rounds.grounds().contains(Sides.home(fixture));
    }
}
