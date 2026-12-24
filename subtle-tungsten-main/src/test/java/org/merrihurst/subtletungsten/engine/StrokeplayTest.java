package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.ShotZones;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class StrokeplayTest {

    private static final Team TEAM = team();
    private static final Player BOWLER = TEAM.players().getFirst();
    private static final Player KEEPER = TEAM.wicketkeeper();
    private static final Player BATTER = Players.named("Batter").batting(50, BattingHand.RIGHT).bowling(5).build();
    /** Cover and mid-off in the ring, and long off and long on back */
    private static final Field FIELD = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY,
            Position.COVER, Position.MID_OFF, Position.MIDWICKET, Position.LONG_OFF, Position.LONG_ON,
            Position.LONG_LEG);
    private static final FieldPlacement PLACEMENT = FieldPlacement.of(FIELD, TEAM, BOWLER);

    private static Team team() {
        return Teams.numbered("fielders", 1, "Player ", (i, b) -> b.keeper(i == 2));
    }

    private static List<Shot> placed(BallResult ball, Zone towards) {
        SplittableRandom random = new SplittableRandom(5);
        Supplier<Shot> shot = () -> Strokeplay.place(random, ball, towards, PLACEMENT, BOWLER, KEEPER);
        return Stream.generate(shot).limit(500).toList();
    }

    private static BallResult scoring(int runs) {
        return new BallResult(runs, false, BATTER, null);
    }

    @Test
    void shotsAreAimedWhereTheLineAndLengthSendThem() {
        Strokeplay strokeplay = Strokeplay.seeded(new SplittableRandom(3));
        Player bowler = Players.named("Quick").batting(10).bowling(70).build();
        // Short and wide outside off is cut, never hit straight or to leg
        PitchSpot spot = PitchSpot.forBatter(11, 60, BattingHand.RIGHT);
        Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE);
        Map<Zone, Integer> counts = new EnumMap<>(Zone.class);
        for (int i = 0; i < 2_000; i++) {
            counts.merge(strokeplay.aim(trajectory, BATTER, bowler, FIELD, FieldReading.NONE), 1, Integer::sum);
        }
        int offSide = counts.getOrDefault(Zone.POINT, 0) + counts.getOrDefault(Zone.BACKWARD_POINT, 0)
                + counts.getOrDefault(Zone.COVER, 0);
        int legSide = counts.getOrDefault(Zone.MIDWICKET, 0) + counts.getOrDefault(Zone.SQUARE_LEG, 0)
                + counts.getOrDefault(Zone.MID_ON, 0);
        assertTrue(offSide > 5 * legSide, counts.toString());
    }

    @Test
    void aBatterWorkingTheSinglesAimsAtTheGapsInTheRing() {
        int[] weights = ShotZones.shots(null, BattingHand.RIGHT, 80);
        int[] aimed = Strokeplay.gaps(weights, FIELD, FieldReading.WORK_SINGLES);
        for (Zone zone : Zone.values()) {
            boolean ring = FIELD.count(p -> p.zone() == zone && p.depth() == Depth.RING) > 0;
            assertEquals(weights[zone.ordinal()] * (ring ? 1 : Strokeplay.GAP_PULL), aimed[zone.ordinal()],
                    zone.name());
        }
    }

    @Test
    void aBatterHittingOverTheTopAimsAtTheGapsOnTheRope() {
        int[] weights = ShotZones.shots(null, BattingHand.RIGHT, 80);
        int[] aimed = Strokeplay.gaps(weights, FIELD, FieldReading.TAKE_ON);
        for (Zone zone : Zone.values()) {
            boolean deep = FIELD.count(p -> p.zone() == zone && p.depth() == Depth.DEEP) > 0;
            assertEquals(weights[zone.ordinal()] * (deep ? 1 : Strokeplay.GAP_PULL), aimed[zone.ordinal()],
                    zone.name());
        }
    }

    @Test
    void aBatterPlayingIntoTheOpenSideAimsAtItsZones() {
        int[] weights = ShotZones.shots(null, BattingHand.RIGHT, 80);
        int[] offSide = Strokeplay.gaps(weights, FIELD, FieldReading.INTO_THE_OFF_SIDE);
        int[] legSide = Strokeplay.gaps(weights, FIELD, FieldReading.INTO_THE_LEG_SIDE);
        for (Zone zone : Zone.values()) {
            int usual = weights[zone.ordinal()];
            assertEquals(zone.from() > 0 ? usual * Strokeplay.GAP_PULL : usual, offSide[zone.ordinal()], zone.name());
            assertEquals(zone.to() < 0 ? usual * Strokeplay.GAP_PULL : usual, legSide[zone.ordinal()], zone.name());
        }
        assertEquals(weights[Zone.STRAIGHT.ordinal()], offSide[Zone.STRAIGHT.ordinal()], "straight is neither side");
    }

    @Test
    void aZoneNoShotGoesToStaysEmptyHoweverOpen() {
        int[] weights = new int[Zone.values().length];
        weights[Zone.COVER.ordinal()] = 5;
        for (FieldReading reading : FieldReading.values()) {
            int[] aimed = Strokeplay.gaps(weights, FIELD, reading);
            for (Zone zone : Zone.values()) {
                if (zone != Zone.COVER) {
                    assertEquals(0, aimed[zone.ordinal()], reading + " " + zone);
                }
            }
        }
    }

    @Test
    void otherReadingsAimWhereTheLineAndLengthSend() {
        int[] weights = ShotZones.shots(null, BattingHand.RIGHT, 80);
        assertSame(weights, Strokeplay.gaps(weights, FIELD, FieldReading.NONE));
        assertSame(weights, Strokeplay.gaps(weights, FIELD, FieldReading.SOFT_HANDS));
        assertSame(weights, Strokeplay.gaps(weights, FIELD, FieldReading.HOOK));
        assertSame(weights, Strokeplay.gaps(weights, FIELD, FieldReading.DUCK));
    }

    @Test
    void everyLandingSendsShotsSomewhere() {
        SplittableRandom random = new SplittableRandom(1);
        for (BattingHand hand : BattingHand.values()) {
            for (double fromStumpsM = -1; fromStumpsM <= 16; fromStumpsM += 0.5) {
                for (int offsideCm = -150; offsideCm <= 150; offsideCm += 10) {
                    PitchSpot spot = PitchSpot.forBatter(fromStumpsM, offsideCm, hand);
                    Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE);
                    for (int speed : new int[]{50, 70, 95}) {
                        int[] shots = ShotZones.shots(trajectory, hand, speed);
                        assertTrue(Arrays.stream(shots).allMatch(w -> w > 0), Arrays.toString(shots));
                        assertNotNull(Strokeplay.aim(random, shots));
                    }
                }
            }
        }
    }

    @Test
    void shotsWithNowhereToGoAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Strokeplay.aim(new SplittableRandom(1), new int[10]));
    }

    @Test
    void aReviewLeavesAnAppealedBallGoingNowhere() {
        BallResult appealed = new BallResult(0, false, BATTER, null)
                .withAppeal(new Appeal(WicketType.CAUGHT, KEEPER, false, true, 10, Appeal.Status.PENDING));
        Shot shot = Strokeplay.place(new SplittableRandom(1), appealed, Zone.COVER, PLACEMENT, BOWLER, KEEPER);
        assertSame(Shot.NOWHERE, appealed.withShot(shot).decideReview(true).shot());
    }

    @Test
    void aSeededStrokeplayRepeatsItself() {
        Strokeplay first = Strokeplay.seeded(new SplittableRandom(9));
        Strokeplay second = Strokeplay.seeded(new SplittableRandom(9));
        for (int i = 0; i < 50; i++) {
            Zone zone = first.aim(null, BATTER, BOWLER, FIELD, FieldReading.NONE);
            assertEquals(zone, second.aim(null, BATTER, BOWLER, FIELD, FieldReading.NONE));
            assertEquals(first.place(scoring(2), zone, PLACEMENT, BOWLER, KEEPER),
                    second.place(scoring(2), zone, PLACEMENT, BOWLER, KEEPER));
        }
        assertNotNull(Strokeplay.unseeded().aim(null, BATTER, BOWLER, FIELD, FieldReading.NONE));
    }

    @Test
    void aShotGoesWhereItWasAimed() {
        for (int runs : new int[]{1, 2, 3, 6}) {
            placed(scoring(runs), Zone.MIDWICKET).forEach(shot -> assertEquals(Zone.MIDWICKET,
                    Zone.at(shot.angle()), runs + " " + shot));
        }
    }

    @Test
    void aFourGetsPastTheFielderOnTheRope() {
        List<Shot> fours = placed(scoring(4), Zone.MID_OFF);
        fours.forEach(shot -> {
            assertEquals(Zone.MID_OFF, Zone.at(shot.angle()));
            assertEquals(100, shot.reach());
            assertTrue(Math.abs(shot.angle() - Position.LONG_OFF.angle()) > Strokeplay.PAST_A_FIELDER,
                    shot.toString());
        });
    }

    @Test
    void aSingleGoesToTheFielderThereAndADotBallIsStoppedShortOfTheRope() {
        placed(scoring(1), Zone.COVER).forEach(shot -> assertEquals(Position.COVER, shot.fielder()));
        placed(scoring(0), Zone.MID_OFF).stream().filter(shot -> !shot.nowhere())
                .forEach(shot -> assertEquals(Position.MID_OFF, shot.fielder()));
        // Nobody stands at square leg
        placed(scoring(1), Zone.SQUARE_LEG).forEach(shot -> {
            assertNull(shot.fielder());
            assertEquals(Zone.SQUARE_LEG, Zone.at(shot.angle()));
        });
    }

    @Test
    void someDotBallsAndEveryDotNoBallGoNowhere() {
        assertTrue(placed(scoring(0), Zone.COVER).stream().anyMatch(Shot::nowhere));
        placed(BallResult.extra(Extra.NO_BALL, 1, BATTER), Zone.COVER)
                .forEach(shot -> assertSame(Shot.NOWHERE, shot));
    }

    @Test
    void aCatchGoesToTheCatcherWhereverTheShotWasAimed() {
        Player slip = PLACEMENT.players().get(Position.SECOND_SLIP);
        BallResult caught = new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(slip);
        placed(caught, Zone.MIDWICKET).forEach(shot -> {
            assertEquals(Position.SECOND_SLIP, shot.fielder());
            assertTrue(shot.aerial());
        });
        BallResult dropped = BallResult.missedChance(BATTER, new MissedChance(WicketType.CAUGHT, slip));
        placed(dropped, Zone.MIDWICKET).forEach(shot -> assertEquals(Position.SECOND_SLIP, shot.fielder()));
    }

    @Test
    void aBallToAFielderStaysInTheirZone() {
        Player slip = PLACEMENT.players().get(Position.FIRST_SLIP);
        BallResult caught = new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(slip);
        placed(caught, Zone.COVER).forEach(shot -> assertEquals(Position.FIRST_SLIP.zone(), Zone.at(shot.angle())));
    }

    @Test
    void theKeeperAndBowlerCatchBehindAndStraight() {
        BallResult behind = new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(KEEPER);
        placed(behind, Zone.COVER).forEach(shot -> assertTrue(Math.abs(shot.angle()) > 164, shot.toString()));
        BallResult returned = new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(BOWLER);
        placed(returned, Zone.COVER).forEach(shot -> assertTrue(Math.abs(shot.angle()) <= 6, shot.toString()));
    }

    @Test
    void aCatchBySomebodyNotInTheFieldGoesWhereItWasAimed() {
        Player stranger = Players.player("Substitute");
        BallResult caught = new BallResult(0, true, BATTER, WicketType.CAUGHT).withFielder(stranger);
        placed(caught, Zone.THIRD_MAN).forEach(shot -> assertTrue(shot.reach() <= 34, shot.toString()));
        placed(caught, Zone.COVER).forEach(shot -> assertEquals(Zone.COVER, Zone.at(shot.angle())));
    }

    @Test
    void aRunOutGoesToTheFielderWhoMadeIt() {
        Player cover = PLACEMENT.players().get(Position.COVER);
        placed(BallResult.runOut(1, BATTER, false).withFielder(cover), Zone.COVER)
                .forEach(shot -> assertEquals(Position.COVER, shot.fielder()));
        placed(BallResult.runOut(0, BATTER, false), Zone.COVER).forEach(shot -> {
            assertNull(shot.fielder());
            assertTrue(shot.reach() <= 42);
        });
        placed(BallResult.runOut(2, BATTER, false), Zone.COVER).forEach(shot -> assertTrue(shot.reach() >= 45));
    }

    @Test
    void dismissalsAtTheStumpsAndAppealsGoNowhere() {
        placed(new BallResult(0, true, BATTER, WicketType.BOWLED), Zone.COVER)
                .forEach(shot -> assertSame(Shot.NOWHERE, shot));
        placed(new BallResult(0, true, BATTER, null), Zone.COVER).forEach(shot -> assertSame(Shot.NOWHERE, shot));
        placed(BallResult.missedChance(BATTER, new MissedChance(WicketType.STUMPED, KEEPER)), Zone.COVER)
                .forEach(shot -> assertSame(Shot.NOWHERE, shot));
        BallResult appealed = new BallResult(0, false, BATTER, null)
                .withAppeal(new Appeal(WicketType.LBW, null, false, false, 10, Appeal.Status.NOT_REVIEWED));
        placed(appealed, Zone.COVER).forEach(shot -> assertSame(Shot.NOWHERE, shot));
    }

    @Test
    void extrasGoPastTheBatOrOffThePad() {
        placed(BallResult.extra(Extra.WIDE, 1, BATTER), Zone.COVER)
                .forEach(shot -> assertTrue(Math.abs(shot.angle()) >= 150 && shot.reach() == 18, shot.toString()));
        placed(BallResult.extra(Extra.BYE, 4, BATTER), Zone.COVER).forEach(shot -> assertEquals(100, shot.reach()));
        placed(BallResult.extra(Extra.BYE, 1, BATTER), Zone.COVER).forEach(shot -> assertTrue(shot.reach() >= 28));
        placed(BallResult.extra(Extra.LEG_BYE, 1, BATTER), Zone.COVER)
                .forEach(shot -> assertTrue(shot.angle() < -90 && shot.reach() <= 50, shot.toString()));
        placed(BallResult.extra(Extra.LEG_BYE, 4, BATTER), Zone.COVER)
                .forEach(shot -> assertEquals(100, shot.reach()));
    }

    @Test
    void aFourWithNoRoomPastTheFieldersStillGoesThroughTheZone() {
        Field crowded = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY, Position.COVER,
                Position.MID_OFF, Position.MIDWICKET, Position.LONG_ON, Position.COW_CORNER, Position.DEEP_MIDWICKET);
        FieldPlacement placement = FieldPlacement.of(crowded, TEAM, BOWLER);
        SplittableRandom random = new SplittableRandom(2);
        for (int i = 0; i < 200; i++) {
            Shot four = Strokeplay.place(random, scoring(4), Zone.MIDWICKET, placement, BOWLER, KEEPER);
            assertEquals(Zone.MIDWICKET, Zone.at(four.angle()));
        }
    }

    @Test
    void aFieldersReachIsWhereTheyStand() {
        assertEquals(28, Strokeplay.reach(Position.GULLY));
        assertEquals(23, Strokeplay.reach(Position.LEG_SLIP));
        assertEquals(13, Strokeplay.reach(Position.SHORT_LEG));
        assertEquals(40, Strokeplay.reach(Position.COVER));
        assertEquals(90, Strokeplay.reach(Position.LONG_ON));
    }

    @Test
    void anUnorthodoxShotIsRememberedEvenWhenItMissesButNotOffAWide() {
        Strokeplay strokeplay = Strokeplay.seeded(new SplittableRandom(5));
        assertEquals(ShotKind.RAMP, strokeplay.place(scoring(4), Zone.FINE_LEG, ShotKind.RAMP, PLACEMENT, BOWLER,
                KEEPER).kind());
        Shot missed = strokeplay.place(new BallResult(0, true, BATTER, WicketType.BOWLED), Zone.FINE_LEG,
                ShotKind.RAMP, PLACEMENT, BOWLER, KEEPER);
        assertTrue(missed.nowhere());
        assertEquals(ShotKind.RAMP, missed.kind());
        assertEquals(ShotKind.ORTHODOX, strokeplay.place(BallResult.extra(Extra.WIDE, 1, BATTER), Zone.FINE_LEG,
                ShotKind.RAMP, PLACEMENT, BOWLER, KEEPER).kind());
    }

    @Test
    void aRampedFourAlwaysGoesInTheAirAndTheOthersMoreThanAnOrthodoxOne() {
        double orthodox = lofted(ShotKind.ORTHODOX);
        assertEquals(1, lofted(ShotKind.RAMP));
        assertTrue(lofted(ShotKind.REVERSE_SWEEP) > orthodox);
        assertTrue(lofted(ShotKind.SWITCH_HIT) > orthodox);
    }

    private static double lofted(ShotKind kind) {
        Strokeplay strokeplay = Strokeplay.seeded(new SplittableRandom(5));
        return Stream.generate(() -> strokeplay.place(scoring(4), Zone.THIRD_MAN, kind, PLACEMENT, BOWLER, KEEPER))
                .limit(600).mapToInt(shot -> shot.aerial() ? 1 : 0).average().orElseThrow();
    }
}
