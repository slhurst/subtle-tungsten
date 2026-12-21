package org.merrihurst.career;

import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.records.Records;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.subtletungsten.league.cricket.records.Achievement;
import org.merrihurst.subtletungsten.league.cricket.records.Feat;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.merrihurst.subtletungsten.league.cricket.records.RecordKind;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordsTest {

    private static Career with(Career career, Map<Integer, CareerRecord> records) {
        return career.withSquads(career.squads().withRecords(records));
    }

    private static CareerRecord runs(int club, int runs) {
        return new CareerRecord(List.of(new CareerRecord.Entry(2027, club, null, CricketFormats.T20,
                new CricketLine(20, 20, 20, runs, runs, 50, 0, 0, 0, 0, 0, 0))));
    }

    private static RecordBook.Mark score(int value, int club) {
        return new RecordBook.Mark(RecordKind.HIGHEST_SCORE, Category.MEN, CricketFormats.T20, 0, 0, value, 1,
                List.of(new RecordBook.Holder(7, "A Batter")), club, 0, 2027, 1);
    }

    @Test
    void theWeeksBrokenRecordsAndTheSidesNewLeadingScorerAreNews() {
        Career founded = Worlds.founded();
        int club = founded.userClub().orElseThrow();
        List<LeaguePlayer> squad = founded.market().players().stream().limit(2).toList();
        Career before = with(founded, Map.of(squad.get(0).id(), runs(club, 600), squad.get(1).id(), runs(club, 590)))
                .withExtension(RecordBook.EXTENSION, RecordBook.EMPTY.with(List.of(score(90, club))));
        Career after = with(before, Map.of(squad.get(0).id(), runs(club, 600), squad.get(1).id(), runs(club, 610)))
                .withExtension(RecordBook.EXTENSION,
                        before.extension(RecordBook.EXTENSION).with(List.of(score(101, club))));

        List<NewsItem> news = Records.news(before, after, new Clubs(Worlds.CLUBS, after));

        assertEquals(2, news.size());
        assertTrue(news.get(0).text().startsWith("New record: A Batter's 101 not out"), news.get(0).text());
        assertTrue(news.get(1).text().startsWith(squad.get(1).name()), news.get(1).text());
    }

    @Test
    void anotherClubsPartnershipIsNotNews() {
        Career founded = Worlds.founded();
        int other = founded.userClub().orElseThrow() + 1;
        Career before = founded.withExtension(RecordBook.EXTENSION, RecordBook.EMPTY.with(List.of(stand(120, other))));
        Career after = before.withExtension(RecordBook.EXTENSION,
                before.extension(RecordBook.EXTENSION).with(List.of(stand(130, other))));

        assertEquals(List.of(), Records.news(before, after, new Clubs(Worlds.CLUBS, after)));
    }

    private static RecordBook.Mark stand(int value, int club) {
        return new RecordBook.Mark(RecordKind.PARTNERSHIP, Category.MEN, CricketFormats.T20, 0, 1, value, 0,
                List.of(new RecordBook.Holder(7, "A"), new RecordBook.Holder(8, "B")), club, 0, 2027, 1);
    }

    @Test
    void thoseWhoLeaveTheGameAreRememberedByName() {
        Career founded = Worlds.founded();
        LeaguePlayer player = founded.world().amateurRosters().getFirst().players().getFirst();
        Career before = with(founded, Map.of(player.id(), runs(1, 10)));
        Career after = before.withWorld(new World(before.world().amateurClubs(), before.world().amateurGrounds(),
                List.of(), before.world().history()));

        assertEquals(player.name(), Records.remembering(before, after).extension(RecordBook.EXTENSION).former()
                .get(player.id()));
    }

    @Test
    void theSeasonsBestsGoToItsReviewAndAreLetGoAfter() {
        Career founded = Worlds.founded();
        int club = founded.userClub().orElseThrow();
        Fixture ours = founded.competition().fixtures().stream().filter(f -> Sides.home(f) == club).findFirst()
                .orElseThrow();
        LeaguePlayer batter = founded.market().players().getFirst();
        InningsScore innings = new InningsScore(club, 180, 3, 120, false,
                List.of(new InningsScore.Batting(batter.id(), batter.name(), 80, 50, false)), List.of());
        Career after = Records.after(founded, List.of(ours), Map.of(ours.id(), new FixtureResult(ours.id(),
                Outcome.DRAW.classify(ours), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings)))));

        List<SeasonReview.BestList> kept = SeasonReview.bests(after);

        assertEquals(List.of(0, club), kept.stream().map(SeasonReview.BestList::clubId).toList());
        assertEquals(new SeasonReview.Best(batter.name(), 80, 0, 0, club, Sides.away(ours), ours.week()),
                kept.getFirst().top().getFirst());
        Bests next = Records.remembering(after, after).extension(Bests.EXTENSION);
        assertFalse(next.boards().isEmpty());
        assertTrue(next.boards().stream().noneMatch(b -> b.key().reach().seasonal()));
    }

    @Test
    void aSeasonOfCricketLeavesEveryRecordDescribable() {
        Career career = Worlds.withRecordsFromFigures(Worlds.endOfFirstSeason());
        Clubs clubs = new Clubs(Worlds.CLUBS, career);

        assertFalse(career.extension(RecordBook.EXTENSION).marks().isEmpty());
        career.extension(RecordBook.EXTENSION).marks().forEach(m -> assertTrue(!Records.describe(m, clubs).isBlank()));
    }

    @Test
    void theHeadToHeadKeepsTheWicketsOfTheUsersSidesMatchesAlone() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture ours = career.competition().fixtures().stream()
                .filter(f -> f.involves(club)).findFirst().orElseThrow();
        Fixture theirs = career.competition().fixtures().stream()
                .filter(f -> Sides.home(f) != club && Sides.away(f) != club).findFirst().orElseThrow();

        Career after = Records.after(career, List.of(ours, theirs),
                Map.of(ours.id(), wicket(ours, 1, 2), theirs.id(), wicket(theirs, 3, 4)));

        assertEquals(Map.of(1, Map.of(2, new Dismissals(1, 1))), after.extension(Matchups.EXTENSION).byBatter());
    }

    private static FixtureResult wicket(Fixture fixture, int batter, int bowler) {
        InningsScore innings = new InningsScore(Sides.home(fixture), 10, 1, 12, false, List.of(), List.of(),
                List.of(), List.of(new InningsScore.Dismissal(batter, bowler, true)));
        return new FixtureResult(fixture.id(), Outcome.DRAW.classify(fixture), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings)));
    }

    @Test
    void anAchievementOfAMatchIsKeptAndToldOfOnce() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture ours = career.competition().fixtures().stream().filter(f -> Sides.home(f) == club).findFirst()
                .orElseThrow();
        FixtureResult won = new FixtureResult(ours.id(), Outcome.HOME_WIN.classify(ours), List.of(),
                "Us won by 10 wickets", 1, new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of()));

        Career after = Records.after(career, List.of(ours), Map.of(ours.id(), won));

        assertEquals(List.of(new Feat(Achievement.TEN_WICKETS, ours.season(), ours.week(), club, Sides.away(ours))),
                after.extension(Feats.EXTENSION).earned());
        assertEquals(List.of("Achievement earned: Without loss"), Records.news(career, after,
                new Clubs(Worlds.CLUBS, after)).stream().map(NewsItem::text).toList());
        assertEquals(after.extension(Feats.EXTENSION),
                Records.after(after, List.of(ours), Map.of(ours.id(), won)).extension(Feats.EXTENSION));
    }

    @Test
    void aFixtureOfTheUsersSideIsSetUpWithTheHistoryBetweenItsPlayers() {
        Career founded = Worlds.founded();
        int club = founded.userClub().orElseThrow();
        Fixture fixture = founded.competition().fixtures().stream()
                .filter(f -> f.involves(club)).findFirst().orElseThrow();
        FixtureSetup plain = setup(founded, fixture);
        LeaguePlayer batter = plain.home().xi().getFirst();
        LeaguePlayer bowler = plain.away().xi().getLast();
        Career career = founded.withExtension(Matchups.EXTENSION, new Matchups(Map.of(batter.id(),
                Map.of(bowler.id(), new Dismissals(3, 2)))));

        assertTrue(plain.history().nothingKnown());
        assertEquals(new Dismissals(3, 2),
                setup(career, fixture).history().of(batter.name(), bowler.name()));
        assertEquals(setup(career, fixture).history(),
                FixtureSimulator.fitnessOf(setup(career, fixture)).history());
    }

    private static FixtureSetup setup(Career career, Fixture fixture) {
        ComputerChoices computer = new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE);
        return new Matchmaking(career, new Clubs(Worlds.CLUBS, career),
                MarketBook.open(career.market(), CricketSport.SQUADS, career.week()), _ -> computer)
                .setup(fixture, career.squads().conditions());
    }
}
