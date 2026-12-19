package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.SeasonHonours;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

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
                        .withRetirements(SeasonReview.retirements(start, retired));
            }
        };
    }
}
