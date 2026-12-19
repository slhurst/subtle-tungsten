package org.merrihurst.career.honours;

import org.merrihurst.career.Career;
import org.merrihurst.career.NewsItem;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.List;
import java.util.Map;

/**
 * What a sport makes of a finished season: the awards it gives its players, and the review its honours board keeps.
 * Cricket's are its season awards and review; a sport that gives none ({@link #NONE}) leaves its honours bare.
 */
public interface SeasonHonours {

    /**
     * A sport that gives no awards and keeps no review.
     */
    SeasonHonours NONE = _ -> new Awarded() {
        @Override
        public int won(int clubId) {
            return 0;
        }

        @Override
        public Career honour(Career career) {
            return career;
        }

        @Override
        public List<NewsItem> news(int clubId, int season) {
            return List.of();
        }

        @Override
        public Honour.Review review(Career start, Map<Division, LeagueTable> tables, List<LeaguePlayer> retired) {
            return null;
        }
    };

    /**
     * @param ended the career as its season's last week left it, judged with those who played it at the ages they
     *              were
     */
    Awarded award(Career ended);

    /**
     * A season's awards, once given.
     */
    interface Awarded {

        /**
         * @return how many of the awards a club's players won, which its board counts in its verdict
         */
        int won(int clubId);

        /**
         * @return the career with the winners' standing raised, before the winter's contracts are offered
         */
        Career honour(Career career);

        /**
         * @return what the user's club hears of the awards
         */
        List<NewsItem> news(int clubId, int season);

        /**
         * @param start   the career as the winter begins, before anyone has moved
         * @param tables  the season's final tables
         * @param retired the players who retired over the winter
         * @return the review the honours board keeps of the season, or null for a sport that keeps none
         */
        Honour.Review review(Career start, Map<Division, LeagueTable> tables, List<LeaguePlayer> retired);
    }
}
