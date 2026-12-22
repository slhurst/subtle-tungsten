package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.Landing;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LandingPlayTest {

    private final List<Delivery> bowled = new ArrayList<>();
    private final InningsCalculator calculator = new InningsCalculator(new OverCalculator(d -> {
        bowled.add(d);
        return new BallResult(0, false, d.batter(), null);
    }));
    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name);
    }

    private Over bowl(InningsCalculator on) {
        on.calculateNextOver(innings, bowling.players().getLast(), TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        return innings.getOvers().getLast();
    }

    @Test
    void landingsAreNotModelledWithoutAPitch() {
        Over over = bowl(calculator);

        assertTrue(bowled.stream().allMatch(d -> d.landing() == Landing.NEUTRAL));
        assertTrue(over.ballResults().stream().allMatch(b -> b.trajectory() == null));
        assertTrue(bowled.stream().allMatch(d -> d.towards() == null), "no shot is aimed");
        assertTrue(over.ballResults().stream().allMatch(b -> b.shot() == null), "nor placed");
    }

    @Test
    void eachBallLandsOnTheLocalSurfaceAndKeepsItsTrajectory() {
        // A crack over the whole of the end the first over is bowled towards
        PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(
                new PitchFeature.Crack(End.B, new PitchArea(new PitchSpot(10, 0), 60, 1000))));
        PitchInPlay pitch = new PitchInPlay(surface, Footmarks.NONE, 1, 1, List.of());

        Over over = bowl(calculator.on(pitch));

        assertEquals(6, bowled.size());
        for (int i = 0; i < bowled.size(); i++) {
            Landing.Pitched landing = (Landing.Pitched) bowled.get(i).landing();
            assertEquals(over.ballResults().get(i).trajectory(), landing.trajectory());
            assertEquals(pitch.at(End.B, landing.trajectory().landed()), landing.surface());
            assertEquals(PitchAttributes.MIDWAY, bowled.get(i).pitch());
            // Every ball here is a dot, so it's either left or stopped in the zone it was aimed at
            Shot shot = over.ballResults().get(i).shot();
            Zone towards = bowled.get(i).towards();
            assertTrue(shot.nowhere() || Zone.at(shot.angle()) == towards, shot + " " + towards);
        }
    }

    @Test
    void aBatterWhoStaysOnStrikeIsSetUpOnce() {
        bowl(calculator.on(new PitchInPlay(PitchSurface.NEUTRAL, Footmarks.NONE, 0, 1, List.of())));

        List<SetUp.Kind> kinds = bowled.stream().map(d -> d.setUp().kind()).toList();
        assertEquals(List.of(SetUp.Kind.NONE, SetUp.Kind.NONE), kinds.subList(0, SetUps.SET_UP_BALLS));
        SetUp sprung = bowled.get(SetUps.SET_UP_BALLS).setUp();
        assertNotEquals(SetUp.Kind.NONE, sprung.kind());
        // The batter has faced the balls that set them up, and reads it as a mind that has seen them would
        assertEquals(SetUpReader.read(sprung.kind(), batting.players().getFirst().battingAttributes(),
                SetUps.SET_UP_BALLS, bowled.get(SetUps.SET_UP_BALLS).bowler().bowlingAttributes()), sprung);
        assertTrue(kinds.subList(SetUps.SET_UP_BALLS + 1, kinds.size()).stream().allMatch(k -> k == SetUp.Kind.NONE));
    }

    @Test
    void ballsBowledToTheOtherBatterOrNeverLandedSetNothingUp() {
        Trajectory landed = new Trajectory(Angle.OVER_THE_WICKET, new PitchSpot(7, 0), new PitchSpot(7, 0), 0, 0,
                Bounce.TRUE);
        var striker = batting.players().get(0);
        var other = batting.players().get(1);
        BallResult toStriker = new BallResult(0, false, striker, null).withTrajectory(landed);

        assertEquals(List.of(landed.target(), landed.target()),
                OverCalculator.aimedAt(List.of(new BallResult(0, false, other, null).withTrajectory(landed),
                        toStriker, toStriker), striker));
        assertEquals(List.of(), OverCalculator.aimedAt(List.of(toStriker, new BallResult(0, false, striker, null)),
                striker));
        assertEquals(List.of(), OverCalculator.aimedAt(List.of(), striker));
        // A new batter in after a wicket starts a run of their own
        BallResult out = new BallResult(0, true, striker, WicketType.BOWLED).withTrajectory(landed);
        BallResult toNewBatter = new BallResult(0, false, other, null).withTrajectory(landed);
        assertEquals(List.of(landed.target()), OverCalculator.aimedAt(List.of(toStriker, out, toNewBatter), other));
    }

    @Test
    void cracksAreOnlySeenOnceOpenAndAtTheirOwnEnd() {
        PitchArea area = new PitchArea(new PitchSpot(6, 0), 1, 10);
        PitchSurface surface = new PitchSurface(PitchType.BALANCED,
                List.of(new PitchFeature.Crack(End.A, area), new PitchFeature.LowPatch(End.A, area)));

        assertTrue(new PitchInPlay(surface, Footmarks.NONE, 0, 1, List.of()).cracksAt(End.A).isEmpty());
        PitchInPlay worn = new PitchInPlay(surface, Footmarks.NONE, 0.5, 1, List.of());
        assertEquals(List.of(area), worn.cracksAt(End.A));
        assertTrue(worn.cracksAt(End.B).isEmpty());
    }

    @Test
    void footmarksAreRebuiltAtTheEndsTheBallsWereBowledFrom() {
        bowl(calculator.on(new PitchInPlay(PitchSurface.NEUTRAL, Footmarks.NONE, 0, 1, List.of())));
        Match match = new Match(1, ImmutableList.of(innings), batting, bowling, MatchType.TEST);

        PitchInPlay pitch = PitchInPlay.of(match);

        assertFalse(pitch.roughAt(End.A).isEmpty());
        assertTrue(pitch.roughAt(End.B).isEmpty());
    }

    @Test
    void ballsWithoutATrajectoryLeaveNoFootmarks() {
        bowl(calculator);
        Match match = new Match(1, ImmutableList.of(innings), batting, bowling, MatchType.TEST);

        assertTrue(PitchInPlay.of(match).roughAt(End.A).isEmpty());
    }

    @Test
    void everyInningsStartsFromTheSameEnd() {
        InningsCalculator landing = calculator.on(new PitchInPlay(PitchSurface.NEUTRAL, Footmarks.NONE, 0, 1, List.of()));
        bowl(landing);
        Innings second = new Innings(batting, bowling, _ -> false, MatchType.TEST);
        landing.calculateNextOver(second, batting.players().getLast(), TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        Match match = new Match(1, ImmutableList.of(innings, second), batting, bowling, MatchType.TEST);

        PitchInPlay pitch = PitchInPlay.of(match);

        assertFalse(pitch.roughAt(End.A).isEmpty());
        assertTrue(pitch.roughAt(End.B).isEmpty());
    }

    /** A patch over the whole of the end the first over is bowled towards. */
    private static final PitchFeature LOW_EVERYWHERE =
            new PitchFeature.LowPatch(End.B, new PitchArea(new PitchSpot(10, 0), 60, 1000));

    @Test
    void aPatchIsLearntFromBallsThatKeptLowOnIt() {
        PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(LOW_EVERYWHERE,
                new PitchFeature.HighSpot(End.A, LOW_EVERYWHERE.area())));
        Match match = new Match(1, ImmutableList.of(innings), batting, bowling, MatchType.TEST, null,
                MatchWeather.NEUTRAL, surface);
        assertTrue(match.learntPatches().isEmpty());
        InningsCalculator low = new InningsCalculator(new OverCalculator(
                d -> new BallResult(0, false, d.batter(), null), Fielding.unseeded(), Umpiring.perfect(),
                (_, plan, _) -> new Trajectory(plan.angle(), plan.target(), plan.target(), 0, 0, Bounce.KEPT_LOW)));

        bowl(low.on(PitchInPlay.of(match)));

        assertEquals(List.of(LOW_EVERYWHERE), match.learntPatches());
        assertEquals(List.of(LOW_EVERYWHERE), MatchStage.of(match).patches());
        assertEquals(List.of(LOW_EVERYWHERE.area()), PitchInPlay.of(match).patchesAt(End.B));
        assertTrue(PitchInPlay.of(match).patchesAt(End.A).isEmpty());
    }

    @Test
    void homeBowlersKnowTheGroundsHiddenPatchesFromTheStart() {
        PitchArea crack = new PitchArea(new PitchSpot(6, 0), 1, 10);
        PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(LOW_EVERYWHERE,
                new PitchFeature.Crack(End.B, crack)));
        List<List<PitchArea>> known = new ArrayList<>();
        InningsCalculator recording = new InningsCalculator(new OverCalculator(
                d -> new BallResult(0, false, d.batter(), null), Fielding.unseeded(), Umpiring.perfect(),
                (situation, plan, _) -> {
                    known.add(situation.patches());
                    return new Trajectory(plan.angle(), plan.target(), plan.target(), 0, 0, Bounce.TRUE);
                })).on(new PitchInPlay(surface, Footmarks.NONE, 0, 1, List.of()));
        MatchGround bowlersGround = new MatchGround("Bowl's ground", Boundary.REFERENCE, OptionalLong.of(bowling.id()));

        bowl(recording.at(bowlersGround));
        assertEquals(6, known.size());
        assertTrue(known.stream().allMatch(List.of(LOW_EVERYWHERE.area())::equals), known.toString());

        known.clear();
        Innings visitorsBowling = new Innings(batting, bowling, _ -> false, MatchType.TEST);
        recording.at(bowlersGround).calculateNextOver(visitorsBowling, batting.players().getLast(),
                TestCaptains.COMPUTER, PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL);
        // Its first over too, so it's bowled towards the patch's end
        recording.at(MatchGround.NEUTRAL).calculateNextOver(new Innings(bowling, batting, _ -> false, MatchType.TEST),
                bowling.players().getLast(), TestCaptains.COMPUTER, PitchAttributes.MIDWAY, Workload.NONE,
                Weather.NEUTRAL);
        assertEquals(12, known.size());
        assertTrue(known.stream().allMatch(List::isEmpty), "visitors and a neutral ground find them out as before");
    }

    @Test
    void aPatchBiasesTheBounceWhetherOrNotItIsKnown() {
        PitchInPlay pitch = new PitchInPlay(new PitchSurface(PitchType.BALANCED, List.of(LOW_EVERYWHERE)),
                Footmarks.NONE, 0, 1, List.of());

        assertEquals(Bounce.KEPT_LOW, pitch.bounceBiasAt(End.B, new PitchSpot(6, 0)));
        assertEquals(Bounce.TRUE, pitch.bounceBiasAt(End.A, new PitchSpot(6, 0)));
    }
}
