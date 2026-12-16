package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.records.RecordBook;
import org.merrihurst.subtletungsten.league.records.RecordKind;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordsTest {

    private static Career with(Career career, Map<Integer, CareerRecord> records) {
        return career.withSquads(career.squads().withRecords(records));
    }

    private static CareerRecord runs(int club, int runs) {
        return new CareerRecord(List.of(new CareerRecord.Entry(2027, club, null, CompetitionFormat.T20,
                new CareerLine(20, 20, 20, runs, runs, 50, 0, 0, 0, 0, 0, 0))));
    }

    private static RecordBook.Mark score(int value, int club) {
        return new RecordBook.Mark(RecordKind.HIGHEST_SCORE, Category.MEN, CompetitionFormat.T20, 0, 0, value, 1,
                List.of(new RecordBook.Holder(7, "A Batter")), club, 0, 2027, 1);
    }

    @Test
    void theWeeksBrokenRecordsAndTheSidesNewLeadingScorerAreNews() {
        Career founded = Worlds.founded();
        int club = founded.userClub().orElseThrow();
        List<LeaguePlayer> squad = founded.market().players().stream().limit(2).toList();
        Career before = with(founded, Map.of(squad.get(0).id(), runs(club, 600), squad.get(1).id(), runs(club, 590)))
                .withRecordBook(RecordBook.EMPTY.with(List.of(score(90, club))));
        Career after = with(before, Map.of(squad.get(0).id(), runs(club, 600), squad.get(1).id(), runs(club, 610)))
                .withRecordBook(before.recordBook().with(List.of(score(101, club))));

        List<NewsItem> news = Records.news(before, after, new Clubs(Worlds.CLUBS, after));

        assertEquals(2, news.size());
        assertTrue(news.get(0).text().startsWith("New record: A Batter's 101 not out"), news.get(0).text());
        assertTrue(news.get(1).text().startsWith(squad.get(1).player().name()), news.get(1).text());
    }

    @Test
    void anotherClubsPartnershipIsNotNews() {
        Career founded = Worlds.founded();
        int other = founded.userClub().orElseThrow() + 1;
        Career before = founded.withRecordBook(RecordBook.EMPTY.with(List.of(stand(120, other))));
        Career after = before.withRecordBook(before.recordBook().with(List.of(stand(130, other))));

        assertEquals(List.of(), Records.news(before, after, new Clubs(Worlds.CLUBS, after)));
    }

    private static RecordBook.Mark stand(int value, int club) {
        return new RecordBook.Mark(RecordKind.PARTNERSHIP, Category.MEN, CompetitionFormat.T20, 0, 1, value, 0,
                List.of(new RecordBook.Holder(7, "A"), new RecordBook.Holder(8, "B")), club, 0, 2027, 1);
    }

    @Test
    void thoseWhoLeaveTheGameAreRememberedByName() {
        Career founded = Worlds.founded();
        LeaguePlayer player = founded.world().amateurRosters().getFirst().players().getFirst();
        Career before = with(founded, Map.of(player.id(), runs(1, 10)));
        Career after = before.withWorld(new World(before.world().amateurClubs(), before.world().amateurGrounds(),
                List.of(), before.world().history()));

        assertEquals(player.player().name(), Records.remembering(before, after).recordBook().former()
                .get(player.id()));
    }

    @Test
    void aSeasonOfCricketLeavesEveryRecordDescribable() {
        Career career = Worlds.endOfFirstSeason();
        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        Career found = Records.found(career);

        assertTrue(!found.recordBook().marks().isEmpty());
        found.recordBook().marks().forEach(m -> assertTrue(!Records.describe(m, clubs).isBlank()));
    }
}
