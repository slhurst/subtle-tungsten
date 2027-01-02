package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.cricket.rules.Rule;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleChange;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.career.squad.DressingRoom;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.league.cricket.records.Achievement;
import org.merrihurst.subtletungsten.league.cricket.records.Feat;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.subtletungsten.league.cricket.records.Splits;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.merrihurst.career.Career;
import org.merrihurst.career.OwnFixture;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.career.extension.Extension;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.career.store.CareerStore.CareerStoreException;
import org.merrihurst.career.store.CareerStore.StoredResult;
import org.merrihurst.career.store.CareerStore.StoredSnapshot;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CareerMapperTest {

    @Test
    void aCareerReadsBackAsItWas() {
        Career career = Worlds.founded();
        StoredSnapshot snapshot = CareerMapper.encode(career);
        assertEquals(CareerMapper.FORMAT_VERSION, snapshot.formatVersion());
        assertEquals(career.season(), snapshot.season());
        assertTrue(snapshot.seasonStart(), "it's the pre-season");
        Career read = CareerMapper.decode(snapshot);
        assertEquals(career, read);
    }

    @Test
    void aCareersSportIsSavedByName() {
        Career career = Worlds.founded();
        StoredSnapshot snapshot = CareerMapper.encode(career);
        assertTrue(CareerMapper.decompress(snapshot.data()).contains("\"sport\":\"cricket\""));
        assertSame(CricketSport.SPORT, CareerMapper.decode(snapshot).sport());
    }

    @Test
    void aCareerOfAnotherSportIsRefused() throws Exception {
        StoredSnapshot snapshot = CareerMapper.encode(Worlds.founded());
        String json = json(snapshot).replace("\"sport\":\"cricket\"", "\"sport\":\"motorsport\"");
        StoredSnapshot other = new StoredSnapshot(snapshot.season(), snapshot.week(), snapshot.seasonStart(),
                snapshot.formatVersion(), gzip(json));
        CareerStoreException refused = assertThrows(CareerStoreException.class, () -> CareerMapper.decode(other));
        assertEquals(CareerMapper.OTHER_SPORT, refused.getMessage());
    }

    @Test
    void aCareerNamingNoSportIsRefused() throws Exception {
        StoredSnapshot snapshot = CareerMapper.encode(Worlds.founded());
        String json = json(snapshot).replace(",\"sport\":\"cricket\"", "");
        assertFalse(json.contains("\"sport\""));
        StoredSnapshot other = new StoredSnapshot(snapshot.season(), snapshot.week(), snapshot.seasonStart(),
                snapshot.formatVersion(), gzip(json));
        CareerStoreException refused = assertThrows(CareerStoreException.class, () -> CareerMapper.decode(other));
        assertEquals(CareerMapper.OTHER_SPORT, refused.getMessage());
    }

    @Test
    void aCricketersAttributesAreSavedAsThePlayerTheyWrap() throws Exception {
        Career career = Worlds.founded();
        LeaguePlayer first = career.market().players().getFirst();
        String json = json(CareerMapper.encode(career));
        assertTrue(json.contains("\"athlete\":{\"name\":\"" + first.name() + "\""), "no wrapper is written");
        LeaguePlayer read = CareerMapper.decode(CareerMapper.encode(career)).market().players().getFirst();
        assertEquals(Cricketer.player(first), Cricketer.player(read));
    }

    @Test
    void wherePlayersPreferToBatReadsBackAsItWas() {
        Career career = Worlds.founded();
        Map<Integer, BattingPreference> before = preferences(career);
        assertTrue(before.values().stream().anyMatch(p -> !p.none()), "a founded world's batters mind where they bat");
        assertEquals(before, preferences(CareerMapper.decode(CareerMapper.encode(career))));
    }

    /**
     * A career saved before preferences reads back with nobody minding where they bat, as nobody then did.
     */
    @Test
    void aCareerSavedBeforePreferencesReadsBackWithNone() throws Exception {
        StoredSnapshot snapshot = CareerMapper.encode(Worlds.founded());
        String json = json(snapshot).replaceAll(",\"preference\":\\{[^}]*}", "");
        assertFalse(json.contains("\"preference\""));
        StoredSnapshot older = new StoredSnapshot(snapshot.season(), snapshot.week(), snapshot.seasonStart(),
                snapshot.formatVersion(), gzip(json));
        preferences(CareerMapper.decode(older)).values().forEach(p -> assertSame(BattingPreference.NONE, p));
    }

    /**
     * Batters could once prefer the lower order, and a career saved then is put right as it's read.
     */
    @Test
    void aBatterSavedPreferringTheLowerOrderReadsBackPreferringAHigherPlace() throws Exception {
        Career career = Worlds.founded();
        StoredSnapshot snapshot = CareerMapper.encode(career);
        String json = json(snapshot).replace("\"role\":\"MIDDLE_ORDER\"", "\"role\":\"LOWER_ORDER\"");
        assertTrue(json.contains("\"LOWER_ORDER\""));
        Map<Integer, BattingPreference> read = preferences(CareerMapper.decode(new StoredSnapshot(snapshot.season(),
                snapshot.week(), snapshot.seasonStart(), snapshot.formatVersion(), gzip(json))));
        preferences(career).forEach((id, before) -> {
            assertNotEquals(BattingRole.LOWER_ORDER, read.get(id).role());
            assertEquals(before.strength(), read.get(id).strength());
        });
    }

    private static Map<Integer, BattingPreference> preferences(Career career) {
        return career.market().players().stream()
                .collect(Collectors.toMap(LeaguePlayer::id, p -> Cricketer.player(p).preference()));
    }

    @Test
    void aSavedCareerIsSmallEnoughToWriteEveryWeek() {
        // A whole world compresses to well under a few megabytes
        assertTrue(CareerMapper.encode(Worlds.founded()).data().length() < 3_000_000);
    }

    private static Career withRecords(Map<Integer, CareerRecord> records) {
        Career career = Worlds.founded();
        return career.withSquads(career.squads().withRecords(records));
    }

    private static final CricketLine LINE = new CricketLine(3, 4, 2, 120, 150, 70, 60, 45, 3, 2, 1, 1);

    @Test
    void playersFiguresReadBackAsTheyWere() {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, CountyPyramid.TWO, CricketFormats.T20, LINE),
                new CareerRecord.Entry(2028, 5, null, CricketFormats.FOUR_DAY, LINE)))));
        assertEquals(career.squads().records(), CareerMapper.decode(CareerMapper.encode(career)).squads().records());
    }

    @Test
    void playersFiguresAreSavedAsBareNumbers() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, null, CricketFormats.T20, LINE)))));
        String json = json(CareerMapper.encode(career));
        assertTrue(json.contains("[2027,4,null,\"T20\",3,4,2,120,150,70,60,45,3,2,1,1]"), "an entry is an array");
    }

    @Test
    void theRunsOfTheBestFiguresFollowTheOtherNumbersWhereKnown() throws Exception {
        CricketLine known = new CricketLine(3, 4, 2, 120, 150, 70, 60, 45, 3, 2, 1, 1, 17);
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, null, CricketFormats.T20, known)))));
        StoredSnapshot saved = CareerMapper.encode(career);
        assertTrue(json(saved).contains("[2027,4,null,\"T20\",3,4,2,120,150,70,60,45,3,2,1,1,17]"));
        assertEquals(career.squads().records(), CareerMapper.decode(saved).squads().records());
    }

    @Test
    void theHistoryOfFixturesKeepsNoPartnerships() {
        InningsScore innings = new InningsScore(18, 245, 6, 300, true, List.of(), List.of(),
                List.of(new InningsScore.Partnership(1, 90, 1, "A", 2, "B", false)));
        FixtureResult result = new FixtureResult(9, Outcome.DRAW.between(1, 2), List.of(), "Match drawn", 4,
                new ScoreSummary(new SideScore(245, 6, 300), SideScore.NONE, List.of(innings)));

        FixtureResult read = CareerMapper.decode(CareerMapper.encode(2027, 3, result));
        assertEquals(List.of(), ScoreSummary.of(read).innings().getFirst().partnerships());
    }

    @Test
    void figuresWithTooManyNumbersAreRefused() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, null, CricketFormats.T20, LINE)))));
        String json = json(CareerMapper.encode(career));
        for (String damaged : new String[]{json.replace("3,2,1,1]", "3,2,1,1,9,9]"), json.replace("3,2,1,1]", "3,2,1]"),
                json.replace("[2027,4,null,\"T20\",3", "[2027,4,null,\"T20\",\"x\""),
                json.replace("[2027,4,null,\"T20\",3,4,2,120,150,70,60,45,3,2,1,1]", "{\"division\":null}")}) {
            assertNotEquals(json, damaged);
            assertThrows(CareerStoreException.class,
                    () -> CareerMapper.decode(new StoredSnapshot(2027, 0, true, CareerMapper.FORMAT_VERSION,
                            gzip(damaged))), damaged);
        }
    }

    @Test
    void aDressingRoomIsSaved() {
        DressingRoom room = new DressingRoom(Map.of(7, new DressingRoom.Mood(-0.7, true,
                DressingRoom.Grievance.UNDERPAID)), 3, Map.of(7, new DressingRoom.Signing(2027, 62_500)));
        Career career = Worlds.founded();
        Career read = CareerMapper.decode(CareerMapper.encode(
                career.withSquads(career.squads().withDressingRoom(room))));
        assertEquals(room, read.squads().dressingRoom());
    }

    private static String json(StoredSnapshot snapshot) throws Exception {
        try (var in = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(
                java.util.Base64.getDecoder().decode(snapshot.data())))) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static String gzip(String json) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var out = new java.util.zip.GZIPOutputStream(bytes)) {
            out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    @Test
    void aFixtureReadsBackAsItWas() {
        FixtureResult result = new FixtureResult(9, Outcome.HOME_WIN.between(1, 2),
                List.of(new PlayerPerformance(1, 2, new CricketFigures(1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0))),
                        "Kent won by 50 runs", 1,
                new ScoreSummary(new SideScore(200, 4, 120), new SideScore(150, 10, 120)));
        StoredResult stored = CareerMapper.encode(2027, 3, result);
        assertEquals(9, stored.fixtureId());
        assertEquals(3, stored.week());
        assertEquals(result, CareerMapper.decode(stored));
    }

    @Test
    void theHistoryOfAFixtureKeepsNoInningsForTheSplits() {
        CricketFigures figures = new CricketFigures(1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0, null,
                List.of(new CricketFigures.Knock(1, 3, 50, 40, true)), List.of(), PitchType.ROAD);
        FixtureResult result = new FixtureResult(9, Outcome.HOME_WIN.between(1, 2),
                List.of(new PlayerPerformance(1, 2, figures)), "Kent won by 50 runs", 1,
                new ScoreSummary(new SideScore(200, 4, 120), new SideScore(150, 10, 120)));
        assertEquals(new CricketFigures(1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0),
                CareerMapper.decode(CareerMapper.encode(2027, 3, result)).performances().getFirst().figures());
    }

    @Test
    void aFixturesInningsReadBackWithIt() {
        InningsScore innings = new InningsScore(18, 245, 6, 300, true,
                List.of(new InningsScore.Batting(1, "A Batter", 102, 150, true)),
                List.of(new InningsScore.Bowling(2, "A Bowler", 120, 60, 4)));
        FixtureResult result = new FixtureResult(9, Outcome.DRAW.between(1, 2), List.of(), "Match drawn", 4,
                new ScoreSummary(new SideScore(245, 6, 300), SideScore.NONE, List.of(innings), 3, 0));
        assertEquals(result, CareerMapper.decode(CareerMapper.encode(2027, 3, result)));
    }

    @Test
    void aConcededFixtureAndAShortSidesInningsReadBackAsTheyWere() {
        FixtureResult conceded = new FixtureResult(9, Outcome.AWAY_WIN.between(1, 2), List.of(), "Kent conceded", 0,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(), 0, 0, List.of(1)));
        assertEquals(conceded, CareerMapper.decode(CareerMapper.encode(2027, 3, conceded)));
        InningsScore allOutForSeven = new InningsScore(1, 90, 7, 100, false, List.of(), List.of(), List.of(),
                List.of(), true);
        FixtureResult played = new FixtureResult(9, Outcome.AWAY_WIN.between(1, 2), List.of(), "Essex won", 1,
                new ScoreSummary(new SideScore(90, 7, 100), SideScore.NONE, List.of(allOutForSeven)));
        assertEquals(played, CareerMapper.decode(CareerMapper.encode(2027, 3, played)));
    }

    @Test
    void whoCaptainedAFixtureReadsBackWithIt() {
        FixtureResult result = new FixtureResult(9, Outcome.HOME_WIN.between(1, 2),
                List.of(new PlayerPerformance(1, 2, true, new CricketFigures(1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0))),
                "Kent won by 50 runs", 1, new ScoreSummary(new SideScore(200, 4, 120), new SideScore(150, 10, 120)));
        assertTrue(CareerMapper.decode(CareerMapper.encode(2027, 3, result)).performances().getFirst().captain());
    }

    private static Career withCaptains() {
        Career career = Worlds.founded();
        int captain = career.market().players().getFirst().id();
        int other = career.market().players().get(1).id();
        return career.withSquads(career.squads().withConditions(Map.of(
                captain, new PlayerCondition(3.5, 2, 40, 40, 12, 9),
                other, new PlayerCondition(-1, 0, 40, 40, 12, 0))));
    }

    @Test
    void theFixturesEachPlayerHasCaptainedReadBackAsTheyWere() {
        Career career = withCaptains();
        assertEquals(career.squads().conditions(),
                CareerMapper.decode(CareerMapper.encode(career)).squads().conditions());
    }

    @Test
    void aCareerFromANewerAppIsRefused() {
        StoredSnapshot newer = new StoredSnapshot(2027, 1, false, CareerMapper.FORMAT_VERSION + 1, "x");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(newer));
        StoredResult newerResult = new StoredResult(1, 2027, 1, CareerMapper.FORMAT_VERSION + 1, "{}");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(newerResult));
        assertFalse(CareerMapper.reads(CareerMapper.FORMAT_VERSION + 1));
    }

    @Test
    void aCareerFromAnOlderAppIsRefusedWithAMessageTheUserCanRead() throws Exception {
        // Even one that would read as a career now, as nothing brings an older save up to date
        StoredSnapshot saved = CareerMapper.encode(Worlds.founded());
        for (int older : new int[]{0, 1, CareerMapper.FORMAT_VERSION - 1}) {
            StoredSnapshot old = new StoredSnapshot(saved.season(), saved.week(), true, older, saved.data());
            CareerStoreException refused = assertThrows(CareerStoreException.class, () -> CareerMapper.decode(old));
            assertEquals(CareerMapper.OUTDATED, refused.getMessage());
            assertFalse(CareerMapper.reads(older));
        }
        StoredResult oldResult = new StoredResult(1, 2027, 1, CareerMapper.FORMAT_VERSION - 1, "{}");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(oldResult));
    }

    @Test
    void figuresThatArentAnArrayAreRefused() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, CountyPyramid.ONE, CricketFormats.T20, LINE)))));
        String json = json(CareerMapper.encode(career));
        String objects = json.replace("[2027,4,\"ONE\",\"T20\",3,4,2,120,150,70,60,45,3,2,1,1]",
                "{\"division\":\"ONE\",\"format\":\"T20\",\"line\":{\"matches\":3}}");
        assertNotEquals(json, objects);
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(new StoredSnapshot(2027, 0, true,
                CareerMapper.FORMAT_VERSION, gzip(objects))));
    }

    @Test
    void aDamagedCareerIsRefused() {
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, CareerMapper.FORMAT_VERSION,
                        "not base64!")));
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, CareerMapper.FORMAT_VERSION,
                        "bm90IGd6aXA=")));
        // Compressed text that isn't a career
        String notACareer = CareerMapper.encode(Worlds.founded()).data();
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false,
                CareerMapper.FORMAT_VERSION, notACareer.substring(0, 40))));
    }

    @Test
    void theLeaguesRulebookReadsBack() {
        Rulebook book = Rulebook.EMPTY.with(new RuleChange(2028, Rule.OVERSEAS, 2, 3));
        Career career = Worlds.founded().withExtension(Rulebook.EXTENSION, book);

        assertEquals(book, CareerMapper.decode(CareerMapper.encode(career)).extension(Rulebook.EXTENSION));
    }

    @Test
    void theFeatsReadBack() {
        List<Feat> feats = List.of(new Feat(Achievement.FOLLOW_ON, 2027, 4, 3, 5));
        Career career = Worlds.founded().withExtension(Feats.EXTENSION, new Feats(feats));
        StoredSnapshot saved = CareerMapper.encode(career);

        assertEquals(feats, CareerMapper.decode(saved).extension(Feats.EXTENSION).earned());
    }

    @Test
    void theBestsReadBackAsTheyWere() throws Exception {
        Bests bests = new Bests(List.of(new Bests.Board(Bests.Key.fixture(3, 5, Category.WOMEN, CricketFormats.T20,
                Bests.Kind.PARTNERSHIP), List.of(new Bests.Performance(120, 1, 4, List.of(7, 8), 3, 5, 2027, 6))),
                new Bests.Board(Bests.Key.competition(Bests.CUP, Category.MEN, CricketFormats.ONE_DAY,
                        Bests.Kind.TOTAL), List.of(new Bests.Performance(300, 6, 0, List.of(), 3, 5, 2027, 7)))));
        Career career = Worlds.founded().withExtension(Bests.EXTENSION, bests);

        StoredSnapshot saved = CareerMapper.encode(career);

        assertTrue(json(saved).contains("[\"FIXTURE\",\"WOMEN\",\"T20\",\"PARTNERSHIP\",3,5,\"\","
                + "[120,1,4,3,5,2027,6,[7,8]]]"), json(saved));
        assertEquals(bests, CareerMapper.decode(saved).extension(Bests.EXTENSION));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[120,1,4,3,5,2027,6]", "[120,1,4,3,5,2027,6,7]", "5"})
    void aMisshapenListOfBestsIsRefused(String performance) throws Exception {
        assertRefused("[\"CLUB\",\"MEN\",\"T20\",\"SCORE\",3,0,\"\"," + performance + "]");
    }

    @Test
    void aListOfBestsOfAnUnknownKindIsRefused() throws Exception {
        assertRefused("[\"CLUB\",\"MEN\",\"T20\",\"SIXES\",3,0,\"\"]");
        assertRefused("[\"CLUB\",\"MEN\"]");
    }

    private static void assertRefused(String board) throws Exception {
        Bests bests = new Bests(List.of(new Bests.Board(Bests.Key.club(3, Category.MEN, CricketFormats.T20,
                Bests.Kind.SCORE), List.of(new Bests.Performance(120, 1, 0, List.of(7), 3, 5, 2027, 6)))));
        StoredSnapshot snapshot = CareerMapper.encode(Worlds.founded().withExtension(Bests.EXTENSION, bests));
        String json = json(snapshot).replace("[\"CLUB\",\"MEN\",\"T20\",\"SCORE\",3,0,\"\","
                + "[120,1,0,3,5,2027,6,[7]]]", board);
        StoredSnapshot misshapen = new StoredSnapshot(snapshot.season(), snapshot.week(), snapshot.seasonStart(),
                snapshot.formatVersion(), gzip(json));
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(misshapen));
    }

    @Test
    void theMatchupsReadBackAsTheyWere() throws Exception {
        Matchups matchups = new Matchups(Map.of(3, Map.of(7, new Dismissals(4, 2))));
        Career career = Worlds.founded().withExtension(Matchups.EXTENSION, matchups);

        StoredSnapshot saved = CareerMapper.encode(career);

        assertTrue(json(saved).contains("\"matchups\":{\"byBatter\":{\"3\":{\"7\":[4,2]}}}"));
        assertEquals(matchups, CareerMapper.decode(saved).extension(Matchups.EXTENSION));
    }

    @Test
    void thePlayersSplitsReadBackAsTheyWere() throws Exception {
        Splits splits = new Splits(Map.of(3, List.of(
                new Splits.Line(CricketFormats.T20, Splits.Kind.POSITION, 2, 5, 4, 160, 120, 61, 0, 0, 0),
                new Splits.Line(CricketFormats.FOUR_DAY, Splits.Kind.PITCH, 3, 2, 2, 40, 90, 31, 300, 140, 6))));
        Career career = Worlds.founded().withExtension(Splits.EXTENSION, splits);

        StoredSnapshot saved = CareerMapper.encode(career);

        assertTrue(json(saved).contains("\"splits\":{\"byPlayer\":{\"3\":[[\"T20\",\"POSITION\",2,5,4,160,120,61,0,0,0],"
                + "[\"FOUR_DAY\",\"PITCH\",3,2,2,40,90,31,300,140,6]]}}"), json(saved));
        assertEquals(splits, CareerMapper.decode(saved).extension(Splits.EXTENSION));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[\"T20\",\"POSITION\",2,5,4]", "[\"T20\",\"SIXES\",2,5,4,160,120,61,0,0,0]",
            "[\"T10\",\"POSITION\",2,5,4,160,120,61,0,0,0]", "[\"T20\",\"POSITION\",\"x\",5,4,160,120,61,0,0,0]",
            "[\"T20\",\"PITCH\",9,5,4,160,120,61,0,0,0]"})
    void aMisshapenLineOfSplitsIsRefused(String line) throws Exception {
        Splits splits = new Splits(Map.of(3, List.of(
                new Splits.Line(CricketFormats.T20, Splits.Kind.POSITION, 2, 5, 4, 160, 120, 61, 0, 0, 0))));
        StoredSnapshot snapshot = CareerMapper.encode(Worlds.founded().withExtension(Splits.EXTENSION, splits));
        String json = json(snapshot).replace("[\"T20\",\"POSITION\",2,5,4,160,120,61,0,0,0]", line);
        StoredSnapshot misshapen = new StoredSnapshot(snapshot.season(), snapshot.week(), snapshot.seasonStart(),
                snapshot.formatVersion(), gzip(json));
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(misshapen));
    }

    @Test
    void aSaveFromBeforeSplitsReadsWithNone() throws Exception {
        StoredSnapshot snapshot = CareerMapper.encode(Worlds.founded());
        assertFalse(json(snapshot).contains("\"splits\""));
        assertEquals(Splits.EMPTY, CareerMapper.decode(snapshot).extension(Splits.EXTENSION));
    }

    @Test
    void whoCouldHaveBeenPickedForAFixtureReadsBackAndASaveFromBeforeItWasKeptReadsWithout() throws Exception {
        OwnFixture fixture = OwnFixture.simulated(7).withReady(Set.of(42));
        StoredSnapshot saved = CareerMapper.encode(Worlds.founded().withOwn(List.of(fixture)));
        assertEquals(List.of(fixture), CareerMapper.decode(saved).own());

        String json = json(saved);
        String before = json.replace(",\"ready\":[42]", "");
        assertNotEquals(json, before);
        StoredSnapshot older = new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(),
                saved.formatVersion(), gzip(before));
        assertEquals(List.of(OwnFixture.simulated(7)), CareerMapper.decode(older).own());
    }

    @Test
    void theClubCaptainReadsBack() {
        Career career = Worlds.founded();
        Career appointed = career.withSquads(career.squads().withDesk(career.squads().desk().withClubCaptain(42)));
        StoredSnapshot saved = CareerMapper.encode(appointed);
        assertEquals(42, CareerMapper.decode(saved).squads().desk().clubCaptain());
    }

    @Test
    void theGroundspeopleAreSavedInTheirExtensionsSlot() throws Exception {
        Career career = Worlds.founded();
        StoredSnapshot saved = CareerMapper.encode(career);

        assertTrue(json(saved).contains("\"groundstaff\":{\"people\":["), "saved by its key");
        assertEquals(career.extension(Groundstaff.EXTENSION),
                CareerMapper.decode(saved).extension(Groundstaff.EXTENSION));
    }

    @Test
    void aCareerWithAFeatureTheGameDoesntKnowIsRefused() throws Exception {
        String json = json(CareerMapper.encode(Worlds.founded()));
        String unknown = json.replace("\"extensions\":{", "\"extensions\":{\"car\":{\"rating\":3},");
        assertNotEquals(json, unknown);
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(new StoredSnapshot(2027, 0, true,
                CareerMapper.FORMAT_VERSION, gzip(unknown))));
    }

    @Test
    void aFeatureSavedInAShapeItCantHaveIsRefused() throws Exception {
        String json = json(CareerMapper.encode(Worlds.founded()));
        String damaged = json.replace("\"groundstaff\":{\"people\":[",
                "\"groundstaff\":{\"people\":7,\"was\":[");
        assertNotEquals(json, damaged);
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(new StoredSnapshot(2027, 0, true,
                CareerMapper.FORMAT_VERSION, gzip(damaged))));
    }

    @Test
    void everyFeatureOfACricketCareerHasAKeyOfItsOwn() {
        assertEquals(CricketSport.SPORT.extensions().size(),
                CricketSport.SPORT.extensions().stream().map(Extension::key).distinct().count());
    }

    @Test
    void aFeatureSavedAsNullReadsAsItsInitialState() throws Exception {
        ObjectMapper mapper = JsonMapper.builder().build();
        ObjectNode tree = (ObjectNode) mapper.readTree(json(CareerMapper.encode(Worlds.founded())));
        ((ObjectNode) tree.get("extensions")).putNull("groundstaff");
        String empty = mapper.writeValueAsString(tree);
        Career read = CareerMapper.decode(new StoredSnapshot(2027, 0, true, CareerMapper.FORMAT_VERSION, gzip(empty)));
        assertEquals(Groundstaff.NONE, read.extension(Groundstaff.EXTENSION));
    }
}
