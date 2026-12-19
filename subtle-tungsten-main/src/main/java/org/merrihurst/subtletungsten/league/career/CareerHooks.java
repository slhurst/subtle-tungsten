package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * What a sport's own features do at the fixed points of a career's year: when it's founded, after each day's fixtures,
 * at the end of a week, when the season's verdicts are in, over the winter and as a new season begins. A feature
 * keeps its state in an extension slot, and these are how the core lets it act on that state without naming it, so
 * that cricket's record book and groundspeople live on cricket's side.
 * <p>
 * The engine calls every one of a sport's hooks, in the order the sport lists them, at each point, which is where it
 * called the feature itself before; a hook does nothing at a point it doesn't override. None of them may draw from a
 * generator the core uses: a feature that needs chance takes its own from {@link Streams}.
 */
public interface CareerHooks {

    /**
     * @param career the career just founded, before its coaches, academies and women's sides
     * @return the career with the feature's starting state
     */
    default Career founded(Career career) {
        return career;
    }

    /**
     * @param career   the career once the fixtures' results are in its competition
     * @param fixtures the fixtures just played, men's or women's
     * @param results  their full results, by fixture id
     * @return the career once the feature has taken in the results
     */
    default Career afterFixtures(Career career, List<Fixture> fixtures, Map<Long, FixtureResult> results) {
        return career;
    }

    /**
     * @param start  the career as the week began
     * @param career the career once the week has been played
     * @param clubs  the clubs, for their names
     * @return the news of what the week did to the feature, added last so it's read first
     */
    default List<NewsItem> weekNews(Career start, Career career, Clubs clubs) {
        return List.of();
    }

    /**
     * @param start  the career before the boards judged the season
     * @param career the career once they have, with the user's season on their record
     * @param season the season judged
     * @param week   the week its news is dated
     * @return the news of what the user's season earned them
     */
    default List<NewsItem> verdictNews(Career start, Career career, int season, int week) {
        return List.of();
    }

    /**
     * @param career the career once the players have developed over the winter
     * @param news   where the winter's news goes
     * @return the career once the feature has seen out the winter
     */
    default Career winter(Career career, List<NewsItem> news) {
        return career;
    }

    /**
     * @param ended  the career at the end of the season just played, its women's season settled
     * @param career the career in the new season's off-season, before its pre-season
     * @return the new season's career, keeping what the feature remembers of the last
     */
    default Career newSeason(Career ended, Career career) {
        return career;
    }

    /**
     * @param clubId the club paying
     * @return what the feature's staff at the club cost it a year, which the club's accounts pay week by week
     */
    default long annualWage(Career career, int clubId) {
        return 0;
    }

    /**
     * @return the names of the feature's people, so that a new player or member of staff is never given one
     */
    default Stream<String> names(Career career) {
        return Stream.empty();
    }

    /**
     * @return what all the sport's hooks' staff at the club cost it a year
     */
    static long annualWages(Career career, int clubId) {
        return career.sport().hooks().stream().mapToLong(h -> h.annualWage(career, clubId)).sum();
    }

    /**
     * @return the names of all the sport's hooks' people
     */
    static Stream<String> allNames(Career career) {
        return career.sport().hooks().stream().flatMap(h -> h.names(career));
    }
}
