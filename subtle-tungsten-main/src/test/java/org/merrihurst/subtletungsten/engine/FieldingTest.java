package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Wind;
import java.util.Optional;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class FieldingTest {
    private static final Player BATTER = player("Batter", 70, 0, false);

    private static Player player(String name, int fielding, int keeping, boolean keeper) {
        return Players.named(name).keeper(keeper).fielding(fielding, keeping).build();
    }

    /**
     * A bowler, nine fielders of the given rating, one {@code star} fielder and, if {@code keeping} isn't negative, a
     * keeper of that rating in place of one of the nine.
     */
    private static Team team(int fielding, int star, int keeping) {
        return Teams.numbered("fielders", 1, "Fielder ", (i, b) -> i == 2 ? b.fielding(star, 0)
                : i == 3 && keeping >= 0 ? b.keeper().fielding(fielding, keeping) : b.fielding(fielding, 0));
    }

    private static BallResult chance(WicketType type) {
        return new BallResult(0, true, BATTER, type);
    }

    private static int taken(Fielding fielding, Team team, WicketType type, int chances) {
        int taken = 0;
        for (int i = 0; i < chances; i++) {
            BallResult ball = fielding.field(chance(type), team, team.players().getFirst());
            if (ball.wicket()) {
                assertNotNull(ball.fielder());
                taken++;
            } else {
                assertEquals(0, ball.runs(), "a dropped catch is a dot ball");
                assertEquals(BATTER, ball.batter());
                assertEquals(type, ball.missed().type());
                assertTrue(team.players().contains(ball.missed().fielder()));
            }
        }
        return taken;
    }

    @Test
    void anAverageFielderDropsTheUsualShare() {
        assertEquals(Fielding.CATCH_DROPPED, Fielding.missChance(Fielding.CATCH_DROPPED, FieldingAttributes.AVERAGE_RATING),
                1e-9);
        assertEquals(0, Fielding.missChance(Fielding.CATCH_DROPPED, 100));
        assertEquals(2 * Fielding.CATCH_DROPPED, Fielding.missChance(Fielding.CATCH_DROPPED, 40), 1e-9);
    }

    @Test
    void poorFieldersDropMoreCatches() {
        Fielding fielding = Fielding.seeded(new SplittableRandom(1));
        int poor = taken(fielding, team(40, 40, -1), WicketType.CAUGHT, 20_000);
        int average = taken(fielding, team(70, 70, -1), WicketType.CAUGHT, 20_000);
        int good = taken(fielding, team(95, 95, -1), WicketType.CAUGHT, 20_000);
        assertTrue(poor < average && average < good, poor + ", " + average + ", " + good);
        assertEquals(20_000 * (1 - Fielding.CATCH_DROPPED), average, 200);
    }

    @Test
    void flawlessFieldersNeverDropOne() {
        assertEquals(5_000, taken(Fielding.seeded(new SplittableRandom(2)), team(100, 100, 100), WicketType.CAUGHT, 5_000));
        assertEquals(5_000, taken(Fielding.seeded(new SplittableRandom(3)), team(100, 100, 100), WicketType.STUMPED, 5_000));
    }

    @Test
    void poorKeepersMissMoreStumpings() {
        Fielding fielding = Fielding.seeded(new SplittableRandom(4));
        int poor = taken(fielding, team(70, 70, 40), WicketType.STUMPED, 20_000);
        int good = taken(fielding, team(70, 70, 90), WicketType.STUMPED, 20_000);
        assertTrue(poor < good, poor + " vs " + good);
    }

    @Test
    void theKeepersKeepingNotFieldingDecidesTheirCatches() {
        // Everyone else is flawless, so every drop is the keeper's
        List<Player> players = new ArrayList<>(team(100, 100, -1).players().subList(0, 10));
        players.add(player("Keeper", 100, 0, true));
        int taken = taken(Fielding.seeded(new SplittableRandom(5)), new Team(players, "fielders", 1), WicketType.CAUGHT, 20_000);
        // The keeper takes a quarter, and a 0-rated keeper drops 40% of those however well they field
        double expected = 20_000 * (1 - 0.25 * Fielding.missChance(Fielding.CATCH_DROPPED, 0));
        assertEquals(expected, taken, 200);
    }

    @Test
    void withoutAKeeperAFielderOtherThanTheBowlerStumpsOnTheirFielding() {
        Team team = team(100, 100, -1);
        Player bowler = team.players().getFirst();
        Fielding fielding = Fielding.seeded(new SplittableRandom(9));
        for (int i = 0; i < 1_000; i++) {
            BallResult ball = fielding.field(chance(WicketType.STUMPED), team, bowler);
            assertTrue(ball.wicket(), "flawless fielders never miss");
            assertNotEquals(bowler, ball.fielder());
        }
    }

    @Test
    void aMissedStumpingIsPutDownToTheKeeper() {
        Fielding fielding = Fielding.seeded(new SplittableRandom(10));
        Team team = team(70, 70, 0);
        BallResult ball = chance(WicketType.STUMPED);
        BallResult missed = Stream.generate(() -> fielding.field(ball, team, team.players().getFirst()))
                .limit(1_000).filter(b -> !b.wicket()).findFirst().orElseThrow();
        assertEquals(new MissedChance(WicketType.STUMPED, team.wicketkeeper()), missed.missed());
    }

    @Test
    void runOutsAreNeverMissed() {
        assertEquals(5_000, taken(Fielding.seeded(new SplittableRandom(6)), team(0, 0, 0), WicketType.RUN_OUT, 5_000));
    }

    @Test
    void betterFieldersTakeMoreCatches() {
        Fielding fielding = Fielding.seeded(new SplittableRandom(7));
        Team team = team(50, 100, -1);
        int star = 0;
        int other = 0;
        for (int i = 0; i < 20_000; i++) {
            Player fielder = fielding.field(chance(WicketType.RUN_OUT), team, team.players().getFirst()).fielder();
            if (fielder.equals(team.players().get(1))) {
                star++;
            } else if (fielder.equals(team.players().get(5))) {
                other++;
            }
        }
        assertTrue(star > 3 * other, star + " vs " + other);
    }

    @Test
    void seededFieldingIsTheSameEveryTime() {
        Team team = team(60, 90, 80);
        Fielding first = Fielding.seeded(new SplittableRandom(8));
        Fielding second = Fielding.seeded(new SplittableRandom(8));
        for (int i = 0; i < 1_000; i++) {
            WicketType type = i % 2 == 0 ? WicketType.CAUGHT : WicketType.STUMPED;
            assertEquals(first.field(chance(type), team, team.players().getFirst()),
                    second.field(chance(type), team, team.players().getFirst()));
        }
    }

    @Test
    void dismissalsWithoutAFielderAreLeftAlone() {
        Team team = team(0, 0, 0);
        BallResult bowled = chance(WicketType.BOWLED);
        assertSame(bowled, Fielding.unseeded().field(bowled, team, team.players().getFirst()));
        BallResult dot = new BallResult(0, false, BATTER, null);
        assertSame(dot, Fielding.unseeded().field(dot, team, team.players().getFirst()));
        BallResult caught = chance(WicketType.CAUGHT);
        assertSame(caught, Fielding.unseeded().field(caught, null, team.players().getFirst()), "no side to field");
    }

    @Test
    void theUnseededFieldingStillFields() {
        Team team = team(100, 100, 100);
        BallResult ball = Fielding.unseeded().field(chance(WicketType.STUMPED), team, team.players().getFirst());
        assertEquals(team.wicketkeeper(), ball.fielder());
    }

    private static final Field SLIPS = FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST);

    private static List<BallResult> toTheField(Team team, WicketType type, int chances) {
        Fielding fielding = Fielding.seeded(new SplittableRandom(11));
        return Stream.generate(() -> fielding.field(chance(type), team, team.players().getFirst(),
                FieldEffect.of(SLIPS), null, null, GroundEffect.NEUTRAL)).limit(chances).filter(BallResult::wicket).toList();
    }

    @Test
    void theBestCatchersStandClosestIn() {
        Team team = team(70, 99, 70);
        FieldPlacement placement = FieldPlacement.of(SLIPS, team, team.players().getFirst());
        assertEquals(team.players().get(1), placement.players().get(Position.FIRST_SLIP));
        assertEquals(Field.SIZE, placement.players().size());
        assertEquals(Optional.empty(), placement.positionOf(team.wicketkeeper()));
        assertEquals(Optional.empty(), placement.positionOf(team.players().getFirst()));
    }

    @Test
    void withAFieldSetCatchesGoMostlyToTheCloseCatchers() {
        Team team = team(70, 70, 70);
        FieldPlacement placement = FieldPlacement.of(SLIPS, team, team.players().getFirst());
        List<BallResult> catches = toTheField(team, WicketType.CAUGHT, 5_000);
        long close = catches.stream().filter(b -> placement.positionOf(b.fielder())
                .map(p -> p.depth() == Depth.CLOSE).orElse(false)).count();
        long bowled = catches.stream().filter(b -> b.fielder().equals(team.players().getFirst())).count();
        assertTrue(close > catches.size() / 2, "close " + close);
        assertTrue(bowled > 0 && bowled < catches.size() / 10, "caught and bowled " + bowled);
    }

    @Test
    void closeInItsCloseCatchingThatCountsAndElsewhereTheirCatching() {
        List<Player> players = new ArrayList<>(team(70, 70, 70).players());
        Player slip = players.get(3).withFielding(new FieldingAttributes(60, 0, 70, 90, 70));
        Player outfielder = players.get(10).withFielding(new FieldingAttributes(85, 0, 70, 40, 70));
        players.set(3, slip);
        players.set(10, outfielder);
        Team team = new Team(players, "fielders", 1);
        FieldPlacement placement = FieldPlacement.of(SLIPS, team, team.players().getFirst());

        assertEquals(Optional.of(Depth.CLOSE), placement.positionOf(slip).map(Position::depth));
        assertEquals(90, Fielding.catching(placement, slip));
        assertEquals(85, Fielding.catching(placement, outfielder));
        assertEquals(70, Fielding.catching(placement, team.players().getFirst()), "the bowler catches as anywhere");
    }

    @Test
    void aSideOfSureSlipsDropsFewerCatchesWithAFieldSet() {
        Team usual = team(70, 70, 70);
        List<Player> players = new ArrayList<>(usual.players());
        players.replaceAll(p -> p.withFielding(new FieldingAttributes(p.fielding().fielding(),
                p.fielding().keeping(), p.fielding().speed(), 95, p.fielding().speed())));
        Team sure = new Team(players, "fielders", 1);
        assertTrue(toTheField(sure, WicketType.CAUGHT, 5_000).size() > toTheField(usual, WicketType.CAUGHT, 5_000).size());
    }

    @Test
    void closeCatchersMakeNoRunOuts() {
        Team team = team(70, 99, 70);
        FieldPlacement placement = FieldPlacement.of(SLIPS, team, team.players().getFirst());
        toTheField(team, WicketType.RUN_OUT, 2_000).forEach(b -> assertNotEquals(Optional.of(Depth.CLOSE),
                placement.positionOf(b.fielder()).map(Position::depth)));
    }

    @Test
    void withAFieldSetTheQuickestFieldersMakeMoreRunOuts() {
        List<Player> players = new ArrayList<>(team(70, 70, 70).players());
        // The last two of the side, so neither is a close catcher, and both catch alike
        Player quick = players.get(9).withFielding(new FieldingAttributes(70, 0, 100));
        Player slow = players.get(10).withFielding(new FieldingAttributes(70, 0, 40));
        players.set(9, quick);
        players.set(10, slow);
        Team team = new Team(players, "fielders", 1);

        List<BallResult> placed = toTheField(team, WicketType.RUN_OUT, 5_000);
        // Weighted by the square of the speed, the quick fielder makes about six times as many as the slow one
        long byQuick = placed.stream().filter(b -> b.fielder().equals(quick)).count();
        long bySlow = placed.stream().filter(b -> b.fielder().equals(slow)).count();
        assertTrue(byQuick > 3 * bySlow, byQuick + " vs " + bySlow);

        // Without a field it's catching that counts, as before speed was rated, so the two make about as many
        Fielding unplaced = Fielding.seeded(new SplittableRandom(11));
        List<Player> fielders = Stream.generate(() -> unplaced.field(chance(WicketType.RUN_OUT), team,
                team.players().getFirst()).fielder()).limit(5_000).toList();
        long unplacedQuick = fielders.stream().filter(quick::equals).count();
        long unplacedSlow = fielders.stream().filter(slow::equals).count();
        assertTrue(unplacedQuick < 1.3 * unplacedSlow && unplacedSlow < 1.3 * unplacedQuick,
                unplacedQuick + " vs " + unplacedSlow);
    }

    private static long caughtInTheDeep(Team team, GroundEffect ground) {
        Field defensive = FieldPreset.DEFENSIVE.field(InningsPhase.NONE, BowlingStyle.FAST);
        FieldPlacement placement = FieldPlacement.of(defensive, team, team.players().getFirst());
        Fielding fielding = Fielding.seeded(new SplittableRandom(11));
        return Stream.generate(() -> fielding.field(chance(WicketType.CAUGHT), team, team.players().getFirst(),
                        FieldEffect.of(defensive), null, null, ground)).limit(20_000).filter(BallResult::wicket)
                .filter(b -> placement.positionOf(b.fielder()).map(at -> at.depth() == Depth.DEEP).orElse(false))
                .count();
    }

    @Test
    void theFieldersInTheDeepTakeMoreCatchesTheLongerTheBoundary() {
        Team team = team(70, 70, 70);
        long reference = caughtInTheDeep(team, GroundEffect.NEUTRAL);
        long shortGround = caughtInTheDeep(team, new GroundEffect(Boundary.round(62)));
        long longGround = caughtInTheDeep(team, new GroundEffect(Boundary.round(75)));
        assertTrue(shortGround < reference && reference < longGround, shortGround + ", " + reference + ", " + longGround);
        // Their weights fall by the ground's factor, but as their share of the catches was under a whole one, it falls
        // by less
        assertTrue(shortGround > 0.79 * reference, shortGround + " vs " + reference);
    }

    @Test
    void withNoFieldSetTheGroundDoesNotChangeWhoCatchesIt() {
        // Without a field nobody is known to be in the deep, so the odds' change to the wickets has no catchers to
        // move them to, and the same draws pick the same fielders
        Team team = team(70, 70, 70);
        Fielding neutral = Fielding.seeded(new SplittableRandom(11));
        Fielding longGround = Fielding.seeded(new SplittableRandom(11));
        GroundEffect far = new GroundEffect(Boundary.round(75));
        for (int i = 0; i < 2_000; i++) {
            assertEquals(neutral.field(chance(WicketType.CAUGHT), team, team.players().getFirst(),
                            new FieldEffect.Standard(), null, null, GroundEffect.NEUTRAL),
                    longGround.field(chance(WicketType.CAUGHT), team, team.players().getFirst(),
                            new FieldEffect.Standard(), null, null, far));
        }
    }

    private static List<BallResult> aimedAt(Team team, WicketType type, Zone towards, int chances) {
        Fielding fielding = Fielding.seeded(new SplittableRandom(11));
        return Stream.generate(() -> fielding.field(chance(type), team, team.players().getFirst(),
                FieldEffect.of(SLIPS), null, towards, GroundEffect.NEUTRAL)).limit(chances).filter(BallResult::wicket).toList();
    }

    @Test
    void aShotAimedAtAZoneIsCaughtCloseInOrByTheFieldersThere() {
        Team team = team(70, 70, 70);
        Player bowler = team.players().getFirst();
        FieldPlacement placement = FieldPlacement.of(SLIPS, team, bowler);
        Position there = SLIPS.positions().stream().filter(p -> p.depth() != Depth.CLOSE).findFirst().orElseThrow();
        List<BallResult> catches = aimedAt(team, WicketType.CAUGHT, there.zone(), 5_000);
        assertTrue(catches.stream().anyMatch(b -> b.fielder().equals(placement.players().get(there))));
        catches.stream().map(BallResult::fielder)
                .filter(f -> !f.equals(bowler) && !f.equals(team.wicketkeeper()))
                .map(f -> placement.positionOf(f).orElseThrow())
                .forEach(p -> assertTrue(p.depth() == Depth.CLOSE || p.zone() == there.zone(), p.name()));
    }

    @Test
    void aRunOutIsMadeByAFielderWhereTheShotWasAimed() {
        Team team = team(70, 99, 70);
        FieldPlacement placement = FieldPlacement.of(SLIPS, team, team.players().getFirst());
        Position there = SLIPS.positions().stream().filter(p -> p.depth() != Depth.CLOSE).findFirst().orElseThrow();
        aimedAt(team, WicketType.RUN_OUT, there.zone(), 500).forEach(b -> assertEquals(there.zone(),
                placement.positionOf(b.fielder()).orElseThrow().zone()));
    }

    @Test
    void aShotAimedWhereNobodyStandsIsCaughtAsIfItWerentAimed() {
        Team team = team(70, 70, 70);
        Zone empty = Arrays.stream(Zone.values())
                .filter(z -> SLIPS.positions().stream().noneMatch(p -> p.zone() == z)).findFirst().orElseThrow();
        assertFalse(aimedAt(team, WicketType.RUN_OUT, empty, 500).isEmpty());
        assertFalse(aimedAt(team, WicketType.CAUGHT, empty, 500).isEmpty());
    }

    @Test
    void tiredFieldersDropMoreThanFreshOnes() {
        Team team = team(70, 70, 70);
        int fresh = 0;
        int tired = 0;
        Fielding early = Fielding.seeded(new SplittableRandom(5));
        Fielding late = Fielding.seeded(new SplittableRandom(5));
        double freshErrors = InTheField.of(0, InTheField.SESSION_OVERS, false).errors();
        double tiredErrors = InTheField.of(InTheField.SESSION_OVERS, InTheField.SESSION_OVERS, false).errors();
        for (int i = 0; i < 20_000; i++) {
            fresh += early.field(chance(WicketType.CAUGHT), team, team.players().getFirst(), FieldEffect.STANDARD,
                    null, null, GroundEffect.NEUTRAL, freshErrors).wicket() ? 0 : 1;
            tired += late.field(chance(WicketType.CAUGHT), team, team.players().getFirst(), FieldEffect.STANDARD,
                    null, null, GroundEffect.NEUTRAL, tiredErrors).wicket() ? 0 : 1;
        }
        // The same draws, so every catch dropped early would have gone down late too
        assertTrue(tired > fresh * 1.3, tired + " dropped tired against " + fresh + " fresh");
    }

    /** Somebody in the ring everywhere an unorthodox shot may be mistimed to, but fine leg. */
    private static final Field RING = Field.of(Position.SHORT_THIRD_MAN, Position.POINT, Position.COVER,
            Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.SQUARE_LEG, Position.LONG_ON,
            Position.LONG_OFF);

    private static double shareCaughtAt(Position at, Field field, Zone towards, ShotKind shot, Wind wind) {
        Team team = team(70, 70, 70);
        Player bowler = team.players().getFirst();
        Player there = FieldPlacement.of(field, team, bowler).players().get(at);
        Fielding fielding = Fielding.seeded(new SplittableRandom(11));
        List<Player> catchers = Stream.generate(() -> fielding.field(chance(WicketType.CAUGHT), team, bowler,
                        FieldEffect.of(field), null, towards, shot, GroundEffect.NEUTRAL, 1, wind)).limit(5_000)
                .filter(BallResult::wicket).map(BallResult::fielder)
                .filter(f -> !f.equals(bowler) && !f.equals(team.wicketkeeper())).toList();
        assertFalse(catchers.isEmpty());
        return catchers.stream().filter(there::equals).count() / (double) catchers.size();
    }

    @Test
    void anUnorthodoxShotIsCaughtByWhoeverStandsWhereItWasAimed() {
        assertEquals(1, shareCaughtAt(Position.SHORT_THIRD_MAN, RING, Zone.THIRD_MAN, ShotKind.RAMP, Wind.CALM));
        assertEquals(1, shareCaughtAt(Position.SHORT_THIRD_MAN, RING, Zone.THIRD_MAN, ShotKind.REVERSE_SWEEP, Wind.CALM));
        assertEquals(1, shareCaughtAt(Position.POINT, RING, Zone.POINT, ShotKind.SWITCH_HIT, Wind.CALM));
    }

    @Test
    void anUnorthodoxShotAimedWhereNobodyStandsIsCaughtNearWhereItWasMeantToGo() {
        assertCaughtMoreOftenAt(Position.SHORT_THIRD_MAN, RING, Zone.FINE_LEG, ShotKind.RAMP);
        assertCaughtMoreOftenAt(Position.POINT, RING.move(Position.SHORT_THIRD_MAN, Position.SHORT_FINE_LEG),
                Zone.THIRD_MAN, ShotKind.REVERSE_SWEEP);
        assertCaughtMoreOftenAt(Position.COVER, RING.move(Position.POINT, Position.SHORT_FINE_LEG), Zone.POINT,
                ShotKind.SWITCH_HIT);
    }

    private static void assertCaughtMoreOftenAt(Position at, Field field, Zone empty, ShotKind shot) {
        double orthodox = shareCaughtAt(at, field, empty, ShotKind.ORTHODOX, Wind.CALM);
        double unorthodox = shareCaughtAt(at, field, empty, shot, Wind.CALM);
        assertTrue(unorthodox > 1.3 * orthodox, shot + " " + unorthodox + " against " + orthodox);
        // The ring's catches are beyond the wind, so it takes those in the deep that it changes
        assertTrue(shareCaughtAt(at, field, empty, shot, new Wind(16, 90)) > 1.3 * orthodox, shot + " in a wind");
    }
}
