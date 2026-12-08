package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;

/**
 * Makes up where each delivery went, for the page to draw. The engine doesn't model it, so it's worked out afterwards
 * from the match, innings, over and delivery numbers. The same delivery therefore always goes the same way, even after a
 * refresh, and the engine's random generators are never drawn from. A ball with a trajectory is more likely to go where
 * its line and length would send it.
 * <p>
 * Angles here are measured from straight past the bowler, positive towards the off side and negative towards the leg
 * side, so they mean the same for either hand until they're turned into a bearing on the ground.
 */
final class ShotDirection {

    /**
     * A slice of the field between two angles on one side of the wicket.
     *
     * @param weight    how often a shot goes there, relative to the other zones
     * @param sixWeight likewise for a six, which mostly goes in front of the wicket
     */
    private record Zone(int from, int to, int weight, int sixWeight) {
    }

    private static final Zone[] ZONES = {
            new Zone(-12, 12, 12, 18),
            new Zone(13, 35, 12, 12),
            new Zone(36, 70, 18, 8),
            new Zone(71, 100, 10, 3),
            new Zone(101, 130, 6, 1),
            new Zone(131, 164, 8, 3),
            new Zone(-35, -13, 12, 14),
            new Zone(-70, -36, 18, 25),
            new Zone(-110, -71, 12, 12),
            new Zone(-164, -111, 10, 4)
    };

    /*
     * How much more or less often a shot goes to each zone, in the order of ZONES, for the line and length of the ball.
     * They're in tenths, so 10 leaves a zone as it was. Straight balls are played straight, wide ones are hit to the
     * side they're on, full ones are driven and short ones cut and pulled.
     */
    private static final int[] DOWN_LEG = {3, 2, 1, 1, 1, 1, 8, 15, 25, 30};
    private static final int[] ON_THE_PADS = {8, 6, 3, 2, 2, 3, 15, 18, 18, 20};
    private static final int[] AT_THE_STUMPS = {14, 12, 8, 6, 6, 8, 13, 13, 10, 10};
    private static final int[] IN_THE_CHANNEL = {10, 13, 15, 13, 13, 15, 7, 6, 4, 3};
    private static final int[] WIDE_OF_OFF = {4, 8, 20, 25, 22, 18, 2, 2, 1, 1};

    private static final int[] FULL_TOSS = {12, 12, 12, 5, 4, 4, 12, 18, 12, 6};
    private static final int[] YORKER = {15, 12, 6, 4, 6, 12, 12, 8, 8, 15};
    private static final int[] FULL = {16, 16, 15, 7, 6, 8, 14, 11, 7, 7};
    private static final int[] GOOD = {10, 10, 10, 10, 10, 10, 10, 10, 10, 10};
    private static final int[] BACK_OF_LENGTH = {7, 8, 10, 15, 14, 12, 8, 11, 14, 12};
    private static final int[] SHORT = {3, 3, 5, 18, 15, 15, 4, 18, 22, 18};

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
     * @return where the ball went, or {@code null} if it went nowhere: left alone, missed, or a dismissal at the stumps
     */
    static MatchState.Shot of(long matchId, int innings, int over, int delivery, BallResult ball, Player bowler,
                              Player keeper, Trajectory trajectory) {
        SplittableRandom random = new SplittableRandom(((matchId * 31 + innings) * 1_009 + over) * 1_009 + delivery);
        BattingHand hand = ball.batter().battingAttributes().hand();
        int[] weights = trajectory == null ? null : weights(trajectory, hand, bowler);
        ToIntFunction<Zone> shots = weighted(Zone::weight, weights);
        if (ball.wicket()) {
            return wicket(random, hand, ball, bowler, keeper, shots);
        }
        if (ball.missed() != null) {
            // A dropped catch goes where a taken one would; a missed stumping, like a taken one, goes nowhere
            return ball.missed().type() == WicketType.CAUGHT
                    ? catchingChance(random, hand, ball.missed().fielder(), bowler, keeper, shots) : null;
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
                weighted(Zone::sixWeight, weights));
    }

