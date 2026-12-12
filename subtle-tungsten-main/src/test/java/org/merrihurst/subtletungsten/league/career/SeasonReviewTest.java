package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.league.SideScore;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SeasonReviewTest {

    private static final Career CAREER = Worlds.founded();

    private static PlayerPerformance performance(int player, int club, int runs, int highScore, int wickets,
                                                 int conceded) {
        return new PlayerPerformance(player, club, 1, 0, runs, runs, highScore, 0, conceded, wickets, wickets, 0, 0);
    }

    private static FixtureResult result(long id, PlayerPerformance... performances) {
        return new FixtureResult(id, Outcome.HOME_WIN, new SideScore(100, 5, 120), new SideScore(90, 10, 120),
                List.of(performances), "won", 1);
    }

    private static Career playing(FixtureResult... results) {
        return CAREER.withCompetition(CAREER.competition().withResults(List.of(results)));
    }

    private static String name(int playerId) {
        return CAREER.market().players().stream().filter(p -> p.id() == playerId).map(LeaguePlayer::player)
                .findFirst().orElseThrow().name();
    }

    private static int player(int index) {
        return CAREER.market().players().get(index).id();
    }

    @Test
    void aSeasonWithoutResultsHasNoAwards() {
        assertTrue(SeasonReview.of(CAREER, Map.of()).awards().isEmpty());
    }

    @Test
    void theTopRunScorerAddsUpTheSeason() {
        int a = player(0);
        int b = player(1);
        Career career = playing(result(1, performance(a, 1, 40, 40, 0, 0), performance(b, 2, 70, 70, 0, 0)),
                result(2, performance(a, 1, 50, 50, 0, 0), performance(b, 2, 10, 10, 0, 0)));
        SeasonReview.Award award = SeasonReview.of(career, Map.of()).awards().getFirst();
        assertEquals("Top run-scorer", award.title());
        assertEquals(name(a), award.player());
        assertEquals(1, award.clubId());
        assertEquals("90 runs", award.figure());
    }

    @Test
    void aTiedRunTotalGoesToTheLowerId() {
        int a = player(0);
        int b = player(1);
        Career career = playing(result(1, performance(a, 1, 50, 50, 0, 0), performance(b, 2, 50, 50, 0, 0)));
        SeasonReview.Award award = SeasonReview.of(career, Map.of()).awards().getFirst();
        assertEquals(name(Math.min(a, b)), award.player());
    }

    @Test
    void wicketsAreSettledByRunsConcededWhenTied() {
        int a = player(0);
        int b = player(1);
        Career career = playing(result(1, performance(a, 1, 0, 0, 3, 60), performance(b, 2, 0, 0, 3, 20)));
        SeasonReview review = SeasonReview.of(career, Map.of());
        SeasonReview.Award award = review.awards().getFirst();
        assertEquals("Top wicket-taker", award.title());
        assertEquals(name(b), award.player());
        assertEquals("3 wickets", award.figure());
        assertEquals(1, review.awards().size(), "no runs, so no batting awards");
    }

    @Test
    void theHighestScoreIsTheBestSingleInnings() {
        int a = player(0);
        int b = player(1);
        Career career = playing(result(1, performance(a, 1, 120, 60, 0, 0), performance(b, 2, 100, 100, 0, 0)));
        List<SeasonReview.Award> awards = SeasonReview.of(career, Map.of()).awards();
        SeasonReview.Award best = awards.getLast();
        assertEquals("Highest score", best.title());
        assertEquals(name(b), best.player());
        assertEquals("100 runs", best.figure());
        assertEquals(2, best.clubId());
    }

    @Test
    void aPlayerNoLongerInTheGameIsStillCredited() {
        Career career = playing(result(1, performance(-77, 3, 30, 30, 0, 0)));
        assertEquals("A player of the past", SeasonReview.of(career, Map.of()).awards().getFirst().player());
    }

    @Test
    void theFinalTablesAreKeptInOrder() {
        Map<Division, LeagueTable> tables = Tables.all(CAREER);
        SeasonReview review = SeasonReview.of(CAREER, tables);
        assertEquals(tables.size(), review.tables().size());
        List<SeasonReview.Row> top = review.tables().get(Division.ONE);
        assertEquals(1, top.getFirst().position());
        assertEquals(tables.get(Division.ONE).standings().getFirst().clubId(), top.getFirst().clubId());
        assertEquals(CAREER.competition().members().get(Division.ONE).size(), top.size());
    }

    @Test
    void anOldReviewReadsWithoutTablesOrAwards() {
        SeasonReview review = new SeasonReview(null, null);
        assertTrue(review.tables().isEmpty());
        assertTrue(review.awards().isEmpty());
    }
}
