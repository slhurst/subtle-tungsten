package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.ball.ShotZones;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;

/**
 * Makes up where each delivery went, for the page to draw. The engine doesn't model it, so it's worked out afterwards
 * from the match, innings, over and delivery numbers. The same delivery therefore always goes the same way, even after a
 * refresh, and the engine's random generators are never drawn from. A ball with a trajectory is more likely to go where
 * its line and length would send it.
 * <p>
 * It follows the field: a chance goes to the fielder who got to it, a four through a zone with nobody on the rope, a
 * single to a fielder in the ring or deep, and a dot ball that's hit to one close in or in the ring.
 * <p>
 * Angles here are measured from straight past the bowler, positive towards the off side and negative towards the leg
 * side, so they mean the same for either hand until they're turned into a bearing on the ground.
 */
final class ShotDirection {

    /** The reach of a ball that gets to the rope. */
    private static final int BOUNDARY = 100;

    private ShotDirection() {
    }

    /**
     * @param matchId  the match it was bowled in
     * @param innings  which innings of the match it was, counting from 1
     * @param over     which over of the innings it was, counting from 1
     * @param delivery its place among the over's deliveries, wides and no-balls included, counting from 1, so that a
     *                 ball bowled again doesn't repeat the one it replaces. It must be counted from the over's first
     *                 ball every time, or a delivery would move when asked about again
     * @param ball     what happened off it
     * @param bowler   who bowled it
     * @param keeper   the fielding side's wicketkeeper, or {@code null} if it has none
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled
     * @param placement  the field it was bowled to, and who was where
     * @return where the ball went, or {@code null} if it went nowhere: left alone, missed, or a dismissal at the stumps
     */
    static MatchState.Shot of(long matchId, int innings, int over, int delivery, BallResult ball, Player bowler,
                              Player keeper, Trajectory trajectory, FieldPlacement placement) {
        SplittableRandom random = new SplittableRandom(((matchId * 31 + innings) * 1_009 + over) * 1_009 + delivery);
        BattingHand hand = ball.batter().battingAttributes().hand();
        int speed = bowler.bowlingAttributes().speedInMph();
        int[] shots = ShotZones.shots(trajectory, hand, speed);
        if (ball.wicket()) {
            return wicket(random, hand, ball, bowler, keeper, shots, placement);
        }
        if (ball.missed() != null) {
            // A dropped catch goes where a taken one would; a missed stumping, like a taken one, goes nowhere
            return ball.missed().type() == WicketType.CAUGHT
                    ? catchingChance(random, hand, ball.missed().fielder(), bowler, keeper, shots, placement) : null;
        }
        // An appeal turned down, or overturned, is for a ball that went to the pad or past the edge
        if (ball.appeal() != null) {
            return null;
        }
        if (ball.extra() == Extra.WIDE || ball.extra() == Extra.BYE) {
            // It beats the bat on one side or the other, and the keeper stops it unless they run or it reaches the rope
            int angle = between(random, 150, 178) * (random.nextBoolean() ? 1 : -1);
            int run = ball.runsRun();
            int reach = run >= 4 ? BOUNDARY : run == 0 ? 18 : between(random, 28, 45);
            return shot(hand, angle, reach, false);
        }
        if (ball.extra() == Extra.LEG_BYE) {
            int reach = ball.runs() >= 4 ? BOUNDARY : between(random, 20, 50);
            return shot(hand, between(random, -160, -95), reach, false);
        }
        return offTheBat(random, hand, ball.batterRuns(), ball.extra() == Extra.NO_BALL, shots,
                ShotZones.sixes(trajectory, hand, speed), placement.field());
    }

    private static MatchState.Shot offTheBat(SplittableRandom random, BattingHand hand, int runs, boolean noBall,
                                             int[] shots, int[] sixes, Field field) {
        // Half of the balls not scored off are left alone or missed
        if (runs == 0 && (noBall || random.nextBoolean())) {
            return null;
        }
        if (runs >= 6) {
            return shot(hand, angle(random, sixes), between(random, 112, 125), true);
        }
        if (runs <= 1) {
            // A dot ball is cut off close in or in the ring, and a single goes to the ring or beyond
            Depth not = runs == 0 ? Depth.DEEP : Depth.CLOSE;
            List<Position> there = field.positions().stream().filter(p -> p.depth() != not).toList();
            if (!there.isEmpty()) {
                return toFielder(random, hand, pick(random, there, shots), false);
            }
        }
        int angle = angle(random, runs == 4 ? gaps(shots, field) : shots);
        int reach = switch (runs) {
            case 0 -> between(random, 8, 40);
            case 1 -> between(random, 35, 72);
            case 2 -> between(random, 58, 85);
            case 4 -> BOUNDARY;
            default -> between(random, 72, 95);
        };
        boolean lofted = runs == 4 && random.nextInt(6) == 0;
        return shot(hand, angle, reach, lofted);
    }

