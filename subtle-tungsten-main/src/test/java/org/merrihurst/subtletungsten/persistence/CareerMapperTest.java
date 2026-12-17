package org.merrihurst.subtletungsten.persistence;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import org.merrihurst.subtletungsten.league.squad.DressingRoom;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.league.records.Achievement;
import org.merrihurst.subtletungsten.league.records.Feat;
import org.merrihurst.subtletungsten.league.records.Matchups;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.records.RecordBook;
import org.merrihurst.subtletungsten.league.records.RecordKind;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.InningsScore;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.league.SideScore;
import org.merrihurst.subtletungsten.persistence.CareerStore.CareerStoreException;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;

import java.util.List;
import java.util.Map;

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
    void aSavedCareerIsSmallEnoughToWriteEveryWeek() {
        // A whole world compresses to well under a few megabytes
        assertTrue(CareerMapper.encode(Worlds.founded()).data().length() < 3_000_000);
    }

    private static Career withRecords(Map<Integer, CareerRecord> records) {
        Career career = Worlds.founded();
        return career.withSquads(career.squads().withRecords(records));
    }

    private static final CareerLine LINE = new CareerLine(3, 4, 2, 120, 150, 70, 60, 45, 3, 2, 1, 1);

    @Test
    void playersFiguresReadBackAsTheyWere() {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, Division.TWO, CompetitionFormat.T20, LINE),
                new CareerRecord.Entry(2028, 5, null, CompetitionFormat.FOUR_DAY, LINE)))));
        assertEquals(career.squads().records(), CareerMapper.decode(CareerMapper.encode(career)).squads().records());
    }

    @Test
    void playersFiguresAreSavedAsBareNumbers() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, null, CompetitionFormat.T20, LINE)))));
        String json = json(CareerMapper.encode(career));
        assertTrue(json.contains("[2027,4,null,\"T20\",3,4,2,120,150,70,60,45,3,2,1,1]"), "an entry is an array");
    }

    @Test
    void theRunsOfTheBestFiguresFollowTheOtherNumbersWhereKnown() throws Exception {
        CareerLine known = new CareerLine(3, 4, 2, 120, 150, 70, 60, 45, 3, 2, 1, 1, 17);
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, null, CompetitionFormat.T20, known)))));
        StoredSnapshot saved = CareerMapper.encode(career);
        assertTrue(json(saved).contains("[2027,4,null,\"T20\",3,4,2,120,150,70,60,45,3,2,1,1,17]"));
        assertEquals(career.squads().records(), CareerMapper.decode(saved).squads().records());
    }

    @Test
    void figuresSavedBeforeSeasonsWereKeptReadAsOfNoSeason() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, Division.ONE, CompetitionFormat.T20, LINE)))));
        String json = json(CareerMapper.encode(career));
        String old = json.replace("[2027,4,\"ONE\",\"T20\",3,4,2,120,150,70,60,45,3,2,1,1]",
                "{\"division\":\"ONE\",\"format\":\"T20\",\"line\":{\"matches\":3,\"innings\":4,"
                        + "\"dismissals\":2,\"runs\":120,\"ballsFaced\":150,\"highScore\":70,\"ballsBowled\":60,"
                        + "\"runsConceded\":45,\"wickets\":3,\"bestWickets\":2,\"catches\":1,\"stumpings\":1}},"
                        + "{\"division\":null,\"format\":\"ONE_DAY\",\"line\":{\"matches\":1}}");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(2027, 0, true, 1, gzip(old)));
        assertEquals(List.of(new CareerRecord.Entry(0, 0, Division.ONE, CompetitionFormat.T20, LINE),
                        new CareerRecord.Entry(0, 0, null, CompetitionFormat.ONE_DAY,
                                new CareerLine(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))),
                read.squads().records().get(7).entries());
    }

    @Test
    void aCareerFromBeforeTheRecordBookStartsOneFromItsPlayersFigures() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, Division.TWO, CompetitionFormat.T20,
                        new CareerLine(3, 4, 2, 120, 150, 70, 60, 45, 3, 2, 1, 1, 17))))));
        String json = json(CareerMapper.encode(career));
        String old = json.replace(",\"recordBook\":{\"marks\":[],\"former\":{}}", "");
        assertNotEquals(json, old);

        RecordBook book = CareerMapper.decode(new StoredSnapshot(2027, 0, true, CareerMapper.FORMAT_VERSION,
                gzip(old))).recordBook();

        assertEquals(70, book.find(RecordKind.HIGHEST_SCORE, Category.MEN, CompetitionFormat.T20, 0, 0)
                .orElseThrow().value());
        assertEquals(17, book.find(RecordKind.BEST_FIGURES, Category.MEN, CompetitionFormat.T20, 0, 0)
                .orElseThrow().against());
    }

    @Test
    void theHistoryOfFixturesKeepsNoPartnerships() {
        InningsScore innings = new InningsScore(18, 245, 6, 300, true, List.of(), List.of(),
                List.of(new InningsScore.Partnership(1, 90, 1, "A", 2, "B", false)));
        FixtureResult result = new FixtureResult(9, Outcome.DRAW, new SideScore(245, 6, 300), SideScore.NONE,
                List.of(), "Match drawn", 4, List.of(innings));

        assertEquals(List.of(), CareerMapper.decode(CareerMapper.encode(2027, 3, result)).innings().getFirst()
                .partnerships());
    }

    @Test
    void figuresWithTooManyNumbersAreRefused() throws Exception {
        Career career = withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 4, null, CompetitionFormat.T20, LINE)))));
        String json = json(CareerMapper.encode(career));
        for (String damaged : new String[]{json.replace("3,2,1,1]", "3,2,1,1,9,9]"), json.replace("3,2,1,1]", "3,2,1]"),
                json.replace("[2027,4,null,\"T20\",3", "[2027,4,null,\"T20\",\"x\""),
                json.replace("[2027,4,null,\"T20\",3,4,2,120,150,70,60,45,3,2,1,1]", "{\"division\":null}")}) {
            assertNotEquals(json, damaged);
            assertThrows(CareerStoreException.class,
                    () -> CareerMapper.decode(new StoredSnapshot(2027, 0, true, 1, gzip(damaged))), damaged);
        }
    }

    @Test
    void aCareerSavedBeforeAwardsReadsWithNone() throws Exception {
        Career career = Worlds.founded();
        String json = json(CareerMapper.encode(career));
        String old = json.replace(",\"accolades\":{}", "").replace(",\"acclaim\":0", "");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, CareerMapper.FORMAT_VERSION,
                gzip(old)));
        assertEquals(Map.of(), read.squads().accolades());
        assertTrue(read.market().players().stream().allMatch(p -> p.acclaim() == 0));
    }

    @Test
    void aCareerSavedBeforeThereWasADressingRoomReadsAsContent() throws Exception {
        Career career = Worlds.founded();
        String json = json(CareerMapper.encode(career));
        String old = json.replace(",\"dressingRoom\":{\"moods\":{},\"captain\":null}", "");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, CareerMapper.FORMAT_VERSION,
                gzip(old)));
        assertEquals(DressingRoom.EMPTY, read.squads().dressingRoom());
    }

    @Test
    void aDressingRoomIsSaved() {
        DressingRoom room = new DressingRoom(Map.of(7, new DressingRoom.Mood(-0.7, true,
                DressingRoom.Grievance.UNDERPAID)), 3);
        Career career = Worlds.founded();
        Career read = CareerMapper.decode(CareerMapper.encode(
                career.withSquads(career.squads().withDressingRoom(room))));
        assertEquals(room, read.squads().dressingRoom());
    }

    @Test
    void aCareerSavedBeforeGroundspeopleIsGivenItsOwn() throws Exception {
        Career career = Worlds.founded();
        tools.jackson.databind.node.ObjectNode tree = (tools.jackson.databind.node.ObjectNode)
                tools.jackson.databind.json.JsonMapper.builder().build().readTree(json(CareerMapper.encode(career)));
        tree.remove("groundstaff");
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 2, gzip(tree.toString())));
        // Given just as a new career is, from the career's own seed
        assertEquals(career.groundstaff(), read.groundstaff());
        assertFalse(read.groundstaff().people().isEmpty());
    }

    @Test
    void aCareerSavedBeforeRivalriesChangedHasGeographys() throws Exception {
        Career career = Worlds.afterFirstSeason();
        assertNotEquals(Rivalries.GEOGRAPHIC, career.competition().rivalries());
        tools.jackson.databind.node.ObjectNode tree = (tools.jackson.databind.node.ObjectNode)
                tools.jackson.databind.json.JsonMapper.builder().build().readTree(json(CareerMapper.encode(career)));
        ((tools.jackson.databind.node.ObjectNode) tree.get("competition")).remove("rivalries");
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, CareerMapper.FORMAT_VERSION,
                gzip(tree.toString())));
        assertEquals(Rivalries.GEOGRAPHIC, read.competition().rivalries());
        assertEquals(career.withCompetition(career.competition().withRivalries(Rivalries.GEOGRAPHIC)), read);
    }

    @Test
    void aCareerSavedBeforeCoachesIsGivenItsOwnAndPaysThem() throws Exception {
        Career career = Worlds.founded();
        tools.jackson.databind.node.ObjectNode tree = (tools.jackson.databind.node.ObjectNode)
                tools.jackson.databind.json.JsonMapper.builder().build().readTree(json(CareerMapper.encode(career)));
        tree.remove("coaches");
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 5, gzip(tree.toString())));
        assertEquals(career.coaches(), read.coaches());
        assertFalse(read.coaches().people().isEmpty());
        assertEquals(career.money().staff(), read.money().staff());
    }

    @Test
    void aCareerSavedBeforeFinerAttributesGivesItsPlayersThemAsANewCareerWould() throws Exception {
        Career career = Worlds.founded();
        String json = json(CareerMapper.encode(career));
        String old = json.replaceAll(",\"(composure|stamina|death|closeCatching|throwing)\":\\d+", "");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 7, gzip(old)));
        // Players are equal by name, so their ratings are compared as they're written. Some maps are written in no
        // fixed order, so the trees are compared rather than the text
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        assertEquals(mapper.readTree(json), mapper.readTree(json(CareerMapper.encode(read))));
    }

    @Test
    void aPlayerSavedBeforeFinerAttributesWithoutAnIdIsUnrated() {
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        var node = json.readTree("""
                {"xi":[{"name":"A","battingAttributes":{"overallRating":60},"bowlingAttributes":{"overallRating":40},
                "fielding":{"fielding":55,"speed":65}}]}""");
        CareerMapper.finerAttributes(node);
        var player = node.get("xi").get(0);
        assertEquals(60, player.get("battingAttributes").get("composure").asInt());
        assertEquals(40, player.get("bowlingAttributes").get("stamina").asInt());
        assertEquals(40, player.get("bowlingAttributes").get("death").asInt());
        assertEquals(55, player.get("fielding").get("closeCatching").asInt());
        assertEquals(65, player.get("fielding").get("throwing").asInt());
    }

    @Test
    void aCareerSavedBeforeCaptaincyGivesItsPlayersTheirsAsANewCareerWould() throws Exception {
        Career career = Worlds.founded();
        String json = json(CareerMapper.encode(career));
        String old = json.replaceAll(",\"captaincy\":\\{\"management\":\\d+,\"tactics\":\\d+}", "");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 8, gzip(old)));
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        assertEquals(mapper.readTree(json), mapper.readTree(json(CareerMapper.encode(read))));
    }

    @Test
    void aPlayerSavedBeforeCaptaincyWithoutAnIdIsAnAverageCaptain() {
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        var node = json.readTree("""
                {"xi":[{"name":"A","battingAttributes":{"overallRating":60},"bowlingAttributes":{"overallRating":40},
                "fielding":{"fielding":55,"speed":65}}]}""");
        CareerMapper.captaincy(node);
        var captaincy = node.get("xi").get(0).get("captaincy");
        assertEquals(CaptaincyAttributes.AVERAGE_RATING, captaincy.get("management").asInt());
        assertEquals(CaptaincyAttributes.AVERAGE_RATING, captaincy.get("tactics").asInt());
    }

    @Test
    void staffBudgetsSavedBeforeGroundstaffSpendTheStandardOnThem() throws Exception {
        Career career = Worlds.founded();
        String json = json(CareerMapper.encode(career));
        String old = json.replaceAll(",\"groundStaff\":\\d+", "");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 3, gzip(old)));
        assertEquals(career.money().staff(), read.money().staff());
    }

    @Test
    void groundsSavedBeforeShapesKeepTheirDistanceAllRound() throws Exception {
        Career career = Worlds.founded();
        tools.jackson.databind.node.ObjectNode tree = (tools.jackson.databind.node.ObjectNode)
                tools.jackson.databind.json.JsonMapper.builder().build().readTree(json(CareerMapper.encode(career)));
        int unshaped = unshape(tree);
        assertTrue(unshaped > 0);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 4, gzip(tree.toString())));
        career.money().stadiums().forEach((club, stadium) -> {
            Boundary was = read.money().stadiums().get(club).ground().boundary();
            assertTrue(was.circular());
            assertEquals(stadium.ground().boundaryMetres(), was.meanM());
        });
    }

    /**
     * @return how many grounds were written as they were before shapes, with one distance
     */
    private static int unshape(tools.jackson.databind.JsonNode node) {
        int found = 0;
        if (node instanceof tools.jackson.databind.node.ObjectNode object && object.has("boundary")
                && object.has("pitchLeaning")) {
            double sum = 0;
            for (tools.jackson.databind.JsonNode radius : object.get("boundary").get("radiiM")) {
                sum += radius.asDouble();
            }
            object.remove("boundary");
            object.put("boundaryMetres", (int) Math.round(sum / Boundary.BEARINGS));
            found++;
        }
        for (tools.jackson.databind.JsonNode child : node.values()) {
            found += unshape(child);
        }
        return found;
    }

    @Test
    void aStaffBudgetSavedBeforeGroundstaffWithoutADivisionIsRefused() {
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        var career = json.readTree("{\"money\":{\"staff\":{\"7\":{\"coaching\":1}}},"
                + "\"competition\":{\"divisions\":{\"8\":\"ONE\"}}}");
        assertThrows(IllegalArgumentException.class, () -> CareerMapper.groundStaff(career));
        var fine = json.readTree("{\"money\":{\"staff\":{\"7\":{\"coaching\":1}}},"
                + "\"competition\":{\"divisions\":{\"7\":\"FOUR\"}}}");
        CareerMapper.groundStaff(fine);
        assertEquals(35_000, fine.get("money").get("staff").get("7").get("groundStaff").asLong());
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
        FixtureResult result = new FixtureResult(9, Outcome.HOME_WIN, new SideScore(200, 4, 120),
                new SideScore(150, 10, 120), List.of(new PlayerPerformance(1, 2, 1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0)),
                "Kent won by 50 runs", 1);
        StoredResult stored = CareerMapper.encode(2027, 3, result);
        assertEquals(9, stored.fixtureId());
        assertEquals(3, stored.week());
        assertEquals(result, CareerMapper.decode(stored));
    }

    @Test
    void aFixturesInningsReadBackWithIt() {
        InningsScore innings = new InningsScore(18, 245, 6, 300, true,
                List.of(new InningsScore.Batting(1, "A Batter", 102, 150, true)),
                List.of(new InningsScore.Bowling(2, "A Bowler", 120, 60, 4)));
        FixtureResult result = new FixtureResult(9, Outcome.DRAW, new SideScore(245, 6, 300), SideScore.NONE,
                List.of(), "Match drawn", 4, List.of(innings), 3, 0);
        assertEquals(result, CareerMapper.decode(CareerMapper.encode(2027, 3, result)));
    }

    @Test
    void aFixtureSavedBeforeInningsWereKeptReadsBackWithNone() {
        String old = """
                {"fixtureId":9,"outcome":"HOME_WIN","home":{"runs":200,"wickets":4,"netRunRateBalls":120},
                "away":{"runs":150,"wickets":10,"netRunRateBalls":120},"performances":[],
                "summary":"Kent won by 50 runs","daysPlayed":1}""";
        FixtureResult read = CareerMapper.decode(new StoredResult(9, 2027, 3, 1, old));
        assertEquals(List.of(), read.innings());
        assertEquals("Kent won by 50 runs", read.summary());
        // Nor were over rates
        assertEquals(0, read.homeOversShort());
        assertEquals(0, read.awayOversShort());
    }

    @Test
    void aPerformanceSavedBeforeTheRunsOfItsBestFiguresWereKeptDoesNotKnowThem() {
        String old = """
                {"fixtureId":9,"outcome":"HOME_WIN","home":{"runs":200,"wickets":4,"netRunRateBalls":120},
                "away":{"runs":150,"wickets":10,"netRunRateBalls":120},"performances":[{"playerId":1,"clubId":2,
                "innings":1,"dismissals":1,"runs":50,"ballsFaced":40,"highScore":50,"ballsBowled":24,
                "runsConceded":20,"wickets":3,"bestWickets":3,"catches":0,"stumpings":0}],
                "summary":"Kent won by 50 runs","daysPlayed":1}""";
        PlayerPerformance read = CareerMapper.decode(new StoredResult(9, 2027, 3, 1, old)).performances().getFirst();
        assertEquals(3, read.bestWickets());
        assertNull(read.bestRuns());
        // Nor who captained
        assertFalse(read.captain());
    }

    @Test
    void whoCaptainedAFixtureReadsBackWithIt() {
        FixtureResult result = new FixtureResult(9, Outcome.HOME_WIN, new SideScore(200, 4, 120),
                new SideScore(150, 10, 120), List.of(new PlayerPerformance(1, 2, 1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0,
                null, true)), "Kent won by 50 runs", 1);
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
    void aCareerSavedBeforeCaptaincyGrewReadsAsNobodyHavingCaptained() throws Exception {
        Career career = withCaptains();
        String json = json(CareerMapper.encode(career));
        String old = json.replaceAll(",\"captained\":\\d+", "");
        assertNotEquals(json, old);
        Career read = CareerMapper.decode(new StoredSnapshot(career.season(), 0, true, 10, gzip(old)));

        read.squads().conditions().values().forEach(c -> assertEquals(0, c.captained()));
        Map<Integer, PlayerCondition> uncaptained = new java.util.HashMap<>();
        career.squads().conditions().forEach((id, c) -> uncaptained.put(id, new PlayerCondition(c.form(), c.load(),
                c.asOfDay(), c.fitFromDay(), c.appearances())));
        assertEquals(uncaptained, read.squads().conditions());
        assertEquals(career.withSquads(career.squads().withConditions(uncaptained)), read);
    }

    @Test
    void aCareerFromANewerAppIsRefused() {
        StoredSnapshot newer = new StoredSnapshot(2027, 1, false, CareerMapper.FORMAT_VERSION + 1, "x");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(newer));
        StoredResult newerResult = new StoredResult(1, 2027, 1, CareerMapper.FORMAT_VERSION + 1, "{}");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(newerResult));
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 0, "x")));
    }

    @Test
    void aDamagedCareerIsRefused() {
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 1, "not base64!")));
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 1, "bm90IGd6aXA=")));
        // Compressed text that isn't a career
        String notACareer = CareerMapper.encode(Worlds.founded()).data();
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 1,
                notACareer.substring(0, 40))));
    }

    @Test
    void theFeatsReadBackAndAnOlderCareerHasNone() throws Exception {
        List<Feat> feats = List.of(new Feat(Achievement.FOLLOW_ON, 2027, 4, 3, 5));
        Career career = Worlds.founded().withFeats(feats);
        StoredSnapshot saved = CareerMapper.encode(career);

        assertEquals(feats, CareerMapper.decode(saved).feats());

        ObjectNode json = (ObjectNode) JsonMapper.builder().build().readTree(json(saved));
        json.remove("feats");
        StoredSnapshot old = new StoredSnapshot(saved.season(), saved.week(), saved.week() == 0,
                saved.formatVersion(), gzip(json.toString()));
        assertEquals(List.of(), CareerMapper.decode(old).feats());
    }

    @Test
    void theMatchupsReadBackAsTheyWere() throws Exception {
        Matchups matchups = new Matchups(Map.of(3, Map.of(7, new Dismissals(4, 2))));
        Career career = Worlds.founded().withMatchups(matchups);

        StoredSnapshot saved = CareerMapper.encode(career);

        assertTrue(json(saved).contains("\"matchups\":{\"byBatter\":{\"3\":{\"7\":[4,2]}}}"));
        assertEquals(matchups, CareerMapper.decode(saved).matchups());
    }

    @Test
    void aCareerFromBeforeMatchupsWereKeptHasNone() throws Exception {
        StoredSnapshot saved = CareerMapper.encode(Worlds.founded());
        ObjectNode json = (ObjectNode) JsonMapper.builder().build().readTree(json(saved));
        json.remove("matchups");
        StoredSnapshot old = new StoredSnapshot(saved.season(), saved.week(), saved.week() == 0,
                saved.formatVersion(), gzip(json.toString()));

        assertEquals(Matchups.EMPTY, CareerMapper.decode(old).matchups());
    }

    @Test
    void theClubCaptainReadsBackAndAnOlderCareerHasNone() throws Exception {
        Career career = Worlds.founded();
        Career appointed = career.withSquads(career.squads().withDesk(career.squads().desk().withClubCaptain(42)));
        StoredSnapshot saved = CareerMapper.encode(appointed);
        assertEquals(42, CareerMapper.decode(saved).squads().desk().clubCaptain());

        ObjectNode json = (ObjectNode) JsonMapper.builder().build().readTree(json(saved));
        ((ObjectNode) json.get("squads").get("desk")).remove("clubCaptain");
        StoredSnapshot old = new StoredSnapshot(saved.season(), saved.week(), saved.week() == 0, 9,
                gzip(json.toString()));
        assertNull(CareerMapper.decode(old).squads().desk().clubCaptain());
    }
}
