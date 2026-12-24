package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ShotDirectionTest {

    private static final Player RIGHT = player("Right", BattingHand.RIGHT);
    private static final Player LEFT = player("Left", BattingHand.LEFT);
    private static final Player BOWLER = player("Bowler", BattingHand.RIGHT);
    private static final Player KEEPER = player("Keeper", BattingHand.RIGHT);
    private static final Player FIELDER = player("Fielder", BattingHand.RIGHT);

    private static final Field STANDARD = FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST);
    /** The standard field, with none of the players above standing in it */
    private static final FieldPlacement NOBODY = new FieldPlacement(STANDARD, Map.of());

    private static Player player(String name, BattingHand hand) {
        return Players.named(name).batting(50, hand).build();
    }

    private static MatchState.Shot shot(long matchId, int over, int delivery, BallResult ball) {
        return ShotDirection.of(matchId, 1, over, delivery, ball, BOWLER, KEEPER, null, NOBODY);
    }

    /** The shots the same ball would be given at many different points in a match, leaving out those with none */
    private static List<MatchState.Shot> many(BallResult ball) {
        return IntStream.range(0, 3000)
                .mapToObj(i -> shot(1, 1 + i / 6, 1 + i % 6, ball))
                .filter(Objects::nonNull)
                .toList();
    }

    private static BallResult scoring(int runs, Player batter) {
        return new BallResult(runs, false, batter, null);
    }

    private static BallResult caughtBy(Player fielder) {
        return new BallResult(0, true, RIGHT, WicketType.CAUGHT).withFielder(fielder);
    }

    private static void allGo(List<MatchState.Shot> shots, Predicate<MatchState.Shot> expected) {
        assertFalse(shots.isEmpty());
        shots.forEach(s -> assertTrue(expected.test(s), s::toString));
    }

    private static boolean behind(MatchState.Shot shot) {
        return shot.bearing() >= 150 && shot.bearing() <= 210;
    }

    @Test
    void theSameDeliveryAlwaysGoesTheSameWay() {
        assertEquals(shot(1, 12, 3, scoring(4, RIGHT)), shot(1, 12, 3, scoring(4, RIGHT)));
    }

    @Test
    void differentMatchesOversAndDeliveriesGoDifferentWays() {
        BallResult four = scoring(4, RIGHT);
        assertTrue(many(four).stream().map(MatchState.Shot::bearing).distinct().count() > 200);
        assertNotEquals(IntStream.range(1, 20).mapToObj(over -> shot(1, over, 1, four)).toList(),
                IntStream.range(1, 20).mapToObj(over -> shot(2, over, 1, four)).toList());
    }

    @Test
    void eachInningsOfAMatchSendsItsBallsDifferentWays() {
        BallResult four = scoring(4, RIGHT);
        assertNotEquals(IntStream.range(1, 20).mapToObj(over -> shot(1, over, 1, four)).toList(),
                IntStream.range(1, 20).mapToObj(over -> ShotDirection.of(1, 2, over, 1, four, BOWLER, KEEPER, null, NOBODY)).toList());
    }

    @Test
    void aCatchCanBePlacedForASideWithNoKeeper() {
        assertTrue(ShotDirection.of(1, 1, 1, 1, caughtBy(FIELDER), BOWLER, null, null, NOBODY).aerial());
    }

    @Test
    void aLeftHandersShotsMirrorARightHanders() {
        for (int over = 1; over <= 50; over++) {
            MatchState.Shot right = shot(1, over, 1, scoring(2, RIGHT));
            MatchState.Shot left = shot(1, over, 1, scoring(2, LEFT));
            assertEquals((360 - right.bearing()) % 360, left.bearing());
            assertEquals(right.region(), left.region(), "the names are from the batter's point of view");
        }
    }

    @Test
    void theRunsDecideHowFarItGoes() {
        allGo(many(scoring(1, RIGHT)), s -> s.reach() < 100 && !s.aerial());
        allGo(many(scoring(2, RIGHT)), s -> s.reach() < 100 && !s.aerial());
        allGo(many(scoring(3, RIGHT)), s -> s.reach() < 100);
        allGo(many(scoring(4, RIGHT)), s -> s.reach() == 100);
        assertTrue(many(scoring(4, RIGHT)).stream().anyMatch(MatchState.Shot::aerial), "a few fours are lofted");
        allGo(many(scoring(6, RIGHT)), s -> s.reach() > 100 && s.aerial());
    }

    @Test
    void someDotBallsAreNeverHit() {
        int hit = many(scoring(0, RIGHT)).size();
        assertTrue(hit > 1000 && hit < 2000, "hit " + hit);
        allGo(many(scoring(0, RIGHT)), s -> s.reach() <= 40);
    }

    @Test
    void aNoBallGoesSomewhereOnlyIfItIsScoredOff() {
        assertEquals(List.of(), many(BallResult.extra(Extra.NO_BALL, 1, RIGHT)));
        allGo(many(BallResult.extra(Extra.NO_BALL, 5, RIGHT)), s -> s.reach() == 100);
    }

    @Test
    void widesAndByesGoPastTheBatToTheKeeperOrBeyond() {
        allGo(many(BallResult.extra(Extra.WIDE, 1, RIGHT)), s -> behind(s) && s.reach() < 25);
        allGo(many(BallResult.extra(Extra.WIDE, 3, RIGHT)), s -> behind(s) && s.reach() < 100);
        allGo(many(BallResult.extra(Extra.WIDE, 5, RIGHT)), s -> behind(s) && s.reach() == 100);
        allGo(many(BallResult.extra(Extra.BYE, 1, LEFT)), s -> behind(s) && s.reach() < 100);
        allGo(many(BallResult.extra(Extra.BYE, 4, LEFT)), s -> behind(s) && s.reach() == 100);
    }

    @Test
    void legByesGoToTheLegSide() {
        // Seen from behind, the leg side is on the left for a right-hander and the right for a left-hander
        allGo(many(BallResult.extra(Extra.LEG_BYE, 1, RIGHT)), s -> s.bearing() > 180 && s.reach() < 100);
        allGo(many(BallResult.extra(Extra.LEG_BYE, 4, LEFT)), s -> s.bearing() < 180 && s.reach() == 100);
    }

    @Test
    void catchesGoInTheAirToWhoeverTookThem() {
        allGo(many(caughtBy(KEEPER)), s -> behind(s) && s.aerial() && s.region().equals("behind the wicket"));
        allGo(many(caughtBy(BOWLER)), s -> s.aerial() && s.region().equals("straight") && s.reach() < 25);
        allGo(many(caughtBy(FIELDER)), s -> s.aerial() && s.reach() < 100);
        assertTrue(many(caughtBy(FIELDER)).stream().anyMatch(s -> s.region().equals("the slips")));
    }

    @Test
    void aDroppedCatchGoesInTheAirToWhoeverDroppedIt() {
        BallResult byKeeper = BallResult.missedChance(RIGHT, new MissedChance(WicketType.CAUGHT, KEEPER));
        assertEquals(3000, many(byKeeper).size(), "it was hit, unlike some other dot balls");
        allGo(many(byKeeper), s -> behind(s) && s.aerial());
        allGo(many(BallResult.missedChance(RIGHT, new MissedChance(WicketType.CAUGHT, BOWLER))),
                s -> s.aerial() && s.region().equals("straight"));
    }

    @Test
    void aMissedStumpingSendsItNowhere() {
        assertEquals(List.of(), many(BallResult.missedChance(RIGHT, new MissedChance(WicketType.STUMPED, KEEPER))));
    }

    @Test
    void aRunOutIsHitIntoTheField() {
        allGo(many(BallResult.runOut(0, RIGHT, false)), s -> !s.aerial() && s.reach() < 45);
        allGo(many(BallResult.runOut(1, RIGHT, false)), s -> !s.aerial() && s.reach() >= 45 && s.reach() < 100);
    }

    @Test
    void aDismissalAtTheStumpsSendsItNowhere() {
        for (WicketType type : List.of(WicketType.BOWLED, WicketType.LBW, WicketType.STUMPED)) {
            assertEquals(List.of(), many(new BallResult(0, true, RIGHT, type)), type.name());
        }
    }

    /** A ball landing this far up the pitch and this far towards the batter's off side */
    private static Trajectory landing(double fromStumpsM, double offsideCm, Player batter) {
        PitchSpot spot = PitchSpot.forBatter(fromStumpsM, offsideCm, batter.battingAttributes().hand());
        return new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE);
    }

    private static List<MatchState.Shot> many(BallResult ball, Trajectory trajectory) {
        return IntStream.range(0, 3000)
                .mapToObj(i -> ShotDirection.of(1, 1, 1 + i / 6, 1 + i % 6, ball, BOWLER, KEEPER, trajectory, NOBODY))
                .filter(Objects::nonNull)
                .toList();
    }

    /** The share of a right-hander's shots that go to the off side */
    private static double offSide(List<MatchState.Shot> shots) {
        return shots.stream().filter(s -> s.bearing() < 180).count() / (double) shots.size();
    }

    @Test
    void theLineDecidesWhichSideItTendsToGo() {
        for (int runs : List.of(1, 6)) {
            BallResult ball = scoring(runs, RIGHT);
            List<Double> shares = Stream.of(-60, -25, 0, 25, 60)
                    .map(cm -> offSide(many(ball, landing(6, cm, RIGHT))))
                    .toList();
            assertEquals(shares.stream().sorted().distinct().toList(), shares);
        }
    }

    @Test
    void shortBallsAreHitSquareAndFullOnesStraight() {
        // Counts those within 35 degrees of straight past the bowler, from a full toss to a long hop
        List<Long> straight = Stream.of(-0.5, 1.0, 4.0, 7.0, 9.0, 12.0)
                .map(metres -> many(scoring(4, RIGHT), landing(metres, 0, RIGHT)).stream()
                        .filter(s -> s.bearing() <= 35 || s.bearing() >= 325)
                        .count())
                .toList();
        assertTrue(straight.get(2) > straight.get(3) && straight.get(3) > straight.get(4)
                && straight.get(4) > straight.get(5), straight::toString);
        assertTrue(straight.get(0) > straight.get(5) && straight.get(1) > straight.get(5), straight::toString);
    }

    @Test
    void aLeftHandersShotsMirrorARightHandersForTheSameBallToThem() {
        for (int over = 1; over <= 50; over++) {
            MatchState.Shot right = ShotDirection.of(1, 1, over, 1, scoring(2, RIGHT), BOWLER, KEEPER,
                    landing(9, 40, RIGHT), NOBODY);
            MatchState.Shot left = ShotDirection.of(1, 1, over, 1, scoring(2, LEFT), BOWLER, KEEPER,
                    landing(9, 40, LEFT), NOBODY);
            assertEquals((360 - right.bearing()) % 360, left.bearing());
        }
    }

    @Test
    void thePartsOfTheFieldAreNamed() {
        assertEquals("straight", ShotDirection.region(0, 50));
        assertEquals("mid-off", ShotDirection.region(25, 50));
        assertEquals("mid-on", ShotDirection.region(-25, 50));
        assertEquals("cover", ShotDirection.region(50, 50));
        assertEquals("midwicket", ShotDirection.region(-50, 50));
        assertEquals("point", ShotDirection.region(90, 50));
        assertEquals("square leg", ShotDirection.region(-90, 50));
        assertEquals("backward point", ShotDirection.region(120, 50));
        assertEquals("fine leg", ShotDirection.region(-130, 50));
        assertEquals("third man", ShotDirection.region(150, 100));
        assertEquals("the slips", ShotDirection.region(150, 30));
        assertEquals("behind the wicket", ShotDirection.region(-172, 20));
    }

    private static List<MatchState.Shot> manyTo(BallResult ball, FieldPlacement placement) {
        return IntStream.range(0, 3000)
                .mapToObj(i -> ShotDirection.of(1, 1, 1 + i / 6, 1 + i % 6, ball, BOWLER, KEEPER, null, placement))
                .filter(Objects::nonNull)
                .toList();
    }

    @Test
    void aChanceGoesToWhereTheFielderStands() {
        FieldPlacement placement = new FieldPlacement(STANDARD, Map.of(Position.SECOND_SLIP, FIELDER));
        List<BallResult> chances = List.of(caughtBy(FIELDER),
                BallResult.missedChance(RIGHT, new MissedChance(WicketType.CAUGHT, FIELDER)),
                BallResult.runOut(0, RIGHT, false).withFielder(FIELDER));
        for (BallResult ball : chances) {
            allGo(manyTo(ball, placement), s -> s.position().equals("SECOND_SLIP") && s.region().equals("second slip")
                    && Math.abs(s.bearing() - Position.SECOND_SLIP.angle()) <= 2);
        }
    }

    private static int angle(MatchState.Shot shot) {
        return shot.bearing() > 180 ? shot.bearing() - 360 : shot.bearing();
    }

    @Test
    void dotBallsAndSinglesGoToAFielderInTheZoneIfThereIsOne() {
        allGo(manyTo(scoring(0, RIGHT), NOBODY), s -> s.position() != null
                ? Position.valueOf(s.position()).depth() != Depth.DEEP && STANDARD.has(Position.valueOf(s.position()))
                : STANDARD.positions().stream().noneMatch(p -> p.zone() == Zone.at(angle(s)) && p.depth() != Depth.DEEP));
        allGo(manyTo(scoring(1, RIGHT), NOBODY), s -> s.position() != null
                ? Position.valueOf(s.position()).depth() != Depth.CLOSE
                : STANDARD.positions().stream().noneMatch(p -> p.zone() == Zone.at(angle(s)) && p.depth() != Depth.CLOSE));
    }

    @Test
    void foursGetPastTheFieldersOnTheRope() {
        Field field = FieldPreset.DEATH.field(InningsPhase.DEATH_OVERS, BowlingStyle.FAST);
        List<Position> deep = field.positions().stream().filter(p -> p.depth() == Depth.DEEP).toList();
        allGo(manyTo(scoring(4, RIGHT), new FieldPlacement(field, Map.of())), s -> s.position() == null
                && deep.stream().allMatch(p -> Math.abs(p.angle() - angle(s)) > 2));
    }

    @Test
    void aShotTheEngineDecidedIsShownAsItWas() {
        BallResult ball = scoring(1, LEFT).withShot(new Shot(60, 38, false, Position.COVER));
        assertEquals(new MatchState.Shot(300, 38, false, "cover", "COVER"), shot(1, 1, 1, ball));
        BallResult unfielded = scoring(2, RIGHT).withShot(new Shot(-90, 70, false, null));
        assertEquals(new MatchState.Shot(270, 70, false, "square leg"), shot(1, 1, 1, unfielded));
        assertNull(shot(1, 1, 1, scoring(0, RIGHT).withShot(Shot.NOWHERE)));
    }

    @Test
    void anAppealTurnedDownIsNotShownAsHit() {
        BallResult appealed = new BallResult(0, false, RIGHT, null, null, null, null, false, null,
                new Appeal(WicketType.LBW, null, false, true, 50, Appeal.Status.NOT_REVIEWED));
        assertEquals(List.of(), manyTo(appealed, NOBODY));
    }

    @Test
    void anUnorthodoxShotIsNamed() {
        BallResult four = new BallResult(4, false, RIGHT, null);
        assertEquals("scoop", describe(four.withShot(new Shot(-140, 100, true, null, ShotKind.RAMP))));
        assertEquals("ramp", describe(four.withShot(new Shot(140, 100, true, null, ShotKind.RAMP))));
        assertNull(describe(four.withShot(new Shot(140, 100, true, null))));
    }

    private static String describe(BallResult ball) {
        return ShotDirection.of(1, 1, 1, 1, ball, BOWLER, KEEPER, null, NOBODY).played();
    }
}
