package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Map;

/**
 * What a sport's events earn its clubs in a week: gates and what the crowds spend, shares of cup gates, prizes and
 * travel, before the career settles each club's accounts. Wages, sponsorship and central money are the career's own
 * and come from no source. Cricket's is {@link org.merrihurst.subtletungsten.league.cricket.MatchDayTakings}, which
 * works a two-sided fixture's crowd out at its home ground; a race's would pay prize money by finishing place and have
 * no gate of a team's own.
 */
public interface IncomeSource {

    /**
     * @param fills  the clubs' latest grounds' fills, by club id, which the source adds the week's to
     * @param news   the week's news so far, which the source may add to, in order
     * @return each club's takings from the week's fixtures, by club id
     */
    Map<Integer, Takings> takings(Career career, Clubs clubs, List<Fixture> fixtures, Map<Long, FixtureResult> results,
                                  Map<Integer, List<Double>> fills, List<NewsItem> news);

    /**
     * The women's week, taken once the men's is and the women's money is open for the season.
     *
     * @param clubs the clubs' men's takings, which a shared occasion such as a double-header may change
     * @param mens  the men's fixtures of the week
     * @return each women's side's takings, by side id
     */
    Map<Integer, Takings> womensTakings(Career career, Map<Integer, Takings> clubs, List<Fixture> mens);
}
