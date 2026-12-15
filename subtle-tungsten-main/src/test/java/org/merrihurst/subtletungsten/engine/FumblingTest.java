package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class FumblingTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl");
    private final Player batter = batting.players().getFirst();
    private final Player bowler = bowling.players().get(9);

    /** Draws that fail the test if anything is drawn. */
    private static final Fumbling NEVER_DRAWN = Fumbling.seeded(new RandomGenerator() {
        @Override
        public long nextLong() {
            throw new AssertionError("Nothing should be drawn");
        }
    });

    /**
     * @return fumbling that draws these numbers in turn and then ones that never fumble
     */
    private static Fumbling scripted(double... draws) {
        AtomicInteger next = new AtomicInteger();
        return Fumbling.seeded(new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return 0;
            }

            @Override
            public double nextDouble() {
                int i = next.getAndIncrement();
                return i < draws.length ? draws[i] : 0.999;
            }
        });
    }

    private static Team side(int rating) {
        List<Player> players = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            players.add(Players.named("F" + i).keeper(i == 1).fielding(new FieldingAttributes(rating, rating,
                    rating, rating, rating)).build());
        }
        return new Team(players, "Fielders", 3);
    }

    private BallResult runs(int runs) {
        return new BallResult(runs, false, batter, null);
    }

    @Test
    void onlyABallPlayedIntoTheFieldForTwoOrFewerIsDrawnFor() {
        List<BallResult> unfumbled = List.of(
                runs(0),
                runs(3),
                runs(4),
                new BallResult(0, true, batter, WicketType.BOWLED),
                BallResult.extra(Extra.BYE, 1, batter),
                BallResult.missedChance(batter, new MissedChance(WicketType.CAUGHT, bowler)),
                runs(1).withShot(Shot.NOWHERE));
        for (BallResult ball : unfumbled) {
            assertSame(ball, NEVER_DRAWN.fumble(ball, bowling, bowler, null, 1), ball.toString());
        }
        BallResult single = runs(1);
        assertSame(single, NEVER_DRAWN.fumble(single, null, bowler, null, 1));
        assertSame(single, Fumbling.never().fumble(single, bowling, bowler, null, 1));
    }

    @Test
    void aMisfieldGivesAwayOneMore() {
        BallResult ball = scripted(0).fumble(runs(1), bowling, bowler, null, 1);

        assertEquals(2, ball.runs());
        assertEquals(2, ball.batterRuns());
        assertEquals(Fumble.Kind.MISFIELD, ball.fumble().kind());
        assertEquals(1, ball.fumble().runs());
        assertNotEquals(bowler, ball.fumble().fielder());
        assertNotEquals(bowling.wicketkeeper(), ball.fumble().fielder());
    }

    @Test
    void aShyThatRunsAwayGivesFourOverthrowsButNeverMakesAFourOrASix() {
        double overthrow = Fielding.missChance(Fumbling.MISFIELD, FieldingAttributes.AVERAGE_RATING) + 0.0001;
        BallResult five = scripted(overthrow, 0).fumble(runs(1), bowling, bowler, null, 1);
        assertEquals(5, five.runs());
        assertTrue(five.fumble().toTheRope());

        // Off a two there's no time for the ball to reach the rope, so it's one more
        BallResult three = scripted(1e-6).fumble(runs(2), bowling, bowler, null, 1);
        assertEquals(3, three.runs());
        assertEquals(Fumble.Kind.OVERTHROW, three.fumble().kind());
        assertFalse(three.fumble().toTheRope());

        Fumbling fumbling = Fumbling.seeded(new SplittableRandom(2));
        Team butterfingers = side(0);
        for (int i = 0; i < 20_000; i++) {
            for (int run = 0; run <= 2; run++) {
                BallResult ball = fumbling.fumble(runs(run), butterfingers, butterfingers.players().get(5), null, 2);
                assertTrue(ball.runs() != 4 && ball.runs() != 6, ball.toString());
            }
        }
    }

    @Test
    void aBallThatWentToAFielderIsTheirsToFumble() {
        Field field = FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.MEDIUM);
        FieldPlacement placement = FieldPlacement.of(field, bowling, bowler);
        Position position = field.positions().stream().filter(p -> placement.players().get(p) != null)
                .findFirst().orElseThrow();
        BallResult toThem = runs(0).withShot(new Shot(position.angle(), 40, false, position));

        BallResult ball = scripted(0).fumble(toThem, bowling, bowler, placement, 1);

        assertEquals(placement.players().get(position), ball.fumble().fielder());
        assertEquals(1, ball.runs());
        // A dot ball in the air isn't misfielded, and one into a gap has nobody to fumble it
        assertNull(scripted(0).fumble(runs(0).withShot(new Shot(position.angle(), 40, true, position)), bowling,
                bowler, placement, 1).fumble());
        assertNull(scripted(0).fumble(runs(0).withShot(new Shot(0, 40, false, null)), bowling, bowler, placement, 1)
                .fumble());
    }

    @Test
    void worseFieldersFumbleMoreAndTiredOnesMoreStill() {
        assertTrue(fumbles(side(40), 1) > fumbles(side(70), 1) * 1.5);
        assertTrue(fumbles(side(70), 1.2) > fumbles(side(70), 0.8) * 1.2);
        assertEquals(0, fumbles(side(100), 1.2));
    }

    private int fumbles(Team side, double errors) {
        Fumbling fumbling = Fumbling.seeded(new SplittableRandom(9));
        int fumbles = 0;
        for (int i = 0; i < 50_000; i++) {
            fumbles += fumbling.fumble(runs(1), side, side.players().get(5), null, errors).fumble() == null ? 0 : 1;
        }
        return fumbles;
    }

    @Test
    void aMatchFumblesTheSameWayEveryTime() {
        List<Integer> first = new ArrayList<>();
        List<Integer> second = new ArrayList<>();
        Fumbling one = Fumbling.forMatch(42);
        Fumbling other = Fumbling.forMatch(42);
        Team side = side(30);
        for (int i = 0; i < 5_000; i++) {
            first.add(one.fumble(runs(1), side, side.players().get(5), null, 1).runs());
            second.add(other.fumble(runs(1), side, side.players().get(5), null, 1).runs());
        }
        assertEquals(first, second);
    }

    @Test
    void anInningsWithFumblesScoresTheRunsTheyGiveAway() {
        BallCalculator singles = d -> new BallResult(1, false, d.batter(), null);
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(singles, Fielding.unseeded(),
                Umpiring.perfect(), Delivering.unseeded(), Strokeplay.unseeded(), Knocks.unseeded(),
                Fumbling.seeded(new SplittableRandom(4))));
        Innings innings = new Innings(side(0), batting, _ -> false, MatchType.TEST);
        Team fielders = innings.getBowlingTeam();
        int fumbled = 0;
        for (int over = 0; over < 40; over++) {
            calculator.calculateNextOver(innings, fielders.players().get(9 + over % 2), TestCaptains.COMPUTER,
                    PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL);
            fumbled += innings.getOvers().getLast().ballResults().stream()
                    .mapToInt(b -> b.fumble() == null ? 0 : b.fumble().runs()).sum();
        }

        assertTrue(fumbled > 0);
        assertEquals(240 + fumbled, innings.getRuns());
    }

    @Test
    void asCalibratedNothingIsFumbled() {
        BallCalculator singles = d -> new BallResult(1, false, d.batter(), null);
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(singles, Fielding.unseeded(),
                Umpiring.perfect(), Delivering.unseeded(), Strokeplay.unseeded(), Knocks.unseeded(), NEVER_DRAWN))
                .asCalibrated();
        Innings innings = new Innings(side(0), batting, _ -> false, MatchType.TEST);

        calculator.calculateNextOver(innings, innings.getBowlingTeam().players().get(9), TestCaptains.COMPUTER,
                PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL);

        assertEquals(6, innings.getRuns());
    }

    @Test
    void anOutfielderIsWhereverThePlacementPutsThemAwayFromTheBat() {
        List<Player> side = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            side.add(Players.player("Fielder " + i));
        }
        Team team = new Team(side, "fielders", 1);
        for (FieldPreset preset : FieldPreset.values()) {
            for (InningsPhase phase : InningsPhase.values()) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    FieldPlacement placement = FieldPlacement.of(preset.field(phase, style), team, side.getLast());
                    for (Player player : side) {
                        assertEquals(placement.positionOf(player).map(at -> at.depth() != Depth.CLOSE).orElse(false),
                                Fumbling.isOutfield(placement, player), preset + " " + phase + " " + style);
                    }
                }
            }
        }
    }
}
