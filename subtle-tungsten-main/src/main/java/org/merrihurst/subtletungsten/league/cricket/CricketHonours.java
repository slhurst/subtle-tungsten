package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.NewsItem;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.honours.SeasonHonours;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.List;
import java.util.Map;

/**
 * Cricket's season honours: each division's awards ({@link SeasonAwards}) and the season's review
 * ({@link SeasonReview}), as the rollover always made them.
 */
public final class CricketHonours implements SeasonHonours {

    public static final CricketHonours INSTANCE = new CricketHonours();

    private CricketHonours() {
    }

    @Override
    public Awarded award(Career ended) {
        List<SeasonReview.DivisionAwards> awards = SeasonAwards.of(ended);
        return new Awarded() {
            @Override
            public int won(int clubId) {
                return SeasonAwards.won(awards, clubId);
            }

            @Override
            public Career honour(Career career) {
                return SeasonAwards.honour(career, awards);
            }

            @Override
            public List<NewsItem> news(int clubId, int season) {
                return SeasonAwards.news(awards, clubId, season);
            }

            @Override
            public SeasonReview review(Career start, Map<Division, LeagueTable> tables, List<LeaguePlayer> retired) {
                return SeasonReview.of(start, tables).withDivisionAwards(SeasonAwards.of(awards, Category.MEN))
                        .withRetirements(SeasonReview.retirements(start, retired))
                        .withBests(SeasonReview.bests(start));
            }
        };
    }
}