    /**
     * @return what to multiply each zone's weight by for a ball that landed where this one did
     */
    private static int[] weights(Trajectory trajectory, BattingHand hand, Player bowler) {
        int[] line = switch (Line.of(trajectory.landed(), hand)) {
            case WIDE_DOWN_LEG -> DOWN_LEG;
            case LEG -> ON_THE_PADS;
            case STUMPS -> AT_THE_STUMPS;
            case OFF_CHANNEL -> IN_THE_CHANNEL;
            case WIDE_OUTSIDE_OFF -> WIDE_OF_OFF;
        };
        int[] length = switch (Length.of(trajectory.landed(), bowler.bowlingAttributes().speedInMph())) {
            case FULL_TOSS -> FULL_TOSS;
            case YORKER -> YORKER;
            case FULL -> FULL;
            case GOOD -> GOOD;
            case BACK_OF_LENGTH -> BACK_OF_LENGTH;
            case SHORT -> SHORT;
        };
        return IntStream.range(0, ZONES.length).map(i -> line[i] * length[i]).toArray();
    }

    /**
     * @return the weight of each zone, multiplied by the ball's weights if it has any
     */
    private static ToIntFunction<Zone> weighted(ToIntFunction<Zone> weight, int[] weights) {
        if (weights == null) {
            return weight;
        }
        // Zones are all different, so each is found at its own place
        return zone -> weight.applyAsInt(zone) * weights[Arrays.asList(ZONES).indexOf(zone)];
    }

    private static MatchState.Shot offTheBat(SplittableRandom random, BattingHand hand, int runs, boolean noBall,
                                             ToIntFunction<Zone> shots, ToIntFunction<Zone> sixes) {
        // Half of the balls not scored off are left alone or missed
        if (runs == 0 && (noBall || random.nextBoolean())) {
            return null;
        }
        if (runs >= 6) {
            return shot(hand, angle(random, sixes), between(random, 112, 125), true);
        }
        int angle = angle(random, shots);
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

    private static MatchState.Shot wicket(SplittableRandom random, BattingHand hand, BallResult ball, Player bowler,
                                          Player keeper, ToIntFunction<Zone> shots) {
        return switch (ball.wicketType()) {
            case CAUGHT -> catchingChance(random, hand, ball.fielder(), bowler, keeper, shots);
            case RUN_OUT -> {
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
                                                  ToIntFunction<Zone> shots) {
        if (keeper != null && keeper.equals(fielder)) {
            // Mostly off the outside edge
            int side = random.nextInt(5) == 0 ? -1 : 1;
            return shot(hand, side * between(random, 166, 178), between(random, 16, 22), true);
        }
        if (bowler.equals(fielder)) {
            return shot(hand, between(random, -6, 6), between(random, 15, 22), true);
        }
        int angle = angle(random, shots);
        // Catches fine on the off side are taken close in, by the slips and gully
        int reach = angle > 130 ? between(random, 24, 34) : between(random, 38, 88);
        return shot(hand, angle, reach, true);
    }

    private static int angle(SplittableRandom random, ToIntFunction<Zone> weight) {
        int pick = random.nextInt(Arrays.stream(ZONES).mapToInt(weight).sum());
        int i = 0;
        while (pick >= weight.applyAsInt(ZONES[i])) {
            pick -= weight.applyAsInt(ZONES[i]);
            i++;
        }
        return between(random, ZONES[i].from(), ZONES[i].to());
    }

    private static MatchState.Shot shot(BattingHand hand, int angle, int reach, boolean aerial) {
        // A right-hander's off side is on the right as seen from behind them, and a left-hander's on the left
        int bearing = Math.floorMod(hand == BattingHand.LEFT ? -angle : angle, 360);
        return new MatchState.Shot(bearing, reach, aerial, region(angle, reach));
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
