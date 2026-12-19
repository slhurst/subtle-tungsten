package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.records.Records;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.JobUpdate;
import org.merrihurst.subtletungsten.league.board.SeasonOutcome;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.SeasonAwards;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.records.Achievements;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The boards' verdicts on a season: how each side's went, the jobs lost and offered because of it, and the user's CV and
 * achievements.
 */
final class RolloverVerdicts {

    private RolloverVerdicts() {
    }

    /**
     * How every side's season went, by the side's id.
     *
     * @param ended     the career as its last week was played
     * @param start     the career once the women's season has been settled
     * @param tables    the men's final tables
     * @param awards    each division's awards, men's and women's
     * @param promoted  the men's clubs going up
     * @param relegated the men's clubs going down
     */
    static List<SeasonOutcome> outcomes(Career ended, Career start, Map<Division, LeagueTable> tables,
                                        List<SeasonReview.DivisionAwards> awards, Set<Integer> promoted,
                                        Set<Integer> relegated) {
        CupState cup = start.competition().cup();
        List<SeasonOutcome> outcomes = new ArrayList<>();
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                outcomes.add(new SeasonOutcome(club, standing.position(), table.standings().size(),
                        standing.position() == 1, promoted.contains(club), relegated.contains(club),
                        club == cup.winner(), cup.reached().getOrDefault(club, 0),
                        SeasonAwards.won(awards, club)));
            }
        }
        womensOutcomes(ended, start).forEach(o -> outcomes.add(o.withAwards(SeasonAwards.won(awards, o.clubId()))));
        outcomes.sort(java.util.Comparator.comparingInt(SeasonOutcome::clubId));
        return outcomes;
    }

    /**
     * @param ended     the career as its last week was played
     * @param start     the career once the women's season has been settled
     * @param divisions the division each men's club plays in next season
     * @return the career once the boards have judged the season
     */
    static Career judge(Career career, Career ended, Career start, Clubs clubs, List<SeasonOutcome> outcomes,
                        Map<Integer, Division> divisions, List<NewsItem> news, List<Decision> arrivals) {
        int season = start.season();
        // Every side's, men's and women's, as the job market has both
        Map<Integer, Division> sides = new HashMap<>(divisions);
        sides.putAll(start.women().divisions());
        JobUpdate update = JobMarket.endSeason(career.management(), outcomes, sides,
                Streams.of(career.seed(), Purpose.BOARD, season, 25));
        career = career.withManagement(update.state());
        WeeklyBoards.jobNews(career, clubs, update.events(), 24, news, arrivals);
        // The user's season is judged in the division they played it in, which for a women's side has changed already
        career = career.withManagement(CareerCv.afterSeason(start.withWomen(ended.women()), career.management(),
                outcomes));
        news.addAll(Records.achievementNews(Achievements.fromSeasons(start.management().seasons()),
                Achievements.fromSeasons(career.management().seasons()), season, Weekly.SEASON_WEEKS));
        return career;
    }

    /**
     * @param ended the career as the women's season ended
     * @param start the career once it has been settled, with its honours
     * @return how each women's side's season went, for its board
     */
    private static List<SeasonOutcome> womensOutcomes(Career ended, Career start) {
        List<Honour> honours = start.women().competition().honours();
        if (ended.women().divisions().isEmpty() || honours.isEmpty()) {
            return List.of();
        }
        List<ClubMove> moves = honours.getLast().moves();
        CupState cup = ended.women().competition().cup();
        List<SeasonOutcome> outcomes = new ArrayList<>();
        for (LeagueTable table : Tables.all(WomensSeason.view(ended), Category.WOMEN).values()) {
            for (Standing standing : table.standings()) {
                int side = standing.clubId();
                outcomes.add(new SeasonOutcome(side, standing.position(), table.standings().size(),
                        standing.position() == 1,
                        moves.stream().anyMatch(m -> m.clubId() == side && m.reason() == ClubMove.Reason.PROMOTED),
                        moves.stream().anyMatch(m -> m.clubId() == side && m.reason() == ClubMove.Reason.RELEGATED),
                        side == cup.winner(), cup.reached().getOrDefault(side, 0)));
            }
        }
        return outcomes;
    }
}
