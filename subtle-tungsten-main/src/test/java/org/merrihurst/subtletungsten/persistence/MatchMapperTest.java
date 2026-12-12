package org.merrihurst.subtletungsten.persistence;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.persistence.MatchStore.Progress;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredOver;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class MatchMapperTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);

    /**
     * @return a team whose players all differ, with the second of its two keepers keeping
     */
    private static Team team(String name, long id) {
        List<Player> players = IntStream.rangeClosed(1, 11)
                .mapToObj(i -> new Player(name + i,
                        new BattingAttributes(40 + i, 41 + i, 42 + i, 43 + i, 44 + i,
                                i % 2 == 0 ? BattingHand.LEFT : BattingHand.RIGHT),
                        new BowlingAttributes(20 + i, BowlingArm.LEFT, BowlingStyle.WRIST_SPIN, 45 + i),
                        i <= 2, i - 6, new FieldingAttributes(60 + i, 30 + i, 50 + i)))
                .toList();
        return new Team(players, name, id, players.get(1));
    }

    private Match match(MatchType type, Innings... inningses) {
        return new Match(7, ImmutableList.copyOf(inningses), you, them, type, new Toss(Toss.Coin.TAILS, them, them));
    }

    private static Match roundTrip(Match match) {
        Match loaded = MatchMapper.decode(MatchMapper.encode("client", null, match, Progress.NOTHING));
        assertSameMatch(match, loaded);
        return loaded;
    }

    /**
     * Compares matches in detail, as players and teams count as equal by name or id alone, and an innings only equals
     * itself. A record's string includes every component, so comparing those catches any that are lost.
     */
    private static void assertSameMatch(Match expected, Match actual) {
        assertEquals(expected.id(), actual.id());
        assertEquals(expected.type(), actual.type());
        assertEquals(String.valueOf(expected.toss()), String.valueOf(actual.toss()));
        assertEquals(expected.playerTeam().toString(), actual.playerTeam().toString());
        assertEquals(expected.opposingTeam().toString(), actual.opposingTeam().toString());
        assertEquals(expected.weather(), actual.weather());
        assertEquals(expected.inningses().size(), actual.inningses().size());
        for (int i = 0; i < expected.inningses().size(); i++) {
            Innings before = expected.inningses().get(i);
            Innings after = actual.inningses().get(i);
            // Covers the score, the overs, the status and the teams
            assertEquals(before.toString(), after.toString());
            assertEquals(String.valueOf(before.getPartOver()), String.valueOf(after.getPartOver()));
            assertEquals(before.isDeclared(), after.isDeclared());
            assertEquals(before.getRunsToWin(), after.getRunsToWin());
            assertEquals(before.getMaxOvers(), after.getMaxOvers());
            for (Player batter : before.getBattingTeam().players()) {
                assertEquals(before.getAggression(batter), after.getAggression(batter));
            }
        }
        assertEquals(expected.situation(), actual.situation());
        assertEquals(expected.oversElapsed(), actual.oversElapsed());
        assertEquals(String.valueOf(expected.result()), String.valueOf(actual.result()));
    }

    /**
     * @return an over of six sixes, which leaves the openers at the crease
     */
    private static Over sixes(Team batting, Team bowling) {
        Player striker = batting.players().get(0);
        BallResult six = new BallResult(6, false, striker, null);
        return new Over(bowling.players().getLast(), ImmutableList.of(six, six, six, six, six, six),
                batting.players().get(1), striker);
    }

    @Test
    void matchBeforeTheTossRoundTrips() {
        Match loaded = roundTrip(new Match(3, ImmutableList.of(), you, them, MatchType.TWENTY_OVER));

        assertNull(loaded.toss());
        assertEquals("You2", loaded.playerTeam().wicketkeeper().name());
    }

    @Test
    void tossTheUserHasYetToActOnRoundTrips() {
        Match loaded = roundTrip(new Match(3, ImmutableList.of(), you, them, MatchType.TEST,
                new Toss(Toss.Coin.HEADS, you, null)));

        assertNull(loaded.toss().battingFirst());
    }

    @Test
    void teamWithoutAKeeperRoundTrips() {
        Team keeperless = new Team(you.players(), "You", 1, null);

        Match loaded = roundTrip(new Match(3, ImmutableList.of(), keeperless, them, MatchType.TEST));

        assertNull(loaded.playerTeam().wicketkeeper());
    }

    @Test
    void inningsNotYetBowledInRoundTrips() {
        Innings innings = new Innings(you, them, _ -> false, MatchType.FIFTY_OVER);

        Match loaded = roundTrip(match(MatchType.FIFTY_OVER, innings));

        assertEquals(InningsStatus.NEW, loaded.getLatestInnings().getStatus());
    }

    @Test
    void partOverNeedingABatterRoundTripsAndCanBeFinished() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TEST).runs(31).overs(3).inProgress().build();
        Player striker = innings.nextStriker();
        Player nonStriker = innings.nextNonStriker();
        innings.setPartOver(new PartOver(them.players().get(8),
                ImmutableList.of(BallResult.extra(Extra.WIDE, 1, striker).withNonStriker(nonStriker),
                        new BallResult(0, true, striker, WicketType.CAUGHT).withFielder(them.players().get(4))
                                .withNonStriker(nonStriker)),
                null, nonStriker));
        innings.setAggression(nonStriker, BattingAggression.DEFEND);

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertTrue(loaded.getPartOver().needsBatter());
        assertEquals(32, loaded.getRuns());
        assertEquals(1, loaded.getWickets());
        assertEquals(innings.yetToBat(), loaded.yetToBat());
        loaded.setPartOver(loaded.getPartOver().withNewBatter(loaded.yetToBat().getFirst()));
        assertFalse(loaded.getPartOver().needsBatter());
    }

    @Test
    void runOutOfTheNonStrikerRoundTrips() {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10),
                ImmutableList.of(BallResult.runOut(1, striker, true).withNonStriker(nonStriker)
                        .withFielder(them.players().get(5))),
                null, striker));

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        BallResult ball = loaded.getPartOver().balls().getFirst();
        assertTrue(ball.nonStrikerOut());
        assertEquals("You2", ball.dismissed().name());
        assertEquals("Them6", ball.fielder().name());
    }

    @Test
    void missedChanceRoundTrips() {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        Player striker = you.players().get(0);
        BallResult dot = new BallResult(0, false, striker, null);
        innings.addOver(new Over(them.players().getLast(), ImmutableList.of(
                BallResult.missedChance(striker, new MissedChance(WicketType.STUMPED, them.players().get(1))),
                BallResult.extra(Extra.LEG_BYE, 2, striker), dot, dot, dot, dot),
                you.players().get(1), striker));

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        MissedChance missed = loaded.getOvers().getFirst().ballResults().getFirst().missed();
        assertEquals(WicketType.STUMPED, missed.type());
        assertEquals(them.players().get(1).toString(), missed.fielder().toString());
    }

    @Test
    void namesakesOnOppositeSidesStayOnTheirOwnSide() {
        List<Player> players = new ArrayList<>(them.players());
        players.set(10, new Player("You1", new BattingAttributes(9), new BowlingAttributes(99)));
        Team namesakes = new Team(players, "Them", 2);
        Innings innings = InningsFixtures.innings(you, namesakes, MatchType.TEST).runs(6).build();

        Match loaded = roundTrip(new Match(1, ImmutableList.of(innings), you, namesakes, MatchType.TEST));

        Over over = loaded.getLatestInnings().getOvers().getFirst();
        assertEquals(99, over.bowler().bowlingAttributes().overallRating());
        assertEquals(41, over.ballResults().getFirst().batter().battingAttributes().overallRating());
    }

    @Test
    void declarationRoundTrips() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TEST).runs(250).wickets(4).declared().build();

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertTrue(loaded.isDeclared());
        assertEquals(InningsStatus.COMPLETE, loaded.getStatus());
    }

    @Test
    void chaseStillEndsWhenTheTargetIsReachedAfterLoading() {
        Innings first = InningsFixtures.innings(them, you, MatchType.TWENTY_OVER).runs(65).overs(20).build();
        Innings chase = new Innings(them, you, _ -> false, MatchType.TWENTY_OVER);
        chase.setRunsToWin(66);
        chase.addOver(sixes(you, them));

        Match loaded = roundTrip(match(MatchType.TWENTY_OVER, first, chase));
        loaded.getLatestInnings().addOver(sixes(you, them));

        assertEquals(InningsStatus.COMPLETE, loaded.getLatestInnings().getStatus());
        assertEquals(you, loaded.result().winner());
    }

    @Test
    void followOnRoundTrips() {
        Match match = match(MatchType.TEST,
                InningsFixtures.innings(them, you, MatchType.TEST).runs(450).declared().build(),
                InningsFixtures.innings(you, them, MatchType.TEST).runs(150).wickets(10).build(),
                InningsFixtures.innings(you, them, MatchType.TEST).runs(90).wickets(3).inProgress().build());

        Match loaded = roundTrip(match);

        assertEquals(you, loaded.inningses().get(1).getBattingTeam());
        assertEquals(you, loaded.getLatestInnings().getBattingTeam());
    }

    @Test
    void computersCaptainStillDeclaresAfterLoading() {
        Innings innings = InningsFixtures.innings(them, you, MatchType.TEST).runs(648).overs(110).inProgress().build();

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertFalse(loaded.isDeclared());
        loaded.addOver(sixes(them, you));
        assertTrue(loaded.isDeclared());
    }

    @Test
    void usersSideNeverDeclaresByItselfAfterLoading() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TEST).runs(648).overs(110).inProgress().build();

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();
        loaded.addOver(sixes(you, them));

        assertFalse(loaded.isDeclared());
    }

    @Test
    void declarationRuleIsRebuiltFromTheMatchBeforeTheInnings() {
        Match before = match(MatchType.TEST,
                InningsFixtures.innings(them, you, MatchType.TEST).runs(400).wickets(10).overs(100).build(),
                InningsFixtures.innings(you, them, MatchType.TEST).runs(150).wickets(10).overs(60).build());
        Innings third = new Innings(you, them, DeclarationRule.forCaptainOf(before, them), MatchType.TEST);
        third.setMaxOvers(before.maxOversForNextInnings());
        third.addOver(sixes(them, you));

        Innings loaded = roundTrip(before.withInnings(third)).getLatestInnings();

        // The same overs must lead both to declare at the same point, once far enough ahead to set a target
        int overs = 0;
        while (third.getStatus() != InningsStatus.COMPLETE) {
            third.addOver(sixes(them, you));
            loaded.addOver(sixes(them, you));
            overs++;
            assertEquals(third.getStatus(), loaded.getStatus());
        }
        assertTrue(loaded.isDeclared());
        assertTrue(overs > 1, "It shouldn't declare straight away");
    }

    @Test
    void savedCopyDoesNotChangeWithLaterPlay() {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        SavedMatch saved = MatchMapper.toSaved(match(MatchType.TEST, innings));

        innings.addOver(sixes(you, them));

        assertTrue(saved.inningses().getFirst().overs().isEmpty());
    }

    private static String sample() throws IOException {
        try (InputStream in = MatchMapperTest.class.getResourceAsStream("/persistence/match-format-v1.json")) {
            return new String(Objects.requireNonNull(in).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Matches saved by earlier builds must go on loading, so don't edit the sample to make this pass: a change to the
     * format needs a new version, with its own sample.
     */
    @Test
    void sampleOfFormatVersion1Loads() throws IOException {
        Match match = MatchMapper.decodeVersion1(sample());

        assertEquals(4, match.id());
        assertEquals(MatchType.TEST, match.type());
        assertEquals("Them won the toss and chose to bat", match.toss().summary());
        assertEquals("You2", match.playerTeam().wicketkeeper().name());
        assertEquals(4, match.inningses().size());
        assertTrue(match.inningses().getFirst().isDeclared());
        Innings latest = match.getLatestInnings();
        assertEquals(InningsStatus.IN_PROGRESS, latest.getStatus());
        assertEquals(20, latest.getRunsToWin());
        assertEquals(300, latest.getMaxOvers());
        assertEquals(8, latest.getRuns());
        assertEquals(1, latest.getWickets());
        assertTrue(latest.getPartOver().needsBatter());
        assertEquals(WicketType.CAUGHT, latest.getPartOver().balls().getFirst().missed().type());
        assertEquals(Extra.NO_BALL, latest.getPartOver().balls().get(1).extra());
        assertTrue(latest.getPartOver().balls().getLast().nonStrikerOut());
        assertEquals(BattingAggression.ATTACK, latest.getAggression(latest.nextNonStriker()));
        // Nothing is dropped or renamed on the way back out, so the version 1 records have changed only by gaining the
        // bowlers' accuracy and movement and the batters' traits, which a version 1 match is given as their overall
        // ratings, appeals and fields, of which it had none, and fielders' speed, which it's given as average
        JsonMapper json = JsonMapper.builder().build();
        JsonNode expected = MatchMapper.withFieldingSpeed(
                MatchMapper.withMissingBallFields(MatchMapper.withMissingRatings(json.readTree(sample()))));
        expected.path("inningses").forEach(MatchMapper::withMissingFields);
        assertEquals(expected,
                json.readTree(json.writeValueAsString(MatchMapper.toSaved(match))));
    }

    private static StoredMatch sampleOfVersion(int version) throws IOException {
        try (InputStream in = MatchMapperTest.class.getResourceAsStream(
                "/persistence/match-format-v" + version + ".json")) {
            return JsonMapper.builder().build().readValue(Objects.requireNonNull(in), StoredMatch.class);
        }
    }

    /**
     * The rows of the version 1 sample, as they were stored before the weather was. Like that sample, don't edit it
     * to make this pass.
     */
    @Test
    void sampleOfFormatVersion2LoadsInNeutralWeather() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(2));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        assertEquals(MatchWeather.NEUTRAL, match.weather());
    }

    /**
     * The rows of the version 1 sample, as they were stored before bowlers' accuracy and movement were. Like that
     * sample, don't edit it to make this pass.
     */
    @Test
    void sampleOfFormatVersion3LoadsWithBowlersAsAccurateAndMovingTheBallAsTheirOverallRating() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(3));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        for (Player player : match.playerTeam().players()) {
            BowlingAttributes bowling = player.bowlingAttributes();
            assertEquals(bowling.overallRating(), bowling.accuracy());
            assertEquals(bowling.overallRating(), bowling.movement());
        }
    }

    /**
     * The rows of the version 1 sample, as they were stored before batters' traits were. Like that sample, don't edit
     * it to make this pass.
     */
    @Test
    void sampleOfFormatVersion4LoadsWithBattersTraitsEqualToTheirOverallRating() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(4));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        for (Player player : match.playerTeam().players()) {
            BattingAttributes batting = player.battingAttributes();
            assertEquals(batting.overallRating(), batting.runningAbility());
            assertEquals(batting.overallRating(), batting.powerAbility());
            assertEquals(batting.overallRating(), batting.shortBallAbility());
        }
    }

    /**
     * The rows of the version 1 sample, as they were stored before stoppages were. Like that sample, don't edit it to
     * make this pass.
     */
    @Test
    void sampleOfFormatVersion5LoadsWithoutStoppages() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(5));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        assertEquals(List.of(), match.weather().stoppages());
    }

    /**
     * An old match's overs aren't written again when its own row moves to the current version.
     */
    @Test
    void oversSavedBeforeAppealsLoadUnderACurrentRow() throws IOException {
        StoredMatch old = sampleOfVersion(6);
        StoredMatch mixed = new StoredMatch(old.clientId(), old.matchId(), old.formToken(),
                MatchMapper.FORMAT_VERSION, sampleOfVersion(MatchMapper.FORMAT_VERSION).json(), old.inningses());

        assertSameMatch(MatchMapper.decodeVersion1(sample()), MatchMapper.decode(mixed));
    }

    @Test
    void aReviewWaitingToBeDecidedRoundTrips() {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        BallResult dot = new BallResult(0, false, striker, null).withNonStriker(nonStriker);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                dot.withAppeal(Appeal.pending(WicketType.LBW, null, false, false, 12)).decideReview(true),
                dot.withAppeal(Appeal.pending(WicketType.CAUGHT, them.players().get(1), true, false, 77))),
                null, nonStriker));

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertTrue(loaded.getPartOver().awaitingReview());
        assertEquals(2, loaded.reviewsLeft(Appeal.Side.BOWLING));
        assertEquals(striker.name(), loaded.getPartOver().decideReview(true).striker().name());
    }

    @Test
    void aReviewOfTheLastWicketCanStillBeDecidedAfterLoading() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).wickets(9).overs(2).inProgress()
                .build();
        Player striker = innings.nextStriker();
        Player nonStriker = innings.nextNonStriker();
        BallResult out = new BallResult(0, true, striker, WicketType.LBW).withNonStriker(nonStriker)
                .withAppeal(Appeal.pending(WicketType.LBW, null, true, false, 90));
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(out), null, nonStriker));

        Innings loaded = roundTrip(match(MatchType.TWENTY_OVER, innings)).getLatestInnings();

        assertEquals(InningsStatus.IN_PROGRESS, loaded.getStatus());
        assertEquals(10, loaded.getWickets());
        assertEquals(striker.name(), loaded.getPartOver().decideReview(true).striker().name());
    }

    /**
     * The rows of the version 1 sample, as they were stored before appeals were. Like that sample, don't edit it to
     * make this pass.
     */
    @Test
    void sampleOfFormatVersion6LoadsWithoutAppeals() throws IOException {
        assertSameMatch(MatchMapper.decodeVersion1(sample()), MatchMapper.decode(sampleOfVersion(6)));
    }

    /**
     * The rows of the version 1 sample, as they were stored before the pitch was. Like that sample, don't edit it to
     * make this pass.
     */
    @Test
    void sampleOfFormatVersion7LoadsOnABalancedPitch() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(7));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        assertEquals(PitchSurface.NEUTRAL, match.surface());
    }

    /**
     * The rows of the version 1 sample, as they were stored before trajectories were. Like that sample, don't edit it
     * to make this pass.
     */
    @Test
    void sampleOfFormatVersion8LoadsWithoutTrajectories() throws IOException {
        assertSameMatch(MatchMapper.decodeVersion1(sample()), MatchMapper.decode(sampleOfVersion(8)));
    }

    /**
     * The rows of the version 1 sample, as they were stored before fields were. Like that sample, don't edit it to make
     * this pass.
     */
    @Test
    void sampleOfFormatVersion9LoadsWithoutFields() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(9));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        assertTrue(match.inningses().stream().allMatch(i -> i.getFieldChanges().isEmpty()));
    }

    /**
     * The rows of the version 1 sample, as they were stored before adjusted fields were. Like that sample, don't edit
     * it to make this pass.
     */
    @Test
    void sampleOfFormatVersion10Loads() throws IOException {
        assertSameMatch(MatchMapper.decodeVersion1(sample()), MatchMapper.decode(sampleOfVersion(10)));
    }

    /**
     * The rows of the version 1 sample, as they were stored before fielders' speed was. Like that sample, don't edit
     * it to make this pass.
     */
    @Test
    void sampleOfFormatVersion11LoadsWithFieldersOfAverageSpeed() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(11));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), match);
        assertEquals(FieldingAttributes.AVERAGE_RATING, match.playerTeam().players().getFirst().fielding().speed());
    }

    /**
     * The rows of the version 1 sample, as they were stored before shots were. Like that sample, don't edit it to make
     * this pass.
     */
    @Test
    void sampleOfFormatVersion12Loads() throws IOException {
        assertSameMatch(MatchMapper.decodeVersion1(sample()), MatchMapper.decode(sampleOfVersion(12)));
    }

    /**
     * The rows of the version 1 sample, as they were stored before what players brought into a match was. Like that
     * sample, don't edit it to make this pass.
     */
    @Test
    void sampleOfFormatVersion13LoadsWithNothingBroughtInAndNobodyHurt() throws IOException {
        Match loaded = MatchMapper.decode(sampleOfVersion(13));

        assertSameMatch(MatchMapper.decodeVersion1(sample()), loaded);
        assertEquals(MatchFitness.NONE, loaded.fitness());
        assertEquals(Set.of(), loaded.injured());
    }

    /**
     * The rows of the version 1 sample, as they're stored now. Like that sample, don't edit it to make this pass.
     */
    @Test
    void sampleOfFormatVersion14Loads() throws IOException {
        StoredMatch stored = sampleOfVersion(14);

        assertSameMatch(MatchMapper.decodeVersion1(sample()), MatchMapper.decode(stored));
        assertEquals(stored, MatchMapper.upgrade(new StoredMatch(stored.clientId(), stored.matchId(),
                stored.formToken(), 1, sample(), List.of())), "a version 1 match is moved into these rows");
    }

    @Test
    void whatPlayersBroughtInAndWhoWasHurtRoundTrip() {
        Innings innings = new Innings(you, them, _ -> false, MatchType.TEST);
        innings.addOver(sixes(them, you));
        innings.injure(you.players().getLast());
        MatchFitness fitness = new MatchFitness(Map.of("You3", 12.5), Map.of("You3", 0.001, "Them4", 0.0002));

        Match loaded = roundTrip(match(MatchType.TEST, innings).withFitness(fitness));

        assertEquals(fitness, loaded.fitness());
        assertEquals(Set.of(you.players().getLast()), loaded.getLatestInnings().getUnfit());
        assertEquals(Set.of(you.players().getLast()), loaded.injured());
    }

    /**
     * Matches are saved with these names, so a change that breaks this needs a new format version.
     */
    @Test
    void fieldsAreReadByTheNamesOfTheirPositionsAndPreset() throws IOException {
        StoredMatch stored = sampleOfVersion(11);
        MatchStore.StoredInnings first = stored.inningses().getFirst();
        Match plain = MatchMapper.decode(stored);
        String bowler = plain.inningses().getFirst().getBowlingTeam().players().getLast().name();
        String field = "{\"positions\":[\"FIRST_SLIP\",\"SECOND_SLIP\",\"GULLY\",\"POINT\",\"COVER\",\"MID_OFF\","
                + "\"MID_ON\",\"MIDWICKET\",\"LONG_LEG\"],\"preset\":\"STANDARD\",\"adjusted\":false}";
        String row = first.json().replace("\"fieldChanges\":[],\"keptFields\":{}",
                "\"fieldChanges\":[{\"ball\":3,\"field\":" + field + "}],\"keptFields\":{\"" + bowler + "\":" + field + "}");
        List<MatchStore.StoredInnings> inningses = new ArrayList<>(stored.inningses());
        inningses.set(0, new MatchStore.StoredInnings(0, row, first.overs()));

        Innings loaded = MatchMapper.decode(new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json(), inningses)).inningses().getFirst();

        FieldSetting standard = new FieldSetting(
                FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST), FieldPreset.STANDARD);
        assertEquals(List.of(new FieldChange(3, standard)), loaded.getFieldChanges());
        assertEquals(standard, loaded.getKeptFields().get(loaded.getBowlingTeam().players().getLast()));
    }

    @Test
    void fieldsSavedBeforeFieldersCouldBeMovedAreUnadjusted() throws IOException {
        StoredMatch stored = sampleOfVersion(10);
        MatchStore.StoredInnings first = stored.inningses().getFirst();
        Match plain = MatchMapper.decode(stored);
        String bowler = plain.inningses().getFirst().getBowlingTeam().players().getLast().name();
        String field = "{\"positions\":[\"FIRST_SLIP\",\"SECOND_SLIP\",\"GULLY\",\"POINT\",\"COVER\",\"MID_OFF\","
                + "\"MID_ON\",\"MIDWICKET\",\"LONG_LEG\"],\"preset\":\"STANDARD\"}";
        String row = first.json().replace("\"fieldChanges\":[],\"keptFields\":{}",
                "\"fieldChanges\":[{\"ball\":3,\"field\":" + field + "}],\"keptFields\":{\"" + bowler + "\":" + field + "}");
        List<MatchStore.StoredInnings> inningses = new ArrayList<>(stored.inningses());
        inningses.set(0, new MatchStore.StoredInnings(0, row, first.overs()));

        Innings loaded = MatchMapper.decode(new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json(), inningses)).inningses().getFirst();

        FieldSetting standard = new FieldSetting(
                FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST), FieldPreset.STANDARD);
        assertEquals(List.of(new FieldChange(3, standard)), loaded.getFieldChanges());
        assertEquals(standard, loaded.getKeptFields().get(loaded.getBowlingTeam().players().getLast()));
    }

    @Test
    void fieldsSetAndKeptRoundTrip() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TEST).overs(3).inProgress().build();
        FieldSetting attacking = new FieldSetting(
                FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST), FieldPreset.ATTACKING);
        // Adjusted, though it matches a version of its preset, which only the flag can say
        FieldSetting custom = new FieldSetting(attacking.field(), FieldPreset.ATTACKING, true);
        innings.setField(attacking);
        innings.keepField(innings.getBowlingTeam().players().getLast(), custom);

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertEquals(innings.getFieldChanges(), loaded.getFieldChanges());
        assertEquals(innings.getKeptFields(), loaded.getKeptFields());
    }

    @Test
    void trajectoriesAreSaved() {
        Trajectory trajectory = new Trajectory(Angle.ROUND_THE_WICKET, new PitchSpot(6.5, -12),
                new PitchSpot(5.9, -3.5), -4.5, 2.25, Bounce.KEPT_LOW);
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                new BallResult(1, false, striker, null).withNonStriker(nonStriker).withTrajectory(trajectory)),
                nonStriker, striker));

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertEquals(trajectory, loaded.getPartOver().balls().getFirst().trajectory());
    }

    @Test
    void shotsAreSaved() {
        Shot shot = new Shot(-55, 38, true, Position.MIDWICKET);
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                new BallResult(1, false, striker, null).withNonStriker(nonStriker).withShot(shot),
                new BallResult(4, false, striker, null).withNonStriker(nonStriker)
                        .withShot(new Shot(30, 100, false, null))),
                striker, nonStriker));

        Innings loaded = roundTrip(match(MatchType.TEST, innings)).getLatestInnings();

        assertEquals(shot, loaded.getPartOver().balls().getFirst().shot());
        assertEquals(new Shot(30, 100, false, null), loaded.getPartOver().balls().getLast().shot());
    }

    @Test
    void thePitchIsSaved() {
        PitchArea area = new PitchArea(new PitchSpot(6.5, -12), 1.2, 30);
        PitchSurface surface = new PitchSurface(PitchType.DUSTBOWL, List.of(new PitchFeature.Crack(End.A, area),
                new PitchFeature.LowPatch(End.B, area), new PitchFeature.HighSpot(End.A, area)));

        Match saved = roundTrip(new Match(11, ImmutableList.of(), you, them, MatchType.TEST, null,
                MatchWeather.NEUTRAL, surface));

        assertEquals(surface, saved.surface());
    }

    @Test
    void aCurrentVersionBowlerWithoutAccuracyOrMovementIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        StoredMatch missing = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json().replaceFirst(",\"accuracy\":\\d+", ""), stored.inningses());

        assertThrows(JacksonException.class, () -> MatchMapper.decode(missing));
    }

    @Test
    void aCurrentVersionBatterWithoutATraitIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        StoredMatch missing = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json().replaceFirst(",\"powerAbility\":\\d+", ""), stored.inningses());

        assertThrows(JacksonException.class, () -> MatchMapper.decode(missing));
    }

    @Test
    void anOldBatterWithoutAnOverallRatingIsStillRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(4);
        StoredMatch missing = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json().replaceFirst("\"batting\":\\{\"overallRating\":\\d+,", "\"batting\":{"),
                stored.inningses());

        assertThrows(JacksonException.class, () -> MatchMapper.decode(missing));
    }

    @Test
    void battersTraitsAreSaved() {
        Player hitter = new Player("Hitter", new BattingAttributes(60, 60, 60, 60, 60, BattingHand.LEFT, 40, 90, 55),
                new BowlingAttributes(10), false);
        List<Player> players = new ArrayList<>(you.players());
        players.set(10, hitter);
        Team withHitter = new Team(players, you.name(), you.id(), you.wicketkeeper());

        Match saved = roundTrip(new Match(9, ImmutableList.of(), withHitter, them, MatchType.TEST, null,
                MatchWeather.NEUTRAL));

        assertEquals(hitter.battingAttributes(), saved.playerTeam().players().get(10).battingAttributes());
    }

    @Test
    void anOldBowlerWithoutAnOverallRatingIsStillRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(3);
        StoredMatch missing = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json().replaceFirst("\"overallRating\":21,\"arm\"", "\"arm\""),
                stored.inningses());

        assertThrows(JacksonException.class, () -> MatchMapper.decode(missing));
    }

    @Test
    void bowlersAccuracyAndMovementAreSaved() {
        Player swinger = new Player("Swinger", new BattingAttributes(30),
                new BowlingAttributes(80, BowlingArm.LEFT, BowlingStyle.FAST_MEDIUM, 84, 70, 95), false);
        List<Player> players = new ArrayList<>(you.players());
        players.set(10, swinger);
        Team withSwinger = new Team(players, you.name(), you.id(), you.wicketkeeper());

        Match saved = roundTrip(new Match(9, ImmutableList.of(), withSwinger, them, MatchType.TEST, null,
                MatchWeather.NEUTRAL));

        BowlingAttributes bowling = saved.playerTeam().players().get(10).bowlingAttributes();
        assertEquals(70, bowling.accuracy());
        assertEquals(95, bowling.movement());
    }

    @Test
    void fieldersSpeedIsSaved() {
        Match saved = roundTrip(new Match(9, ImmutableList.of(), you, them, MatchType.TEST, null,
                MatchWeather.NEUTRAL));

        assertEquals(new FieldingAttributes(63, 33, 53), saved.playerTeam().players().get(2).fielding());
    }

    @Test
    void aVersion2MatchIsSavedAgainInTheCurrentVersion() throws IOException {
        StoredMatch version2 = sampleOfVersion(2);
        Match match = MatchMapper.decode(version2);

        StoredMatch saved = MatchMapper.encode(version2.clientId(), version2.formToken(), match,
                new Progress(match.inningses().size() - 1, match.getLatestInnings().getOvers().size()));

        assertEquals(MatchMapper.FORMAT_VERSION, saved.formatVersion());
        assertEquals(sampleOfVersion(MatchMapper.FORMAT_VERSION).json(), saved.json());
    }

    @Test
    void aVersion2RowThatIsntAnObjectIsRefused() {
        StoredMatch notAnObject = new StoredMatch("client", 1, null, 2, "[]", List.of());

        assertThrows(JacksonException.class, () -> MatchMapper.decode(notAnObject));
    }

    @Test
    void theWeatherIsSaved() {
        Match test = new Match(7, ImmutableList.of(), you, them, MatchType.TEST, null,
                new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR, Weather.Sky.CLEAR,
                        Weather.Sky.CLOUDY, Weather.Sky.OVERCAST), false));
        roundTrip(test);

        roundTrip(new Match(8, ImmutableList.of(), you, them, MatchType.TWENTY_OVER, null,
                new MatchWeather(List.of(Weather.Sky.CLEAR), true)));
    }

    @Test
    void stoppagesAndAnInningsCutShortByThemAreSaved() {
        Match match = new Match(10, ImmutableList.of(), you, them, MatchType.TEST, null, new MatchWeather(
                List.of(Weather.Sky.OVERCAST), false,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 1, 20), new Stoppage(Stoppage.Cause.BAD_LIGHT, 80, 10))));
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        innings.cutShort(200);
        match = match.withInnings(innings);

        Match saved = roundTrip(match);

        assertEquals(match.weather(), saved.weather());
        assertEquals(200, saved.getLatestInnings().getMaxOvers());
        assertEquals(match.oversElapsed(), saved.oversElapsed());
    }

    @Test
    void unknownFormatVersionIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        StoredMatch newer = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                MatchMapper.FORMAT_VERSION + 1, stored.json(), stored.inningses());

        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(newer));
        assertThrows(IllegalArgumentException.class, () -> MatchMapper.upgrade(stored), "it's already the current version");
        StoredMatch elsewhere = new StoredMatch(stored.clientId(), 5, null, 1, sample(), List.of());
        assertThrows(IllegalArgumentException.class, () -> MatchMapper.upgrade(elsewhere), "it holds match 4");
    }

    @Test
    void aSaveOnlyEncodesWhatIsntStoredYet() {
        Innings first = new Innings(them, you, _ -> false, MatchType.TEST);
        first.addOver(sixes(you, them));
        first.addOver(sixes(you, them));
        first.addOver(sixes(you, them));
        Innings second = new Innings(you, them, _ -> false, MatchType.TEST);
        second.addOver(sixes(them, you));
        Match match = match(MatchType.TEST, first, second);
        StoredMatch whole = MatchMapper.encode("client", "form", match, Progress.NOTHING);

        StoredMatch latest = MatchMapper.encode("client", "form", match, new Progress(1, 1));
        StoredMatch partly = MatchMapper.encode("client", "form", match, new Progress(0, 2));

        assertEquals(whole.json(), latest.json());
        assertEquals(List.of(new StoredInnings(1, whole.inningses().get(1).json(), List.of())), latest.inningses());
        assertEquals(List.of(0, 1), partly.inningses().stream().map(StoredInnings::index).toList());
        assertEquals(List.of(whole.inningses().getFirst().overs().getLast()), partly.inningses().getFirst().overs());
        assertEquals(whole.inningses().get(1), partly.inningses().get(1));
        assertEquals(new Progress(1, 1), whole.after(Progress.NOTHING));
        assertEquals(new Progress(1, 1), latest.after(new Progress(1, 1)));
        assertEquals(new Progress(1, 1), partly.after(new Progress(0, 2)));
    }

    @Test
    void aNewInningsWithoutOversIsStoredFromItsStart() {
        Innings first = new Innings(them, you, _ -> false, MatchType.TEST);
        first.addOver(sixes(you, them));
        Match match = match(MatchType.TEST, first, new Innings(you, them, _ -> false, MatchType.TEST));

        Progress stored = new Progress(0, 1);
        assertEquals(new Progress(1, 0), MatchMapper.encode("c", null, match, stored).after(stored));
        StoredMatch beforeTheToss = MatchMapper.encode("c", null, match(MatchType.TEST), Progress.NOTHING);
        assertEquals(Progress.NOTHING, beforeTheToss.after(Progress.NOTHING));
    }

    @Test
    void aMissingInningsOrOverIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(3);
        List<StoredInnings> inningses = stored.inningses();
        StoredInnings first = inningses.getFirst();

        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(with(stored, inningses.subList(1, 4))));
        StoredInnings overMissing = new StoredInnings(0, first.json(),
                List.of(new StoredOver(1, first.overs().getFirst().json())));
        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(with(stored,
                List.of(overMissing, inningses.get(1), inningses.get(2), inningses.get(3)))));
        StoredInnings noRow = new StoredInnings(0, null, first.overs());
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(
                with(stored, List.of(noRow, inningses.get(1), inningses.get(2), inningses.get(3)))));
        assertEquals("Innings 0 has overs but no row", refused.getMessage());
    }

    private static StoredMatch with(StoredMatch stored, List<StoredInnings> inningses) {
        return new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(), stored.formatVersion(),
                stored.json(), inningses);
    }

    @Test
    void unknownFieldIsRefused() throws IOException {
        String json = sample().replaceFirst("\\{", "{\"weather\": \"fine\",");

        assertThrows(JacksonException.class, () -> MatchMapper.decodeVersion1(json));
    }

    @Test
    void missingFieldIsRefused() throws IOException {
        String json = changed("\"declared\"\\s*:\\s*true\\s*,", "");

        assertThrows(JacksonException.class, () -> MatchMapper.decodeVersion1(json));
    }

    @Test
    void unknownPlayerIsRefused() throws IOException {
        String json = changed("\"bowler\"\\s*:\\s*\"[^\"]+\"", "\"bowler\": \"Nobody\"");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> MatchMapper.decodeVersion1(json));
        assertTrue(refused.getMessage().startsWith("Nobody isn't in the"), refused.getMessage());
    }

    @Test
    void unknownTeamIsRefused() throws IOException {
        String json = changed("\"battingTeamId\"\\s*:\\s*\\d+", "\"battingTeamId\": 99");

        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decodeVersion1(json));
    }

    @Test
    void playerNamedTwiceInASideIsRefused() throws IOException {
        String json = changed("\"name\"\\s*:\\s*\"You3\"", "\"name\": \"You4\"");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> MatchMapper.decodeVersion1(json));
        assertEquals("You4 is in the You XI twice", refused.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"type", "playerTeam", "inningses", "players", "batting", "overs", "balls", "bowler",
            "status", "aggression"})
    void nullWhereAMatchNeedsAValueIsRefused(String field) throws IOException {
        JsonMapper json = JsonMapper.builder().build();
        JsonNode sample = json.readTree(sample());
        ((ObjectNode) sample.findParent(field)).putNull(field);
        String damaged = json.writeValueAsString(sample);

        assertThrows(JacksonException.class, () -> MatchMapper.decodeVersion1(damaged));
    }

    @Test
    void listedBatterWithoutAnAggressionIsRefused() throws IOException {
        String json = changed("\"ATTACK\"", "null");

        assertThrows(JacksonException.class, () -> MatchMapper.decodeVersion1(json));
    }

    @Test
    void sideBowlingToItselfIsRefused() throws IOException {
        // The first innings is the opposition's, bowled by the user's side
        String json = changed("\"bowlingTeamId\"\\s*:\\s*1", "\"bowlingTeamId\": 2");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> MatchMapper.decodeVersion1(json));
        assertEquals("A team can't bowl to itself", refused.getMessage());
    }

    private static String changed(String regex, String replacement) throws IOException {
        String sample = sample();
        String changed = sample.replaceFirst(regex, replacement);
        assertNotEquals(sample, changed);
        return changed;
    }
}
