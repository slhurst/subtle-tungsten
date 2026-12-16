package org.merrihurst.subtletungsten.league.career;

import java.util.List;

/**
 * Part of getting a season under way. {@link Rollover#begin} runs its steps in a fixed order, each on the career the one
 * before left, as {@link Weekly} runs its {@link WeeklyStep}s.
 */
interface PreSeasonStep {

    /**
     * @param news the pre-season's news so far, which a step adds its own to, in order
     * @return the career after this step, still in the same off-season
     */
    Career apply(Career career, List<NewsItem> news);
}
