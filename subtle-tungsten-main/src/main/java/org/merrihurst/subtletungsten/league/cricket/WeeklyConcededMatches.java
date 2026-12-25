package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Competition;
import org.merrihurst.career.SeasonDeduction;
import org.merrihurst.career.WeeklyStep;
import org.merrihurst.career.Women;
import org.merrihurst.career.competition.PointsDeduction;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.NewsItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The week's matches conceded for want of players ({@link ConcededMatch}): a club that gives up a league match loses points
 * as well as the match. A cup tie has no table to lose them from, and going out is penalty enough.
 */
public final class WeeklyConcededMatches implements WeeklyStep {

    /** Why a deduction for conceding is made. */
    public static final String REASON = "Conceded a match";

    @Override
    public Career apply(Career career, Week week) {
        Career men = career.withCompetition(docked(career.competition(), week));
        // The women's sides have played by now too, in a competition of their own
        Women women = men.women();
        return women.founded() ? men.withWomen(new Women(docked(women.competition(), week), women.market(),
                women.outside())) : men;
    }

    private static Competition docked(Competition competition, Week week) {
        Map<Long, FixtureResult> results = competition.results().stream()
                .collect(Collectors.toMap(FixtureResult::fixtureId, r -> r));
        List<SeasonDeduction> deductions = new ArrayList<>(competition.deductions());
        for (Fixture fixture : competition.fixtures()) {
            FixtureResult result = results.get(fixture.id());
            if (fixture.week() != week.week() || fixture.isCup() || result == null) {
                continue;
            }
            int points = penalty(fixture);
            for (int club : ScoreSummary.of(result).conceded()) {
                deductions.add(new SeasonDeduction(week.season(), new PointsDeduction(club, points, REASON)));
                week.news().add(new NewsItem(week.season(), week.week(), week.clubs().club(club).name()
                        + " have been docked " + points + " points for conceding a match"));
            }
        }
        return deductions.size() == competition.deductions().size() ? competition
                : competition.withDeductions(deductions);
    }

    /**
     * @return what conceding a match costs: half a win in its format, rounded up, on top of the win the other side has.
     * Enough that no club would choose it over a likely defeat, but well short of what going into administration costs
     */
    public static int penalty(Fixture fixture) {
        return (PointsSystem.STANDARD.of(fixture.format()).win() + 1) / 2;
    }
}
