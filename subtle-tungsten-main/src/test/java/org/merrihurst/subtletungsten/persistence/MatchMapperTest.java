package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Dismissals;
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
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.NewBallCalls;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;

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

    /**
     * A format is saved by its name, as it was when it was an enum, so those that are only data load too.
     */
    @Test
    void everyKindOfFormatRoundTrips() {
        for (MatchType type : new MatchType[]{MatchType.T10, MatchType.HUNDRED, MatchType.limitedOvers(15)}) {
            Match match = new Match(3, ImmutableList.of(), you, them, type);
            assertTrue(MatchMapper.encode("client", null, match, Progress.NOTHING).json()
                    .contains("\"type\":\"" + type.name() + "\""));
            assertEquals(type, roundTrip(match).type());
        }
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
    void anEasyCaptainsDeclarationIsRestoredAsTheLiveInningsHasIt() {
        // Captained by a poor tactician, who misses calls of their own as well as the easy game's
        Player poor = them.players().get(3).withCaptaincy(new CaptaincyAttributes(50, 0));
        Team captained = new Team(them.players().stream().map(p -> p.equals(poor) ? poor : p).toList(),
                them.name(), them.id(), them.wicketkeeper()).captainedBy(poor);
        int battedOn = 0;
        // Leads that see the rule declare at different points, each a fresh chance for the captain to miss it
        for (int firstInnings = 300; firstInnings < 400; firstInnings += 5) {
            battedOn += replayed(captained, firstInnings) ? 1 : 0;
        }
        assertTrue(battedOn > 0, "an easy captain sometimes bats on past the rule's declaration");
    }

    /**
     * Plays the third innings of a Test at Easy, live and restored from a save after its first over, and checks the
     * two declare together.
     *
     * @return whether the live innings batted on past where the rule itself would have declared
     */
    private boolean replayed(Team captained, int firstInnings) {
        Match before = new Match(7, ImmutableList.of(
                InningsFixtures.innings(captained, you, MatchType.TEST).runs(firstInnings).wickets(10).overs(100)
                        .build(),
                InningsFixtures.innings(you, captained, MatchType.TEST).runs(150).wickets(10).overs(60).build()),
                you, captained, MatchType.TEST, new Toss(Toss.Coin.TAILS, captained, captained))
                .withDifficulty(Difficulty.EASY);
        // As MatchSetup has it for the computer's side, from MatchService's captain at the match's difficulty
        Innings live = new Innings(you, captained,
                new RulebookCaptain().at(Difficulty.EASY).declare(before, captained), MatchType.TEST);
        Innings ruled = new Innings(you, captained, DeclarationRule.forNextInnings(before, captained),
                MatchType.TEST);
        for (Innings innings : List.of(live, ruled)) {
            innings.setMaxOvers(before.maxOversForNextInnings());
            innings.addOver(sixes(captained, you));
        }

        Innings loaded = roundTrip(before.withInnings(live)).getLatestInnings();

        int overs = 0;
        int ruledAfter = 0;
        while (live.getStatus() != InningsStatus.COMPLETE) {
            live.addOver(sixes(captained, you));
            loaded.addOver(sixes(captained, you));
            overs++;
            assertEquals(live.getStatus(), loaded.getStatus(), firstInnings + " after " + overs);
            if (ruled.getStatus() != InningsStatus.COMPLETE) {
                ruled.addOver(sixes(captained, you));
                ruledAfter = overs;
            }
        }
        assertTrue(loaded.isDeclared());
        assertTrue(overs >= ruledAfter, "never before the rule");
        return overs > ruledAfter;
    }

    @Test
    void savedCopyDoesNotChangeWithLaterPlay() {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        SavedMatch saved = MatchMapper.toSaved(match(MatchType.TEST, innings));

        innings.addOver(sixes(you, them));

        assertTrue(saved.inningses().getFirst().overs().isEmpty());
    }

    /**
     * Matches saved by earlier builds must go on loading, so don't edit the sample to make this pass: a change to the
     * format needs a new version, with its own sample.
     */
    @Test
    void sampleOfTheCurrentFormatLoads() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        Match match = MatchMapper.decode(stored);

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
        assertEquals("Kennet Park", match.ground().name());
        assertEquals(65.5, match.ground().boundary().distanceTowards(22.5));
        assertEquals(OptionalLong.of(1), match.ground().homeTeamId());
        assertEquals(Category.WOMEN, match.category());
        assertTrue(match.dayNight());
        assertEquals(0.001, match.fitness().knockRisk());
        assertEquals(List.of("You12"), match.reserves().of(match.playerTeam()).stream().map(Player::name).toList());
        assertEquals(new RetiredHurt(RetiredHurt.Injury.KNOCK),
                match.inningses().get(1).getOvers().getFirst().ballResults().getLast().retired());
        BallResult misfielded = match.inningses().getFirst().getOvers().getFirst().ballResults().getLast();
        assertEquals(Fumble.Kind.MISFIELD, misfielded.fumble().kind());
        assertEquals("You5", misfielded.fumble().fielder().name());
        assertEquals(1, misfielded.fumble().runs());
        assertFalse(match.inningses().getFirst().isRollable());
        assertEquals(List.of(new Rolled(0, 1, Roller.HEAVY)), match.inningses().get(1).getRollings());
        assertTrue(match.inningses().get(2).isRollable());
        assertEquals(new Variation(Variation.Kind.SLOWER_BALL, true),
                latest.getPartOver().balls().getFirst().trajectory().variation());
        assertEquals(new Shot(-140, 60, true, null, ShotKind.RAMP),
                latest.getPartOver().balls().getFirst().shot());
        // Nothing is dropped or renamed on the way back out
        assertEquals(stored, MatchMapper.encode(stored.clientId(), stored.formToken(), match, Progress.NOTHING));
    }

    /**
     * Matches saved before batters retired hurt are still read, as ones in which nobody did, nobody was in reserve and
     * nobody could be hurt by a ball. Don't edit the sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeRetirementsHurtsNobody() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.WITHOUT_RETIREMENTS);
        Match match = MatchMapper.decode(stored);

        assertEquals(0, match.fitness().knockRisk());
        assertEquals(Reserves.NONE.of(match.playerTeam()), match.reserves().of(match.playerTeam()));
        for (Innings innings : match.inningses()) {
            innings.getOvers().forEach(over -> over.ballResults().forEach(ball -> assertNull(ball.retired())));
        }
        assertTrue(match.getLatestInnings().getPartOver().balls().stream().allMatch(ball -> ball.retired() == null));
        StoredMatch again = MatchMapper.encode(stored.clientId(), stored.formToken(), match, Progress.NOTHING);
        assertEquals(MatchMapper.FORMAT_VERSION, again.formatVersion());
        assertEquals(8, MatchMapper.decode(again).getLatestInnings().getRuns());
    }

    /**
     * Matches saved before fielders fumbled are still read, as ones in which nobody did. Don't edit the sample to
     * make this pass.
     */
    @Test
    void aMatchSavedBeforeFumblesHasNone() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.WITHOUT_FUMBLES);
        Match match = MatchMapper.decode(stored);

        for (Innings innings : match.inningses()) {
            innings.getOvers().forEach(over -> over.ballResults().forEach(ball -> assertNull(ball.fumble())));
        }
        assertTrue(match.getLatestInnings().getPartOver().balls().stream().allMatch(ball -> ball.fumble() == null));
        assertEquals(new RetiredHurt(RetiredHurt.Injury.KNOCK),
                match.inningses().get(1).getOvers().getFirst().ballResults().getLast().retired());
        StoredMatch again = MatchMapper.encode(stored.clientId(), stored.formToken(), match, Progress.NOTHING);
        assertEquals(MatchMapper.FORMAT_VERSION, again.formatVersion());
        assertEquals(match.getLatestInnings().getRuns(), MatchMapper.decode(again).getLatestInnings().getRuns());
    }

    @Test
    void aConcussionReplacementIsInTheSideAfterLoading() {
        Player reserve = new Player("You12", you.players().getFirst().battingAttributes(),
                you.players().getFirst().bowlingAttributes(), false, 0, you.players().getFirst().fielding());
        Player concussed = you.players().get(0);
        Player partner = you.players().get(1);
        Player next = you.players().get(2);
        BallResult hit = new BallResult(0, false, concussed, null).withNonStriker(partner)
                .withRetired(new RetiredHurt(RetiredHurt.Injury.CONCUSSION, reserve));
        BallResult dot = new BallResult(0, false, next, null).withNonStriker(partner);
        Innings first = new Innings(them, you, _ -> false, MatchType.TEST);
        first.setMaxOvers(1);
        first.addOver(new Over(them.players().getLast(), ImmutableList.of(hit, dot, dot, dot, dot, dot), partner,
                next));
        Match match = match(MatchType.TEST, first)
                .withReserves(new Reserves(Map.of(you.id(), List.of(reserve))))
                .withFitness(new MatchFitness(Map.of(), Map.of(), Map.of(), 0.002));
        Innings second = new Innings(match.asItStands(you), them, _ -> false, MatchType.TEST);

        Match loaded = roundTrip(match.withInnings(second));

        assertEquals(reserve, loaded.inningses().getFirst().getBattingTeam().players().getFirst());
        assertEquals(reserve, loaded.getLatestInnings().getBowlingTeam().players().getFirst());
        assertEquals(Set.of(concussed), loaded.injured());
        assertEquals(List.of(), loaded.reservesLeft(you));
        assertEquals(0.002, loaded.fitness().knockRisk());
    }

    @Test
    void aSubstituteFieldsAgainAfterLoading() {
        Player reserve = new Player("Them12", them.players().getFirst().battingAttributes(),
                them.players().getFirst().bowlingAttributes(), false, 0, them.players().getFirst().fielding());
        Player hurt = them.players().get(5);
        Player striker = you.players().get(0);
        Player partner = you.players().get(1);
        BallResult caught = new BallResult(0, true, striker, WicketType.CAUGHT, reserve, null).withNonStriker(partner);
        BallResult dot = new BallResult(0, false, you.players().get(2), null).withNonStriker(partner);
        Match before = match(MatchType.TEST).withReserves(new Reserves(Map.of(them.id(), List.of(reserve))));
        Innings first = new Innings(them, you, _ -> false, MatchType.TEST)
                .withSubstitutes(before.reservesLeft(them));
        first.injure(hurt);
        first.addOver(new Over(them.players().getLast(), ImmutableList.of(caught, dot, dot, dot, dot, dot), partner,
                you.players().get(2)));

        Match loaded = roundTrip(before.withInnings(first));

        Innings innings = loaded.getLatestInnings();
        assertEquals(reserve, innings.getOvers().getFirst().ballResults().getFirst().fielder());
        assertTrue(innings.getFieldingTeam().players().contains(reserve));
        assertFalse(innings.getFieldingTeam().players().contains(hurt));
        assertEquals("c sub (Them12) b " + them.players().getLast().name(),
                Scorecard.of(innings).batters().getFirst().dismissal());
    }

    /**
     * Matches saved before the ground was are still read, as being at the neutral ground, where they were all played.
     * Don't edit the sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeTheGroundWasIsAtTheNeutralGround() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.WITHOUT_GROUND);
        Match match = MatchMapper.decode(stored);

        assertEquals(MatchGround.NEUTRAL, match.ground());
        assertEquals(4, match.inningses().size());
        assertEquals(8, match.getLatestInnings().getRuns());
        // It's saved again in the current format, ground and all
        StoredMatch again = MatchMapper.encode(stored.clientId(), stored.formToken(), match, Progress.NOTHING);
        assertEquals(MatchMapper.FORMAT_VERSION, again.formatVersion());
        assertEquals(MatchGround.NEUTRAL, MatchMapper.decode(again).ground());
        assertEquals(Category.MEN, match.category());
    }

    /**
     * Matches saved before a match said whose game it was are still read, as men's, as they all were. Don't edit the
     * sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeTheCategoryWasIsMens() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.WITHOUT_CATEGORY);
        Match match = MatchMapper.decode(stored);

        assertEquals(Category.MEN, match.category());
        assertEquals("Kennet Park", match.ground().name());
        assertEquals(Map.of("You1", 0.05), match.fitness().nerves());
        assertEquals(8, match.getLatestInnings().getRuns());
        StoredMatch again = MatchMapper.encode(stored.clientId(), stored.formToken(), match, Progress.NOTHING);
        assertEquals(MatchMapper.FORMAT_VERSION, again.formatVersion());
        assertEquals(Category.MEN, MatchMapper.decode(again).category());
    }

    @Test
    void thePlayersFinerAttributesAreRead() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        Player first = match.playerTeam().players().getFirst();

        assertEquals(44, first.battingAttributes().composure());
        assertEquals(25, first.bowlingAttributes().stamina());
        assertEquals(26, first.bowlingAttributes().death());
        assertEquals(new FieldingAttributes(61, 31, 70, 67, 63), first.fielding());
        StoredMatch again = MatchMapper.encode("6c1f3e0a-2b7d-4c55-9a1e-0f3d2b8c4e71", null, match, Progress.NOTHING);
        assertEquals(first.fielding(), MatchMapper.decode(again).playerTeam().players().getFirst().fielding());
    }

    /**
     * Matches saved before there were finer attributes are still read, with each at its headline, as everyone's then
     * was. Don't edit the sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeFinerAttributesPlaysEveryoneUnrated() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_FINER));

        for (Team team : List.of(match.playerTeam(), match.opposingTeam())) {
            for (Player player : team.players()) {
                BattingAttributes batting = player.battingAttributes();
                BowlingAttributes bowling = player.bowlingAttributes();
                assertEquals(batting.overallRating(), batting.composure());
                assertEquals(bowling.overallRating(), bowling.stamina());
                assertEquals(bowling.overallRating(), bowling.death());
                assertEquals(player.fielding().fielding(), player.fielding().closeCatching());
                assertEquals(player.fielding().speed(), player.fielding().throwing());
            }
        }
        // The rest of the row reads as it did, its category included
        assertEquals(Category.WOMEN, match.category());
        assertEquals(Map.of("You1", 0.05), match.fitness().nerves());
    }

    @Test
    void theCategoryIsSaved() {
        Match match = match(MatchType.TWENTY_OVER, new Innings(them, you, _ -> false, MatchType.TWENTY_OVER))
                .withCategory(Category.WOMEN);

        assertEquals(Category.WOMEN, roundTrip(match).category());
    }

    @Test
    void thePlayersNervesAreRead() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        assertEquals(Map.of("You1", 0.05), match.fitness().nerves());
        StoredMatch again = MatchMapper.encode("6c1f3e0a-2b7d-4c55-9a1e-0f3d2b8c4e71", null, match, Progress.NOTHING);
        assertEquals(match.fitness(), MatchMapper.decode(again).fitness());
    }

    @Test
    void theCaptainAndEveryonesCaptaincyAreSaved() {
        Team captained = you.withEach(p -> p.withCaptaincy(new CaptaincyAttributes(30 + p.form() + 6,
                70 - p.form()))).captainedBy(you.players().get(4));

        Match saved = roundTrip(new Match(14, ImmutableList.of(), captained, them, MatchType.TEST, null));

        assertEquals("You5", saved.playerTeam().captain().name());
        assertEquals(new CaptaincyAttributes(35, 71), saved.playerTeam().captain().captaincy());
        assertNull(saved.opposingTeam().captain());
    }

    @Test
    void theCaptainAndCaptaincyAreRead() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        assertEquals("You1", match.playerTeam().captain().name());
        assertEquals(new CaptaincyAttributes(72, 64), match.playerTeam().captain().captaincy());
        assertNull(match.opposingTeam().captain());
    }

    /**
     * Matches saved before captains were are still read, as ones nobody captains. Don't edit the sample to make this
     * pass.
     */
    @Test
    void aMatchSavedBeforeCaptainsWereIsOneNobodyCaptains() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_CAPTAINS));
        assertNull(match.playerTeam().captain());
        assertNull(match.opposingTeam().captain());
        match.playerTeam().players().forEach(p -> assertEquals(CaptaincyAttributes.AVERAGE, p.captaincy()));
        assertEquals(Map.of("Them2", -0.6), match.fitness().confidence());
    }

    @Test
    void thePlayersConfidenceIsRead() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        assertEquals(Map.of("Them2", -0.6), match.fitness().confidence());
        StoredMatch again = MatchMapper.encode("6c1f3e0a-2b7d-4c55-9a1e-0f3d2b8c4e71", null, match, Progress.NOTHING);
        assertEquals(match.fitness(), MatchMapper.decode(again).fitness());
    }

    @Test
    void theHistoryBetweenThePlayersIsRead() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        assertEquals(new Dismissals(2, 1), match.fitness().history().of("You1", "Them2"));
    }

    /**
     * Matches saved before the history between the players was are still read, as ones with none. Don't edit the sample
     * to make this pass.
     */
    @Test
    void aMatchSavedBeforeHistoryWasHasNone() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_HISTORY));
        assertEquals(HeadToHead.NONE, match.fitness().history());
        assertEquals(Map.of("Them2", -0.6), match.fitness().confidence());
    }

    /**
     * Matches saved before confidence was are still read, as ones nobody brings any to. Don't edit the sample to make
     * this pass.
     */
    @Test
    void aMatchSavedBeforeConfidenceWasIsOneNobodyBringsAnyTo() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_CONFIDENCE));
        assertEquals(Map.of(), match.fitness().confidence());
        assertEquals(Map.of("You1", 0.05), match.fitness().nerves());
        assertEquals(44, match.playerTeam().players().getFirst().battingAttributes().composure());
    }

    /**
     * Matches saved before nerves were are still read, as ones nobody was nervous about. Don't edit the sample to
     * make this pass.
     */
    @Test
    void aMatchSavedBeforeNervesWereIsOneNobodyIsNervousAbout() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_NERVES));
        assertEquals(Map.of(), match.fitness().nerves());
        assertEquals(new MatchGround("Kennet Park", match.ground().boundary(), OptionalLong.of(1)),
                match.ground());
        assertEquals(8, match.getLatestInnings().getRuns());
    }

    @Test
    void aDamagedRowOfTheFormatBeforeTheGroundIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.WITHOUT_GROUND);
        StoredMatch damaged = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), "[]", stored.inningses());

        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(damaged));
    }

    /**
     * Matches saved before there was a difficulty are still read, as ones at normal difficulty. Don't edit the sample
     * to make this pass.
     */
    @Test
    void aMatchSavedBeforeDifficultyIsAtNormal() throws IOException {
        assertEquals(Difficulty.NORMAL,
                MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_DIFFICULTY)).difficulty());
        assertEquals(Difficulty.EASY, MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION)).difficulty());
    }

    /**
     * Matches saved before there were day-night ones are still read, as played by day. Don't edit the sample to make
     * this pass.
     */
    @Test
    void aMatchSavedBeforeDayNightMatchesIsPlayedByDay() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_DAY_NIGHT));
        assertFalse(match.dayNight());
        assertNull(match.getLatestInnings().getDayNight());
    }

    /**
     * Being played by day is all that a match saved in each version since variations is given for lacking day-night
     * matches: it keeps its variations, tie, bad light and rare calls, from whichever version brought each in.
     */
    @Test
    void aMatchSavedBeforeDayNightMatchesKeepsWhatItsVersionHad() throws IOException {
        for (int version : List.of(MatchMapper.WITHOUT_TIE_BREAK, MatchMapper.WITHOUT_BAD_LIGHT,
                MatchMapper.WITHOUT_RARE_LAWS, MatchMapper.WITHOUT_DAY_NIGHT)) {
            Match match = MatchMapper.decode(sampleOfVersion(version));
            String told = "version " + version;
            assertFalse(match.dayNight(), told);
            assertEquals(new Variation(Variation.Kind.SLOWER_BALL, true), match.getLatestInnings().getPartOver()
                    .balls().getFirst().trajectory().variation(), told);
            assertEquals(version >= MatchMapper.WITHOUT_RARE_LAWS ? 1.5 : 1, match.weather().badLight(), told);
            assertEquals(version == MatchMapper.WITHOUT_DAY_NIGHT ? 1 : 0, match.inningses().stream()
                    .flatMap(innings -> innings.getOvers().stream()).flatMap(over -> over.ballResults().stream())
                    .filter(BallResult::ranShort).count(), told);
        }

        TieBreak cupTie = new TieBreak(TieBreak.Rule.MUST_BE_SETTLED, null);
        StoredMatch now = MatchMapper.encode("alice", null, new Match(15, ImmutableList.of(), you, them,
                MatchType.TWENTY_OVER, null).withTieBreak(cupTie), Progress.NOTHING);
        String before = now.json().replace(",\"dayNight\":false", "");
        assertNotEquals(now.json(), before);
        assertEquals(cupTie, MatchMapper.decode(new StoredMatch(now.clientId(), now.matchId(), now.formToken(),
                MatchMapper.WITHOUT_DAY_NIGHT, before, now.inningses())).tieBreak());
    }

    @Test
    void aDayNightMatchsInningsKnowsItsEveningsAfterLoading() {
        Match before = match(MatchType.TEST,
                InningsFixtures.innings(them, you, MatchType.TEST).runs(200).wickets(10).overs(41).build())
                .withDayNight(true);
        Match live = before.withInnings(new Innings(them, you, _ -> false, MatchType.TEST));
        live.getLatestInnings().addOver(sixes(you, them));

        Match loaded = roundTrip(live);

        assertTrue(loaded.dayNight());
        assertEquals(live.getLatestInnings().getDayNight(), loaded.getLatestInnings().getDayNight());
        assertEquals(live.weatherNow(), loaded.weatherNow());
    }

    /**
     * Matches saved before bowlers had finer detail are still read, as ones whose bowlers have none. Don't edit the
     * sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeBowlingDetailHasBowlersWithNone() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_BOWLING_DETAIL));
        Stream.of(match.playerTeam(), match.opposingTeam()).flatMap(t -> t.players().stream())
                .forEach(p -> assertEquals(BowlingDetail.NEUTRAL, p.bowlingAttributes().detail()));
        assertEquals(new BowlingDetail(6, -6, 4, 0, 0, -3), MatchMapper.decode(
                sampleOfVersion(MatchMapper.FORMAT_VERSION)).playerTeam().players().getFirst().bowlingAttributes()
                .detail());
    }

    @Test
    void aMatchSavedBeforeSuperOversCouldBePlayedHasItsTieStand() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_TIE_BREAK));

        assertEquals(TieBreak.NONE, match.tieBreak());
        assertEquals(1, match.weather().badLight());
        // Its bowlers already had variations, which it keeps
        assertEquals(new Variation(Variation.Kind.SLOWER_BALL, true),
                match.getLatestInnings().getPartOver().balls().getFirst().trajectory().variation());
    }

    @Test
    void whatASuperOverSettlesAndItsRulesAreSaved() {
        SuperOver superOver = new SuperOver(3, 2, you.id(), List.of(
                new SuperOver.Side(you.id(), you.players().subList(3, 6).stream().map(Player::name).toList(),
                        Set.of(you.players().getFirst().name()), Set.of(), Set.of(you.players().getLast().name())),
                new SuperOver.Side(them.id(), List.of(), Set.of(), Set.of(them.players().get(4).name()), Set.of())));
        TieBreak tieBreak = new TieBreak(TieBreak.Rule.STANDS, superOver);

        Match saved = roundTrip(new Match(15, ImmutableList.of(), you, them, MatchType.SUPER_OVER, null)
                .withTieBreak(tieBreak));

        assertEquals(tieBreak, saved.tieBreak());
        assertEquals(MatchType.SUPER_OVER, saved.type());
    }

    @Test
    void aBowlersDetailIsSaved() {
        BowlingDetail detail = new BowlingDetail(5, -5, 9, 0, 0, -4);
        Team detailed = them.withEach(p -> new Player(p.name(), p.battingAttributes(),
                p.bowlingAttributes().withDetail(detail), p.wicketkeeper(), p.form(), p.fielding(), p.captaincy()));

        Match saved = roundTrip(new Match(15, ImmutableList.of(), you, detailed, MatchType.TEST, null));

        saved.opposingTeam().players().forEach(p -> assertEquals(detail, p.bowlingAttributes().detail()));
        saved.playerTeam().players().forEach(p -> assertEquals(BowlingDetail.NEUTRAL, p.bowlingAttributes().detail()));
    }

    @Test
    void aMatchSavedBeforeTheUserTookTheirOwnNewBallsLeavesThemToTheRule() throws IOException {
        Match old = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_NEW_BALLS));
        assertTrue(old.inningses().stream().allMatch(innings -> innings.getNewBallCalls() == null));
        Match current = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        assertEquals(new NewBallCalls(List.of(), 1), current.inningses().getFirst().getNewBallCalls());
        assertNull(current.getLatestInnings().getNewBallCalls());
    }

    @Test
    void aGroundWhoseHomeSideIsntPlayingIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        StoredMatch damaged = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(),
                stored.formatVersion(), stored.json().replace("\"homeTeamId\":1}", "\"homeTeamId\":9}"),
                stored.inningses());
        assertNotEquals(stored.json(), damaged.json());

        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(damaged));
    }

    @Test
    void theGroundIsSaved() {
        MatchGround ground = new MatchGround("Ouse Meadow", Boundary.round(62), OptionalLong.of(them.id()));

        Match saved = roundTrip(new Match(12, ImmutableList.of(), you, them, MatchType.TEST, null,
                MatchWeather.NEUTRAL, PitchSurface.NEUTRAL, MatchFitness.NONE, ground));

        assertEquals(ground, saved.ground());
    }

    @Test
    void aGroundThatIsNeitherSidesIsSaved() {
        MatchGround ground = new MatchGround("Headquarters", Boundary.round(75), OptionalLong.empty());

        Match saved = roundTrip(new Match(13, ImmutableList.of(), you, them, MatchType.TEST, null,
                MatchWeather.NEUTRAL, PitchSurface.NEUTRAL, MatchFitness.NONE, ground));

        assertEquals(ground, saved.ground());
    }

    @Test
    void wherePlayersPreferToBatIsSaved() {
        BattingPreference opener = new BattingPreference(BattingRole.OPENER, 70);
        Team preferring = you.withEach(p -> p.name().equals("You3") ? p.withPreference(opener) : p);

        Match saved = roundTrip(new Match(15, ImmutableList.of(), preferring, them, MatchType.TEST, null));

        assertEquals(opener, saved.playerTeam().players().get(2).preference());
        assertEquals(BattingPreference.NONE, saved.playerTeam().players().get(3).preference());
    }

    @Test
    void wherePlayersPreferToBatIsRead() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION));
        assertEquals(new BattingPreference(BattingRole.OPENER, 80), match.playerTeam().players().getFirst().preference());
        assertEquals(new BattingPreference(BattingRole.LOWER_ORDER, 25),
                match.opposingTeam().players().get(2).preference());
        assertEquals(BattingPreference.NONE, match.playerTeam().players().get(1).preference());
    }

    /**
     * Matches saved before players preferred where they bat are still read, as ones nobody minds where they bat.
     * Don't edit the sample to make this pass.
     */
    @Test
    void aMatchSavedBeforePreferencesIsOneNobodyMindsWhereTheyBat() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_PREFERENCES));
        match.playerTeam().players().forEach(p -> assertEquals(BattingPreference.NONE, p.preference()));
        match.opposingTeam().players().forEach(p -> assertEquals(BattingPreference.NONE, p.preference()));
        assertEquals("You1", match.playerTeam().captain().name());
    }

    /**
     * An innings in progress goes on unrolled, as it would have been played by the build that saved it.
     */
    @Test
    void aMatchSavedBeforeRollersHasNoneInItsInningses() throws IOException {
        Match match = MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_ROLLERS));

        assertEquals(new Variation(Variation.Kind.SLOWER_BALL, true),
                match.getLatestInnings().getPartOver().balls().getFirst().trajectory().variation(), "kept as saved");
        assertTrue(match.inningses().stream().noneMatch(Innings::isRollable));
        assertEquals(match.unrolledPitch(), match.pitch());
    }

    /**
     * An older save is filled in only with what its version lacked, so whatever it had is written back as it was: by 28
     * the variations, by 31 the umpires' rare calls, by 33 the rollers, and so on.
     */
    @ParameterizedTest
    @ValueSource(ints = {28, 29, 30, 31, 32, 33, 34})
    void anOlderSaveKeepsEverythingItHad(int version) throws IOException {
        StoredMatch stored = sampleOfVersion(version);
        StoredMatch again = MatchMapper.encode(stored.clientId(), stored.formToken(), MatchMapper.decode(stored),
                Progress.NOTHING);

        assertKept(stored.json(), again.json());
        for (int i = 0; i < stored.inningses().size(); i++) {
            StoredInnings before = stored.inningses().get(i);
            StoredInnings after = again.inningses().get(i);
            assertKept(before.json(), after.json());
            for (int over = 0; over < before.overs().size(); over++) {
                assertKept(before.overs().get(over).json(), after.overs().get(over).json());
            }
        }
    }

    private static void assertKept(String before, String after) {
        JsonMapper json = JsonMapper.builder().build();
        assertKept(json.readTree(before), json.readTree(after), "");
    }

    private static void assertKept(JsonNode before, JsonNode after, String path) {
        if (before.isObject()) {
            for (String name : before.propertyNames()) {
                assertTrue(after.has(name), path + "/" + name + " was dropped");
                assertKept(before.get(name), after.get(name), path + "/" + name);
            }
        } else if (before.isArray()) {
            assertEquals(before.size(), after.size(), path);
            for (int i = 0; i < before.size(); i++) {
                assertKept(before.get(i), after.get(i), path + "/" + i);
            }
        } else {
            assertEquals(before, after, path);
        }
    }

    private static StoredMatch sampleOfVersion(int version) throws IOException {
        try (InputStream in = MatchMapperTest.class.getResourceAsStream(
                "/persistence/match-format-v" + version + ".json")) {
            return JsonMapper.builder().build().readValue(Objects.requireNonNull(in), StoredMatch.class);
        }
    }

    /**
     * A match's earlier rows aren't written again when its own row is, so a match begun in an older format can have
     * a current row over older ones. Only the current format is read, so that's refused like any damaged match.
     */
    @Test
    void anOlderInningsRowUnderACurrentMatchRowIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        StoredInnings first = stored.inningses().getFirst();
        List<StoredInnings> inningses = new ArrayList<>(stored.inningses());
        inningses.set(0, new StoredInnings(0, first.json().replace(",\"unfit\":[]", ""), first.overs()));

        assertThrows(JacksonException.class, () -> MatchMapper.decode(with(stored, inningses)));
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
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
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
    void theNewBallsASideTookForItselfRoundTrip() {
        Innings own = InningsFixtures.innings(them, you, MatchType.TEST).overs(90).inProgress().build()
                .chooseNewBalls();
        own.takeNewBall();
        Innings ruled = InningsFixtures.innings(you, them, MatchType.TEST).overs(3).inProgress().build();

        assertEquals(own.getNewBallCalls(), roundTrip(match(MatchType.TEST, own)).getLatestInnings()
                .getNewBallCalls());
        assertNull(roundTrip(match(MatchType.TEST, ruled)).getLatestInnings().getNewBallCalls());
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
    void whatABowlerBowledAndWhetherItWasPickedAreSaved() {
        for (Variation variation : List.of(new Variation(Variation.Kind.GOOGLY, false),
                new Variation(Variation.Kind.CUTTER, true))) {
            Innings loaded = roundTrip(match(MatchType.TEST, oneBall(variation))).getLatestInnings();

            assertEquals(variation, loaded.getPartOver().balls().getFirst().trajectory().variation());
        }
    }

    /**
     * A match saved before bowlers had variations, whose balls landed somewhere, as the oldest samples' didn't.
     */
    @Test
    void aBallSavedBeforeVariationsIsAStockBall() {
        Match match = match(MatchType.TEST, oneBall(Variation.STOCK));
        StoredMatch now = MatchMapper.encode("alice", null, match, Progress.NOTHING);
        StoredInnings row = now.inningses().getFirst();
        String before = row.json().replace(",\"variation\":null", "");
        assertNotEquals(row.json(), before);

        Match loaded = MatchMapper.decode(new StoredMatch(now.clientId(), now.matchId(), now.formToken(),
                MatchMapper.WITHOUT_VARIATIONS, now.json(),
                List.of(new StoredInnings(row.index(), before, row.overs()))));

        assertEquals(match.getLatestInnings().getPartOver().balls().getFirst().trajectory(),
                loaded.getLatestInnings().getPartOver().balls().getFirst().trajectory());
    }

    private Innings oneBall(Variation variation) {
        PitchSpot spot = new PitchSpot(6.5, -12);
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                new BallResult(0, false, striker, null).withNonStriker(nonStriker).withTrajectory(new Trajectory(
                        Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE, variation))), striker, nonStriker));
        return innings;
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
    void theWeatherIsSaved() {
        Match test = new Match(7, ImmutableList.of(), you, them, MatchType.TEST, null,
                new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR, Weather.Sky.CLEAR,
                        Weather.Sky.CLOUDY, Weather.Sky.OVERCAST), false));
        roundTrip(test);

        roundTrip(new Match(8, ImmutableList.of(), you, them, MatchType.TWENTY_OVER, null,
                new MatchWeather(List.of(Weather.Sky.CLEAR), true)));
        Match september = new Match(9, ImmutableList.of(), you, them, MatchType.FOUR_DAY, null,
                new MatchWeather(List.of(Weather.Sky.OVERCAST), false, List.of(), 2));
        assertEquals(2, roundTrip(september).weather().badLight());
    }

    /**
     * Matches saved before the weather said how much bad light to expect are still read, as expecting the usual. Don't
     * edit the sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeBadLightWasForecastExpectsTheUsual() throws IOException {
        assertEquals(1, MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_BAD_LIGHT)).weather().badLight());
        assertEquals(1.5, MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_RARE_LAWS)).weather().badLight());
    }

    @Test
    void aMatchSavedBeforeBadLightWasForecastKeepsWhatHappensToItsTie() {
        TieBreak cupTie = new TieBreak(TieBreak.Rule.MUST_BE_SETTLED, null);
        TieBreak superOver = new TieBreak(TieBreak.Rule.STANDS, new SuperOver(3, 1, them.id(), List.of(
                new SuperOver.Side(you.id(), List.of(), Set.of(), Set.of(), Set.of()),
                new SuperOver.Side(them.id(), List.of(), Set.of(), Set.of(), Set.of()))));

        assertEquals(cupTie, savedBeforeBadLight(MatchType.TWENTY_OVER, cupTie).tieBreak());
        assertEquals(superOver, savedBeforeBadLight(MatchType.SUPER_OVER, superOver).tieBreak());
    }

    private Match savedBeforeBadLight(MatchType type, TieBreak tieBreak) {
        StoredMatch now = MatchMapper.encode("alice", null, new Match(15, ImmutableList.of(), you, them, type, null,
                new MatchWeather(List.of(Weather.Sky.CLEAR), true)).withTieBreak(tieBreak), Progress.NOTHING);
        String before = now.json().replace(",\"badLight\":1.0", "");
        assertNotEquals(now.json(), before);

        Match loaded = MatchMapper.decode(new StoredMatch(now.clientId(), now.matchId(), now.formToken(),
                MatchMapper.WITHOUT_BAD_LIGHT, before, now.inningses()));

        assertEquals(new MatchWeather(List.of(Weather.Sky.CLEAR), true), loaded.weather());
        return loaded;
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
    void anyOtherFormatVersionIsRefused() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);

        for (int version : List.of(1, MatchMapper.WITHOUT_GROUND - 1, MatchMapper.FORMAT_VERSION + 1)) {
            StoredMatch other = new StoredMatch(stored.clientId(), stored.matchId(), stored.formToken(), version,
                    stored.json(), stored.inningses());
            assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(other), "version " + version);
        }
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
        StoredMatch stored = sampleOfVersion(MatchMapper.FORMAT_VERSION);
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
        StoredMatch json = changed("\\{", "{\"umpire\": \"Dickie\",");

        assertThrows(JacksonException.class, () -> MatchMapper.decode(json));
    }

    @Test
    void missingFieldIsRefused() throws IOException {
        StoredMatch json = changed("\"declared\"\\s*:\\s*true\\s*,", "");

        assertThrows(JacksonException.class, () -> MatchMapper.decode(json));
    }

    @Test
    void unknownPlayerIsRefused() throws IOException {
        StoredMatch json = changed("\"bowler\"\\s*:\\s*\"[^\"]+\"", "\"bowler\": \"Nobody\"");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> MatchMapper.decode(json));
        assertTrue(refused.getMessage().startsWith("Nobody isn't in the"), refused.getMessage());
    }

    @Test
    void unknownTeamIsRefused() throws IOException {
        StoredMatch json = changed("\"battingTeamId\"\\s*:\\s*\\d+", "\"battingTeamId\": 99");

        assertThrows(IllegalArgumentException.class, () -> MatchMapper.decode(json));
    }

    @Test
    void playerNamedTwiceInASideIsRefused() throws IOException {
        StoredMatch json = changed("\"name\"\\s*:\\s*\"You3\"", "\"name\": \"You4\"");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> MatchMapper.decode(json));
        assertEquals("You4 is in the You XI twice", refused.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"type", "playerTeam", "players", "batting", "balls", "bowler", "status", "aggression",
            "unfit"})
    void nullWhereAMatchNeedsAValueIsRefused(String field) throws IOException {
        JsonMapper json = JsonMapper.builder().build();
        StoredMatch damaged = changedRow(row -> {
            JsonNode tree = json.readTree(row);
            JsonNode parent = tree.findParent(field);
            if (parent == null) {
                return row;
            }
            ((ObjectNode) parent).putNull(field);
            return json.writeValueAsString(tree);
        });

        assertThrows(JacksonException.class, () -> MatchMapper.decode(damaged));
    }

    @Test
    void listedBatterWithoutAnAggressionIsRefused() throws IOException {
        StoredMatch json = changed("\"ATTACK\"", "null");

        assertThrows(JacksonException.class, () -> MatchMapper.decode(json));
    }

    @Test
    void sideBowlingToItselfIsRefused() throws IOException {
        // The first innings is the opposition's, bowled by the user's side
        StoredMatch json = changed("\"bowlingTeamId\"\\s*:\\s*1", "\"bowlingTeamId\": 2");

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> MatchMapper.decode(json));
        assertEquals("A team can't bowl to itself", refused.getMessage());
    }

    /**
     * @return the current sample with the first row the regex is found in changed, looking at the match's row, then
     * each innings' row followed by its overs
     */
    private static StoredMatch changed(String regex, String replacement) throws IOException {
        return changedRow(row -> row.replaceFirst(regex, replacement));
    }

    private static StoredMatch changedRow(UnaryOperator<String> change) throws IOException {
        StoredMatch sample = sampleOfVersion(MatchMapper.FORMAT_VERSION);
        String row = change.apply(sample.json());
        if (!row.equals(sample.json())) {
            return new StoredMatch(sample.clientId(), sample.matchId(), sample.formToken(), sample.formatVersion(),
                    row, sample.inningses());
        }
        List<StoredInnings> inningses = new ArrayList<>(sample.inningses());
        for (int i = 0; i < inningses.size(); i++) {
            StoredInnings innings = inningses.get(i);
            String changed = change.apply(innings.json());
            List<StoredOver> overs = new ArrayList<>(innings.overs());
            for (int o = 0; changed.equals(innings.json()) && o < overs.size(); o++) {
                String over = change.apply(overs.get(o).json());
                if (!over.equals(overs.get(o).json())) {
                    overs.set(o, new StoredOver(o, over));
                    inningses.set(i, new StoredInnings(i, innings.json(), overs));
                    return with(sample, inningses);
                }
            }
            if (!changed.equals(innings.json())) {
                inningses.set(i, new StoredInnings(i, changed, overs));
                return with(sample, inningses);
            }
        }
        return fail("Nothing in the sample was changed");
    }

    @Test
    void theKindOfShotIsSavedAndAnOlderSavesShotsAreOrthodox() {
        Shot ramp = new Shot(-140, 90, true, null, ShotKind.RAMP);
        Innings innings = new Innings(them, you, _ -> false, MatchType.TWENTY_OVER);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                new BallResult(4, false, striker, null).withNonStriker(nonStriker).withShot(ramp)),
                striker, nonStriker));
        assertEquals(ramp, roundTrip(match(MatchType.TWENTY_OVER, innings)).getLatestInnings().getPartOver().balls()
                .getFirst().shot());

        Match orthodox = match(MatchType.TWENTY_OVER, new Innings(them, you, _ -> false, MatchType.TWENTY_OVER));
        orthodox.getLatestInnings().setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                new BallResult(4, false, striker, null).withNonStriker(nonStriker)
                        .withShot(ramp.with(ShotKind.ORTHODOX))), striker, nonStriker));
        StoredMatch now = MatchMapper.encode("alice", null, orthodox, Progress.NOTHING);
        StoredInnings row = now.inningses().getFirst();
        String before = row.json().replace(",\"kind\":null", "");
        assertNotEquals(row.json(), before);
        assertEquals(ramp.with(ShotKind.ORTHODOX), MatchMapper.decode(new StoredMatch(now.clientId(), now.matchId(),
                now.formToken(), MatchMapper.WITHOUT_SHOT_KINDS, now.json(),
                List.of(new StoredInnings(row.index(), before, row.overs())))).getLatestInnings().getPartOver().balls()
                .getFirst().shot());
    }

    /**
     * Matches saved before the wind counted are still read, as ones played in a calm. Don't edit the sample to make this
     * pass.
     */
    @Test
    void aMatchSavedBeforeTheWindIsPlayedInACalm() throws IOException {
        assertEquals(List.of(), MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_WIND)).weather().winds());
        assertEquals(List.of(new Wind(14, 250)),
                MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION)).weather().winds());
    }

    @Test
    void theWindIsSaved() {
        Match windy = new Match(8, ImmutableList.of(), you, them, MatchType.FOUR_DAY, null,
                MatchWeather.NEUTRAL.withWinds(List.of(new Wind(12, 40), new Wind(9, 75))));
        assertEquals(windy.weather(), roundTrip(windy).weather());
    }

    /**
     * Matches saved before the umpires called anything rare are still read, as ones in which they didn't. Don't edit
     * the sample to make this pass.
     */
    @Test
    void aMatchSavedBeforeRareLawsHasNone() throws IOException {
        StoredMatch stored = sampleOfVersion(MatchMapper.WITHOUT_RARE_LAWS);
        Match match = MatchMapper.decode(stored);

        for (Innings innings : match.inningses()) {
            innings.getOvers().forEach(over -> over.ballResults().forEach(ball -> assertNull(ball.rareCall())));
            assertEquals(0, innings.getOpeningPenalties());
        }
        assertTrue(match.getLatestInnings().getPartOver().balls().stream().allMatch(ball -> ball.rareCall() == null));
        assertEquals(1, MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION)).inningses().stream()
                .flatMap(innings -> innings.getOvers().stream()).flatMap(over -> over.ballResults().stream())
                .filter(BallResult::ranShort).count());
    }

    @Test
    void anInningsOpenedWithPenaltyRunsAndAForfeitedOneAreSaved() {
        BallResult warned = new BallResult(0, false, you.players().getFirst(), null)
                .withRareCall(RareCall.BATTER_ON_PITCH);
        Innings first = new Innings(them, you, _ -> false, MatchType.TEST);
        first.addOver(new Over(them.players().getLast(), ImmutableList.of(warned), you.players().get(1),
                you.players().getFirst()));
        first.declare();
        Match match = new Match(15, ImmutableList.of(first), you, them, MatchType.TEST, null);
        Innings second = new Innings(you, them, _ -> false, MatchType.TEST).comingAfter(match);
        second.forfeit();

        Match saved = roundTrip(match.withInnings(second));

        assertTrue(saved.getLatestInnings().isForfeited());
        assertEquals(5, saved.getLatestInnings().getOpeningPenalties());
        assertEquals(5, saved.runsFor(them));
        assertEquals(0, saved.runsFor(you));
    }

    /**
     * Each older version is given only what it lacked, so a save keeps what its own version brought in.
     */
    @Test
    void aMatchSavedBeforeRareLawsKeepsWhatItsVersionHad() throws IOException {
        Variation slower = new Variation(Variation.Kind.SLOWER_BALL, true);
        for (int version : List.of(MatchMapper.WITHOUT_TIE_BREAK, MatchMapper.WITHOUT_BAD_LIGHT,
                MatchMapper.WITHOUT_RARE_LAWS)) {
            Match match = MatchMapper.decode(sampleOfVersion(version));
            BallResult ball = match.getLatestInnings().getPartOver().balls().getFirst();
            assertEquals(slower, ball.trajectory().variation(), () -> "variation in version " + version);
            assertNull(ball.rareCall());
        }
        assertEquals(1.5, MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_RARE_LAWS)).weather().badLight());
        assertEquals(MatchMapper.decode(sampleOfVersion(MatchMapper.FORMAT_VERSION)).tieBreak(),
                MatchMapper.decode(sampleOfVersion(MatchMapper.WITHOUT_BAD_LIGHT)).tieBreak());

        TieBreak cupTie = new TieBreak(TieBreak.Rule.MUST_BE_SETTLED, null);
        StoredMatch now = MatchMapper.encode("alice", null, new Match(15, ImmutableList.of(), you, them,
                MatchType.TWENTY_OVER, null).withTieBreak(cupTie), Progress.NOTHING);
        assertEquals(cupTie, MatchMapper.decode(new StoredMatch(now.clientId(), now.matchId(), now.formToken(),
                MatchMapper.WITHOUT_RARE_LAWS, now.json(), now.inningses())).tieBreak());
    }

    @Test
    void aRareCallOnAVariationIsSaved() {
        Variation googly = new Variation(Variation.Kind.GOOGLY, false);
        Innings innings = oneBall(googly);
        PartOver over = innings.getPartOver();
        BallResult ball = over.balls().getFirst().withShot(Shot.NOWHERE).withRareCall(RareCall.HELMET_STRUCK);
        innings.setPartOver(new PartOver(over.bowler(), ImmutableList.of(ball), over.striker(), over.nonStriker()));

        BallResult saved = roundTrip(match(MatchType.TEST, innings)).getLatestInnings().getPartOver().balls()
                .getFirst();

        assertEquals(ball, saved);
        assertEquals(googly, saved.trajectory().variation());
        assertEquals(RareCall.HELMET_STRUCK, saved.rareCall());
    }

    @Test
    void aRareCallOnAnUnorthodoxShotAtAVariationIsSaved() {
        for (BallResult call : List.of(
                new BallResult(0, false, you.players().getFirst(), null)
                        .withShot(Shot.NOWHERE.with(ShotKind.REVERSE_SWEEP)).withRareCall(RareCall.HELMET_STRUCK),
                new BallResult(2, false, you.players().getFirst(), null)
                        .withShot(new Shot(118, 70, false, null, ShotKind.SWITCH_HIT))
                        .withRareCall(RareCall.SHORT_RUN))) {
            Innings innings = oneBall(new Variation(Variation.Kind.GOOGLY, false));
            PartOver over = innings.getPartOver();
            BallResult ball = over.balls().getFirst().withShot(call.shot());
            BallResult all = call.withTrajectory(ball.trajectory()).withNonStriker(ball.nonStriker());
            innings.setPartOver(new PartOver(over.bowler(), ImmutableList.of(all), over.striker(), over.nonStriker()));

            assertEquals(all, roundTrip(match(MatchType.TEST, innings)).getLatestInnings().getPartOver().balls()
                    .getFirst());
        }
    }
}
