package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchAction;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchStateController;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MomentScriptsTest extends MatchFixture {

    /** Where the striker's stumps and popping crease are, in a script's metres. */
    private static final double STUMPS_Z = 10.06;
    private static final double CREASE_Z = STUMPS_Z - 1.22;
    private static final double MILLIMETRE = 0.0011;

    private final Player first = you.players().get(0);
    private final Player second = you.players().get(1);
    private final Player bowler = them.players().get(10);

    private static Trajectory channel() {
        PitchSpot landed = PitchSpot.forBatter(7, 20, BattingHand.RIGHT);
        return new Trajectory(Angle.OVER_THE_WICKET, landed, landed, 6, -3, Bounce.TRUE);
    }

    private BallResult dot() {
        return new BallResult(0, false, first, null).withNonStriker(second);
    }

    private BallResult four() {
        return new BallResult(4, false, first, null).withNonStriker(second);
    }

    private BallResult six() {
        return new BallResult(6, false, first, null).withNonStriker(second).withTrajectory(channel())
                .withShot(new Shot(-20, 118, true, null));
    }

    private BallResult bowled() {
        return new BallResult(0, true, first, WicketType.BOWLED).withNonStriker(second).withTrajectory(channel())
                .withShot(Shot.NOWHERE);
    }

    /** The balls as the page would be sent them, of an over in a T20 that isn't on the line. */
    private List<MatchState.Ball> replayed(BallResult... balls) {
        Innings innings = new Innings(them, you, overs -> false, MatchType.TWENTY_OVER);
        innings.setPartOver(new PartOver(bowler, ImmutableList.copyOf(balls), first, second));
        return InningsView.replayBalls(new Match(1, ImmutableList.of(innings), you, them, MatchType.TWENTY_OVER));
    }

    private static Keyframe ballAt(MomentScript script, CueKind kind) {
        int t = script.cues().stream().filter(c -> c.kind() == kind).findFirst().orElseThrow().t();
        return script.tracks().stream().filter(track -> track.actor().equals("ball")).findFirst().orElseThrow()
                .keyframes().stream().filter(k -> k.t() == t).findFirst().orElseThrow();
    }

    @Test
    void aMomentThatCanBePlayedCarriesItsScript() {
        List<MatchState.Ball> balls = replayed(dot(), six(), bowled());
        assertNull(balls.get(0).moment(), "a dot ball is no moment");
        assertEquals("SIX", balls.get(1).moment().kind());
        assertNotNull(balls.get(1).moment().script());
        assertEquals("WICKET", balls.get(2).moment().kind());
        assertNotNull(balls.get(2).moment().script());
        assertEquals(MomentBall.DEFAULT_BOUNDARY_M, balls.get(2).moment().script().ground().boundaryM());
    }

    @Test
    void aWomensMatchIsScriptedWithWomenAndTheirBall() {
        Innings innings = new Innings(them, you, overs -> false, MatchType.TWENTY_OVER);
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(bowled()), first, second));
        Match womens = new Match(1, ImmutableList.of(innings), you, them, MatchType.TWENTY_OVER)
                .withCategory(Category.WOMEN);

        MomentScript.MomentCast cast = InningsView.replayBalls(womens).getFirst().moment().script().cast();
        assertEquals(Category.WOMEN, cast.category());
        assertEquals(MomentScript.MomentCast.WOMENS_BALL_RADIUS_M, cast.ballRadiusM());
    }

    @Test
    void aMomentThatCannotBeScriptedKeepsTheFlourish() {
        // Obstructing the field isn't about the ball, so there's nothing to show of it
        MatchState.Ball obstructed = replayed(dot(),
                new BallResult(0, true, first, WicketType.OBSTRUCTING_THE_FIELD).withNonStriker(second)).getLast();
        assertEquals("WICKET", obstructed.moment().kind());
        assertNull(obstructed.moment().script());
    }

    @Test
    void aRunOutIsScriptedWithItsThrow() {
        MatchState.Ball runOut = replayed(dot(), BallResult.runOut(1, first, true).withNonStriker(second)
                .withFielder(them.players().get(3))).getLast();
        assertEquals("WICKET", runOut.moment().kind());
        assertTrue(runOut.moment().script().cues().stream().anyMatch(cue -> cue.kind() == CueKind.THROW));
    }

    @Test
    void aFourNoSettingWouldShowIsNotScripted() {
        MatchState.Ball four = replayed(four()).getFirst();
        assertEquals("FOUR", four.moment().kind());
        assertTrue(four.moment().weight() < MomentThreshold.EVERY_WICKET_AND_SIX.weight());
        assertNull(four.moment().script());
    }

    @Test
    void aBallSavedWithoutItsPathIsStillScripted() {
        MatchState.Ball wicket = replayed(new BallResult(0, true, first, WicketType.BOWLED).withNonStriker(second))
                .getFirst();
        assertNull(wicket.landing(), "nothing says where it pitched");
        assertNotNull(wicket.moment().script(), "so the script makes it up, as the shot is made up");
    }

    @Test
    void theScriptShowsTheBallThePageWasTold() {
        List<MatchState.Ball> balls = replayed(dot(), six(), bowled());
        for (MatchState.Ball ball : balls.subList(1, 3)) {
            MomentScript script = ball.moment().script();
            Keyframe pitched = ballAt(script, CueKind.PITCH);
            assertEquals(STUMPS_Z - ball.landing().fromStumpsM(), pitched.z(), MILLIMETRE);
            // A landing's line is positive towards the bowler's right, which is -x
            assertEquals(-ball.landing().lineCm() / 100, pitched.x(), MILLIMETRE);
            assertEquals(ball.landing().end(), script.end());
        }
        MatchState.Ball six = balls.get(1);
        Keyframe rope = ballAt(six.moment().script(), CueKind.ROPE);
        double bearing = (Math.toDegrees(Math.atan2(rope.x(), CREASE_Z - rope.z())) + 360) % 360;
        assertEquals(six.shot().bearing(), bearing, 1, "it clears the rope where the ground picture draws it");
    }

    @Test
    void theSameBallIsScriptedTheSameWayEveryTime() {
        assertEquals(replayed(dot(), six(), bowled()), replayed(dot(), six(), bowled()));
        // The delivery's number is part of what a script is made up from
        assertTrue(replayed(bowled()).getFirst().moment().script().seed()
                != replayed(dot(), bowled()).getLast().moment().script().seed());
    }

    @Test
    void theScriptIsWrittenAsTheContractDescribesIt() {
        JsonMapper mapper = JsonMapper.builder().build();
        Innings innings = new Innings(them, you, overs -> false, MatchType.TWENTY_OVER);
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(dot(), bowled()), null, second));
        MatchState state = InningsView.of(new Match(1, ImmutableList.of(innings), you, them, MatchType.TWENTY_OVER),
                new RulebookCaptain()).toMatchState();
        JsonNode balls = mapper.readTree(mapper.writeValueAsString(state)).get("balls");

        assertTrue(balls.get(0).get("moment").isNull());
        JsonNode moment = balls.get(1).get("moment");
        assertEquals(List.of("kind", "weight", "script", "scoreline", "chance"), List.copyOf(moment.propertyNames()));
        assertTrue(moment.get("chance").isNull());
        assertEquals("You 0/0 (0.1 ov)", moment.get("scoreline").get("before").asString());
        assertEquals("You 0/1 (0.2 ov)", moment.get("scoreline").get("after").asString());
        JsonNode script = moment.get("script");
        assertEquals(List.of("seed", "durationMs", "end", "ground", "cast", "tracks", "cues", "shots", "tracking"),
                List.copyOf(script.propertyNames()));
        // A script says where its rope is and no more of its ground: the rest comes once, in the reply's setting
        assertEquals(List.of("boundaryM", "stands", "floodlights", "crowd", "sky", "light", "boards", "boundary"),
                List.copyOf(script.get("ground").propertyNames()));
        assertTrue(script.get("ground").get("stands").isNull());
        assertEquals(List.of("strikerLeftHanded", "bowlerLeftArm", "bowlerPace", "batting", "fielding", "category",
                "ballRadiusM", "bowlerAction", "looks"), List.copyOf(script.get("cast").propertyNames()));
        assertEquals("MEN", script.get("cast").get("category").asString());
        assertTrue(script.get("cast").get("batting").isNull());
        JsonNode track = script.get("tracks").get(0);
        assertEquals("ball", track.get("actor").asString());
        assertEquals(List.of("t", "x", "y", "z"), List.copyOf(track.get("keyframes").get(0).propertyNames()));
        assertEquals(List.of("t", "kind", "actor", "detail"), List.copyOf(script.get("cues").get(0).propertyNames()));
        assertEquals(List.of("kind", "fromMs", "toMs", "rate", "replay"),
                List.copyOf(script.get("shots").get(0).propertyNames()));

        assertEquals(state.balls().get(1).moment(), mapper.treeToValue(moment, MatchState.Moment.class),
                "and nothing is lost on the way");
        JsonNode unscripted = mapper.valueToTree(replayed(four()).getFirst());
        assertTrue(unscripted.get("moment").get("script").isNull());
    }

    @Test
    void onlyUnseenMomentsTheSettingLetsThroughKeepTheirScripts() {
        List<MatchState.Ball> balls = replayed(six(), dot(), bowled(), six());
        assertEquals(List.of(true, false, true, true), scripted(balls));
        assertEquals(balls, MomentScripts.wanted(balls, 0, MomentThreshold.EVERY_WICKET_AND_SIX));
        assertEquals(balls, MomentScripts.wanted(balls, -3, MomentThreshold.EVERY_WICKET_AND_SIX),
                "a page further behind than this over has seen none of it");

        assertEquals(List.of(false, false, true, true),
                scripted(MomentScripts.wanted(balls, 2, MomentThreshold.EVERY_WICKET_AND_SIX)));
        assertEquals(List.of(false, false, false, false),
                scripted(MomentScripts.wanted(balls, 9, MomentThreshold.EVERY_WICKET_AND_SIX)));
        List<MatchState.Ball> off = MomentScripts.wanted(balls, 0, MomentThreshold.OFF);
        assertEquals(List.of(false, false, false, false), scripted(off));
        assertEquals(List.of("SIX", "WICKET", "SIX"), off.stream().map(MatchState.Ball::moment)
                .filter(Objects::nonNull).map(MatchState.Moment::kind).toList(), "which still get their flourish");
        // In the first innings of a T20 that isn't on the line, neither weighs enough to be a big moment
        assertEquals(List.of(false, false, false, false),
                scripted(MomentScripts.wanted(balls, 0, MomentThreshold.BIG_MOMENTS)));
    }

    private static List<Boolean> scripted(List<MatchState.Ball> balls) {
        return balls.stream().map(b -> b.moment() != null && b.moment().script() != null).toList();
    }

    /** A T20 the user is batting in, where the second ball of each over bowls the striker and the rest are sixes. */
    private long wicketsAndSixes() {
        int[] bowledSoFar = {0};
        ballCalculator = d -> bowledSoFar[0]++ % 6 == 1 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                : new BallResult(6, false, d.batter(), null);
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, you.id(), them.id());
        return id;
    }

    private static List<MatchState.Ball> balls(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply).view().balls();
    }

    @Test
    void aReplyOnlyCarriesTheScriptsThePageWillPlay() {
        long id = wicketsAndSixes();
        Position start = at(id);
        List<MatchState.Ball> stopped = balls(service.handle(client, id, start, new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX));
        assertEquals(List.of(true, true), scripted(stopped), "a six, then the wicket that stops the over");

        Position afterWicket = at(id);
        List<MatchState.Ball> rest = balls(service.handle(client, id, afterWicket,
                new MatchCommand.NextBatter("You3", null), MomentThreshold.EVERY_WICKET_AND_SIX));
        assertEquals(List.of(false, false, true, true, true, true), scripted(rest),
                "the page has been sent the first two already");

        Position afterOver = at(id);
        assertEquals(List.of(false, false, false, false, false, false), scripted(balls(service.handle(client, id,
                afterOver, new MatchCommand.State(), MomentThreshold.EVERY_WICKET_AND_SIX))), "nothing is new");
        assertEquals(List.of(false, false, true, true, true, true), scripted(balls(service.handle(client, id,
                afterWicket, new MatchCommand.State(), MomentThreshold.EVERY_WICKET_AND_SIX))),
                "a page that missed the reply catches up");
        assertEquals(List.of(true, true, true, true, true, true), scripted(balls(service.handle(client, id, null,
                new MatchCommand.State(), MomentThreshold.EVERY_WICKET_AND_SIX))), "a page that doesn't say gets all");
        assertEquals(List.of(false, false, false, false, false, false), scripted(balls(service.handle(client, id,
                null, new MatchCommand.State(), MomentThreshold.OFF))));
        assertEquals(scripted(balls(service.handle(client, id, null, new MatchCommand.State(),
                        MomentThreshold.DEFAULT))),
                scripted(balls(service.handle(client, id, null, new MatchCommand.State()))),
                "a caller that doesn't say gets the default");
    }

    @Test
    void theOverThatEndsAnInningsCarriesItsScripts() {
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, them.id(), you.id());
        MatchService.Reply reply = null;
        for (int over = 0; over < 2; over++) {
            reply = service.handle(client, id, at(id), new MatchCommand.Bowl("You" + (10 + over)),
                    MomentThreshold.EVERY_WICKET_AND_SIX);
        }
        List<MatchState.Ball> last = assertInstanceOf(MatchService.Reply.InningsComplete.class, reply).balls();
        assertEquals(List.of(true, true, true, true), scripted(last), "all out in ten balls");
    }

    @Test
    void thePageSaysWhichMomentsItPlaysInAHeader() {
        long id = wicketsAndSixes();
        MatchStateController controller = new MatchStateController(service);
        MatchAction action = new MatchAction();
        action.matchId = id;
        action.position = at(id);
        assertEquals(List.of(true, true), scripted(controller.nextOver(action, headers("EVERY_WICKET_AND_SIX")).balls()));

        action.position = null;
        assertEquals(List.of(false, false), scripted(controller.state(action, headers("OFF")).balls()));
        assertEquals(List.of(true, true), scripted(controller.state(action, headers("EVERY_WICKET_AND_SIX")).balls()));
        // A wicket in the first over of a T20 isn't a big moment
        assertEquals(List.of(false, false), scripted(controller.state(action, headers(null)).balls()),
                "a page that doesn't say gets the default");
        assertEquals(List.of(false, false), scripted(controller.state(action, headers("everything")).balls()),
                "as does one that says something else");
    }

    private SimpMessageHeaderAccessor headers(String moments) {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
        headers.setSessionAttributes(new HashMap<>(Map.of(ClientSession.CLIENT_ID_ATTRIBUTE, client)));
        if (moments != null) {
            headers.setNativeHeader("moments", moments);
        }
        return headers;
    }
}
