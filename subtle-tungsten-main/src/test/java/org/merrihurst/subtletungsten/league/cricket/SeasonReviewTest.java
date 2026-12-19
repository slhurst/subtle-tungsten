package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SeasonReviewTest {

    private static final Career CAREER = Worlds.founded();

    private static PlayerPerformance performance(int player, int club, int runs, int highScore, int wickets,
                                                 int conceded) {
        return new PlayerPerformance(player, club, new CricketFigures(1, 0, runs, runs, highScore, 0, conceded,
                wickets, wickets, 0, 0));
    }

    private static FixtureResult result(long id, PlayerPerformance... performances) {
        return new FixtureResult(id, Outcome.HOME_WIN.between(1, 2), List.of(performances), "won", 1,
                new ScoreSummary(new SideScore(100, 5, 120), new SideScore(90, 10, 120)));
    }

    private static Fixture fixture(long id, Division division) {
        return new Fixture(id, CAREER.season(), 1, CricketFormats.ONE_DAY, division, division == null ? 1 : 0, 1,
                2, false);
    }

    /**
     * The career with the results added to its players' figures, each in the top division.
     */
    private static Career playing(FixtureResult... results) {
        Map<Integer, CareerRecord> records = CAREER.squads().records();
        for (FixtureResult result : results) {
            records = CareerRecord.after(records, fixture(result.fixtureId(), CountyPyramid.ONE), result,
                    CricketStatBook.INSTANCE);
        }
        return CAREER.withSquads(CAREER.squads().withRecords(records));
    }

    private static String name(int playerId) {
        return CAREER.market().players().stream().filter(p -> p.id() == playerId).map(Cricketer::player)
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
        List<SeasonReview.Row> top = review.tables().get(CountyPyramid.ONE);
        assertEquals(1, top.getFirst().position());
        assertEquals(tables.get(CountyPyramid.ONE).standings().getFirst().clubId(), top.getFirst().clubId());
        assertEquals(CAREER.competition().members(CountyPyramid.PYRAMID).get(CountyPyramid.ONE).size(), top.size());
    }

    @Test
    void anOldReviewReadsWithoutTablesOrAwards() {
        SeasonReview review = new SeasonReview(null, null, null, null);
        assertTrue(review.tables().isEmpty());
        assertTrue(review.awards().isEmpty());
        assertTrue(review.leaders().isEmpty());
    }

    @Test
    void anotherSeasonsFiguresDoNotCount() {
        int a = player(0);
        FixtureResult result = result(1, performance(a, 1, 40, 40, 0, 0));
        Fixture earlier = new Fixture(1, CAREER.season() - 1, 1, CricketFormats.ONE_DAY, CountyPyramid.ONE, 0, 1, 2,
                false);
        Career career = CAREER.withSquads(CAREER.squads().withRecords(CareerRecord.after(Map.of(), earlier, result,
                CricketStatBook.INSTANCE)));
        SeasonReview review = SeasonReview.of(career, Map.of());
        assertTrue(review.awards().isEmpty());
        assertTrue(review.leaders().isEmpty());
    }

    @Test
    void eachCompetitionHasItsLeadersAndTheCupComesLast() {
        int a = player(0);
        int b = player(1);
        int c = player(2);
        PlayerPerformance catcher = new PlayerPerformance(c, 3, new CricketFigures(1, 1, 5, 10, 5, 0, 0, 0, 0, 4, 0));
        Map<Integer, CareerRecord> records = CareerRecord.after(Map.of(), fixture(1, CountyPyramid.TWO),
                result(1, performance(a, 1, 80, 80, 0, 0), performance(b, 2, 20, 20, 4, 30), catcher),
                CricketStatBook.INSTANCE);
        records = CareerRecord.after(records, fixture(2, CountyPyramid.ONE),
                result(2, performance(b, 2, 10, 10, 2, 40)), CricketStatBook.INSTANCE);
        records = CareerRecord.after(records, fixture(3, null), result(3, performance(a, 1, 30, 30, 1, 10)),
                CricketStatBook.INSTANCE);
        SeasonReview review = SeasonReview.of(CAREER.withSquads(CAREER.squads().withRecords(records)), Map.of());

        assertEquals(java.util.Arrays.asList(CountyPyramid.ONE, CountyPyramid.TWO, null),
                review.leaders().stream().map(SeasonReview.Leaders::division).toList());
        SeasonReview.Leaders two = review.leaders().get(1);
        assertEquals(List.of(a, b, c), two.runs().stream().map(SeasonReview.Leader::playerId).toList());
        assertEquals(80, two.runs().getFirst().value());
        assertNull(two.runs().getFirst().average(), "never out");
        assertEquals(List.of(b), two.wickets().stream().map(SeasonReview.Leader::playerId).toList());
        assertEquals(7.5, two.wickets().getFirst().average());
        assertEquals(2, two.wickets().getFirst().clubId());
        assertEquals(List.of(c), two.catches().stream().map(SeasonReview.Leader::playerId).toList());
        assertEquals(4, two.catches().getFirst().value());
        assertEquals(5.0, two.runs().get(2).average());
        assertEquals(name(c), two.catches().getFirst().player());
        assertEquals(List.of(a), review.leaders().getLast().runs().stream().map(SeasonReview.Leader::playerId)
                .toList());
        assertEquals("110 runs", review.awards().getFirst().figure());
    }

    @Test
    void aListNamesOnlySoMany() {
        PlayerPerformance[] many = new PlayerPerformance[SeasonReview.LEADERS + 3];
        for (int i = 0; i < many.length; i++) {
            many[i] = performance(player(i), 1, 10 + i, 10 + i, 0, 0);
        }
        SeasonReview review = SeasonReview.of(playing(result(1, many)), Map.of());
        List<SeasonReview.Leader> runs = review.leaders().getFirst().runs();
        assertEquals(SeasonReview.LEADERS, runs.size());
        assertEquals(player(many.length - 1), runs.getFirst().playerId());
    }

    @Test
    void aPlayerIsShownWithTheClubHePlayedMostFor() {
        int a = player(0);
        Career career = playing(result(1, performance(a, 1, 10, 10, 0, 0)), result(2, performance(a, 2, 10, 10, 0, 0)),
                result(3, performance(a, 2, 10, 10, 0, 0)));
        SeasonReview review = SeasonReview.of(career, Map.of());
        assertEquals(2, review.leaders().getFirst().runs().getFirst().clubId());
        assertEquals(3, review.leaders().getFirst().runs().getFirst().matches());
        assertEquals(2, review.awards().getFirst().clubId());
    }
}
