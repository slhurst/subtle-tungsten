package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.SeasonDeduction;
import org.merrihurst.subtletungsten.league.career.WeeklyStep;
import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.ArrayList;
import java.util.List;

/**
 * The week's slow over rates: a side that fell short of the over rate in a Championship match loses a point for each
 * over it was short (see the engine's {@code OverRate}), which its result records.
 */
public final class WeeklyOverRates implements WeeklyStep {

    /** Why a deduction for a slow over rate is made. */
    public static final String REASON = "Slow over rate";

    @Override
    public Career apply(Career career, Week week) {
        List<SeasonDeduction> deductions = new ArrayList<>(career.competition().deductions());
        for (Fixture fixture : week.fixtures()) {
            FixtureResult result = week.results().get(fixture.id());
            if (result == null) {
                continue;
            }
            ScoreSummary card = ScoreSummary.of(result);
            deduct(deductions, week, Sides.home(fixture), card.homeOversShort());
            deduct(deductions, week, Sides.away(fixture), card.awayOversShort());
        }
        return deductions.size() == career.competition().deductions().size() ? career
                : career.withCompetition(career.competition().withDeductions(deductions));
    }

    private static void deduct(List<SeasonDeduction> deductions, Week week, int clubId, int oversShort) {
        if (oversShort == 0) {
            return;
        }
        deductions.add(new SeasonDeduction(week.season(), new PointsDeduction(clubId, oversShort, REASON)));
        week.news().add(new NewsItem(week.season(), week.week(), week.clubs().club(clubId).name() + " have been docked "
                + oversShort + (oversShort == 1 ? " point" : " points") + " for a slow over rate"));
    }
}