    /**
     * @return the weights of the zones with nobody on the rope, where a four can get through
     */
    private static int[] gaps(int[] shots, Field field) {
        int[] gaps = shots.clone();
        field.positions().stream().filter(p -> p.depth() == Depth.DEEP)
                .forEach(p -> gaps[p.zone().ordinal()] = 0);
        return Arrays.stream(gaps).sum() == 0 ? shots : gaps;
    }

    /**
     * @return one of the positions, more often one where more shots go
     */
    private static Position pick(SplittableRandom random, List<Position> positions, int[] shots) {
        int pick = random.nextInt(positions.stream().mapToInt(p -> shots[p.zone().ordinal()]).sum());
        int i = 0;
        while (pick >= shots[positions.get(i).zone().ordinal()]) {
            pick -= shots[positions.get(i).zone().ordinal()];
            i++;
        }
        return positions.get(i);
    }

    /**
     * @return a ball that went to the fielder there, give or take a step or two
     */
    private static MatchState.Shot toFielder(SplittableRandom random, BattingHand hand, Position position,
                                             boolean aerial) {
        int angle = position.angle() + between(random, -2, 2);
        int reach = FieldViews.reach(position) - between(random, 0, 3);
        return new MatchState.Shot(FieldViews.bearing(angle, hand), reach, aerial, position.label(), position.name());
    }

    private static MatchState.Shot wicket(SplittableRandom random, BattingHand hand, BallResult ball, Player bowler,
                                          Player keeper, int[] shots, FieldPlacement placement) {
        if (ball.wicketType() == null) {
            return null;
        }
        return switch (ball.wicketType()) {
            case CAUGHT -> catchingChance(random, hand, ball.fielder(), bowler, keeper, shots, placement);
            case RUN_OUT -> {
                Optional<Position> at = placement.positionOf(ball.fielder());
                if (at.isPresent()) {
                    yield toFielder(random, hand, at.get(), false);
                }
                int reach = ball.runs() == 0 ? between(random, 15, 42) : between(random, 45, 80);
                yield shot(hand, angle(random, shots), reach, false);
            }
            default -> null;
        };
    }

    /**
     * @return where a ball in the air went for this fielder to get to it
     */
    private static MatchState.Shot catchingChance(SplittableRandom random, BattingHand hand, Player fielder,
                                                  Player bowler, Player keeper,
                                                  int[] shots, FieldPlacement placement) {
        if (keeper != null && keeper.equals(fielder)) {
            // Mostly off the outside edge
            int side = random.nextInt(5) == 0 ? -1 : 1;
            return shot(hand, side * between(random, 166, 178), between(random, 16, 22), true);
        }
        if (bowler.equals(fielder)) {
            return shot(hand, between(random, -6, 6), between(random, 15, 22), true);
        }
        Optional<Position> at = placement.positionOf(fielder);
        if (at.isPresent()) {
            return toFielder(random, hand, at.get(), true);
        }
        int angle = angle(random, shots);
        // Catches fine on the off side are taken close in, by the slips and gully
        int reach = angle > 130 ? between(random, 24, 34) : between(random, 38, 88);
        return shot(hand, angle, reach, true);
    }

    private static int angle(SplittableRandom random, int[] weights) {
        int pick = random.nextInt(Arrays.stream(weights).sum());
        int i = 0;
        while (pick >= weights[i]) {
            pick -= weights[i];
            i++;
        }
        Zone zone = Zone.values()[i];
        return between(random, zone.from(), zone.to());
    }

    private static MatchState.Shot shot(BattingHand hand, int angle, int reach, boolean aerial) {
        return new MatchState.Shot(FieldViews.bearing(angle, hand), reach, aerial, region(angle, reach));
    }

    /**
     * @return what that part of the field is called
     */
    static String region(int angle, int reach) {
        int round = Math.abs(angle);
        boolean off = angle > 0;
        if (round <= 12) {
            return "straight";
        }
        if (round > 164) {
            return "behind the wicket";
        }
        if (round <= 35) {
            return off ? "mid-off" : "mid-on";
        }
        if (round <= 70) {
            return off ? "cover" : "midwicket";
        }
        if (!off) {
            return round <= 110 ? "square leg" : "fine leg";
        }
        if (round <= 100) {
            return "point";
        }
        if (round <= 130) {
            return "backward point";
        }
        return reach < 40 ? "the slips" : "third man";
    }

    /**
     * @return a number from {@code from} to {@code to}, both included
     */
    private static int between(SplittableRandom random, int from, int to) {
        return random.nextInt(from, to + 1);
    }
}
