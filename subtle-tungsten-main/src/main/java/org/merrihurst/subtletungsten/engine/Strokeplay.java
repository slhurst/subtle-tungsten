package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.ShotZones;
import org.merrihurst.subtletungsten.engine.ball.WindOdds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Decides where the batter hits each ball. Before the ball is decided, it {@linkplain #aim aims} the shot at a
 * {@link Zone}, by the ball's line and length, so the ball calculator judges the field on the fielders there and the
 * fielder who catches or runs out is one of them. Once it's decided, it {@linkplain #place places} the shot: a four goes
 * through the zone past any fielder on the rope, a single to the fielder there, a catch to the catcher. Edges are the
 * exception: they go to the keeper and the close catchers wherever the shot was aimed.
 * <p>
 * Like {@link Delivering}, it draws from a generator of its own rather than the ball calculator's, so where a ball goes
 * doesn't change which numbers decide it.
 * <p>
 * Angles are measured from straight past the bowler, positive towards the off side and negative towards the leg side,
 * as a {@link Position}'s are.
 */
public final class Strokeplay {

    /** The zones, kept because {@code values()} copies them each time it is asked. */
    private static final Zone[] ZONES = Zone.values();

    /** The reach of a ball that gets to the rope. */
    static final int BOUNDARY = 100;

    /** How far either side of a fielder on the rope a four has to go to get past them. */
    static final int PAST_A_FIELDER = 6;

    /** How many times as often as usual a batter looking for gaps hits into one. */
    static final int GAP_PULL = 2;

    private final Supplier<RandomGenerator> random;

    private Strokeplay(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Strokeplay unseeded() {
        return new Strokeplay(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Strokeplay seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Strokeplay(() -> random);
    }

    /**
     * @param field   the field the ball is bowled to
     * @param reading what the batter makes of it, which may send them looking for its gaps (see {@link #gaps})
     * @return the zone the batter hits this ball into if they hit it cleanly, more often where its line and length
     * would send it (see {@link ShotZones#shots})
     */
    Zone aim(Trajectory trajectory, Player batter, Player bowler, Field field, FieldReading reading) {
        return aim(random.get(), gaps(ShotZones.shots(trajectory, batter.battingAttributes().hand(),
                bowler.bowlingAttributes().speedInMph()), field, reading));
    }

    /**
     * As {@link #aim(Trajectory, Player, Player, Field, FieldReading)}, for a ball bowled in a wind, which a batter
     * hitting in the air goes with (see {@link WindOdds#aimed}). A calm leaves the weights as they are, so the same
     * numbers are drawn as before the wind counted.
     */
    Zone aim(Trajectory trajectory, Field field, Delivery delivery) {
        int[] shots = ShotZones.shots(trajectory, delivery.batter().battingAttributes().hand(),
                delivery.bowler().bowlingAttributes().speedInMph());
        return aim(random.get(), WindOdds.aimed(gaps(shots, field, delivery.reading()), delivery));
    }

    /**
     * A batter working the singles looks for zones with nobody in the ring, and one hitting over the top for zones
     * with nobody on the rope. One hitting into the open side of a packed field looks for that side's zones. Either
     * hits {@link #GAP_PULL} times as often as usual into such a gap, which is what makes a gap worth leaving or
     * closing. Any other reading leaves the weights as they are, so the same numbers are drawn as without one.
     *
     * @param weights how often shots go to each zone, as {@link ShotZones#shots} gives them
     * @return the weights the batter aims by
     */
    static int[] gaps(int[] weights, Field field, FieldReading reading) {
        // Asked of each zone by name rather than through a predicate, as every ball is aimed. The weights are only
        // copied once there's a gap to aim at, so a reading that looks for none gives back the very same ones
        int[] aimed = weights;
        for (Zone zone : ZONES) {
            boolean gap = switch (reading) {
                case WORK_SINGLES -> isEmpty(field, zone, Depth.RING);
                case TAKE_ON -> isEmpty(field, zone, Depth.DEEP);
                // Straight is on neither side
                case INTO_THE_OFF_SIDE -> zone.from() > 0;
                case INTO_THE_LEG_SIDE -> zone.to() < 0;
                case NONE, SOFT_HANDS, HOOK, DUCK -> false;
            };
            if (gap) {
                if (aimed == weights) {
                    aimed = weights.clone();
                }
                aimed[zone.ordinal()] *= GAP_PULL;
            }
        }
        return aimed;
    }

    private static boolean isEmpty(Field field, Zone zone, Depth depth) {
        return field.count(zone, depth) == 0;
    }

    /**
     * @return where the ball went, now that it's decided, which may be {@link Shot#NOWHERE}
     */
    Shot place(BallResult ball, Zone towards, FieldPlacement placement, Player bowler, Player keeper) {
        return place(ball, towards, ShotKind.ORTHODOX, placement, bowler, keeper);
    }

    /**
     * As {@link #place(BallResult, Zone, FieldPlacement, Player, Player)}, for a ball played with that shot, which its
     * place says even if it went nowhere. A wide was never played at.
     */
    Shot place(BallResult ball, Zone towards, ShotKind kind, FieldPlacement placement, Player bowler,
               Player keeper) {
        Shot shot = place(random.get(), ball, towards, kind, placement, bowler, keeper);
        return ball.extra() == Extra.WIDE ? shot : shot.with(kind);
    }

    /**
     * @param weights how often shots go to each zone, in the order of {@link Zone}'s constants
     * @return one of the zones, picked by its weight
     */
    public static Zone aim(RandomGenerator random, int[] weights) {
        // Not a stream, as every landed ball is aimed
        int total = 0;
        for (int weight : weights) {
            total += weight;
        }
        if (total <= 0) {
            throw new IllegalArgumentException("Shots must go somewhere: " + Arrays.toString(weights));
        }
        int pick = random.nextInt(total);
        int i = 0;
        while (pick >= weights[i]) {
            pick -= weights[i];
            i++;
        }
        return ZONES[i];
    }

    /**
     * Where a ball saved before shots were went, made up as the engine would have placed it. It's drawn from the match,
     * innings, over and delivery numbers, so the same delivery always goes the same way, and none of the engine's
     * generators is drawn from. The page's ground picture and a moment's script both ask here, so they agree.
     *
     * @param matchId    the match it was bowled in
     * @param innings    which innings of the match it was, counting from 1
     * @param over       which over of the innings it was, counting from 1
     * @param delivery   its place among the over's deliveries, wides and no-balls included, counting from 1
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled
     * @param keeper     the fielding side's wicketkeeper, or {@code null} if it has none
     */
    public static Shot madeUp(long matchId, int innings, int over, int delivery, BallResult ball, Player bowler,
                              Player keeper, Trajectory trajectory, FieldPlacement placement) {
        SplittableRandom random = new SplittableRandom(((matchId * 31 + innings) * 1_009 + over) * 1_009 + delivery);
        int speed = bowler.bowlingAttributes().speedInMph();
        // Sixes mostly go in front of the wicket, which the engine finds by where its shots are aimed
        int[] weights = ball.batterRuns() >= 6
                ? ShotZones.sixes(trajectory, ball.batter().battingAttributes().hand(), speed)
                : ShotZones.shots(trajectory, ball.batter().battingAttributes().hand(), speed);
        return place(random, ball, aim(random, weights), placement, bowler, keeper);
    }

    /**
     * Where a ball went, given where it was aimed and what came of it. It's public so that the page can place a ball
     * saved before shots were, in the same way.
     *
     * @param towards   the zone the shot was aimed at
     * @param placement the field it was bowled to, and who was where
     * @param bowler    who bowled it, who may have caught it
     * @param keeper    the fielding side's wicketkeeper, or {@code null} if it has none
     * @return where the ball went, or {@link Shot#NOWHERE}: left alone, missed, an appeal for LBW or a catch behind,
     * or a dismissal at the stumps
     */
    public static Shot place(RandomGenerator random, BallResult ball, Zone towards, FieldPlacement placement,
                             Player bowler, Player keeper) {
        return place(random, ball, towards, ShotKind.ORTHODOX, placement, bowler, keeper);
    }

    private static Shot place(RandomGenerator random, BallResult ball, Zone towards, ShotKind kind,
                              FieldPlacement placement, Player bowler, Player keeper) {
        if (ball.wicket()) {
            return switch (ball.wicketType()) {
                case CAUGHT -> caught(random, ball.fielder(), towards, placement, bowler, keeper);
                case RUN_OUT -> {
                    Optional<Position> at = placement.positionOf(ball.fielder());
                    if (at.isPresent()) {
                        yield toFielder(random, at.get(), false);
                    }
                    yield new Shot(angleIn(random, towards), ball.runs() == 0 ? between(random, 15, 42)
                            : between(random, 45, 80), false, null);
                }
                // Bowled, LBW, stumped, hit wicket and the rest are out at the stumps, so the ball went nowhere
                case null, default -> Shot.NOWHERE;
            };
        }
        if (ball.missed() != null) {
            // A dropped catch goes where a taken one would; a missed stumping, like a taken one, goes nowhere
            return ball.missed().type() == WicketType.CAUGHT
                    ? caught(random, ball.missed().fielder(), towards, placement, bowler, keeper) : Shot.NOWHERE;
        }
        // An appeal turned down, or overturned, is for a ball that went to the pad or past the edge
        if (ball.appeal() != null) {
            return Shot.NOWHERE;
        }
        if (ball.extra() == Extra.WIDE || ball.extra() == Extra.BYE) {
            // It beats the bat on one side or the other, and the keeper stops it unless they run or it reaches the rope
            int angle = between(random, 150, 178) * (random.nextBoolean() ? 1 : -1);
            int run = ball.runsRun();
            int reach = run >= 4 ? BOUNDARY : run == 0 ? 18 : between(random, 28, 45);
            return new Shot(angle, reach, false, null);
        }
        if (ball.extra() == Extra.LEG_BYE) {
            // Off the pad, and so fine on the leg side whatever the batter meant to do
            int reach = ball.runs() >= 4 ? BOUNDARY : between(random, 20, 50);
            return new Shot(between(random, -160, -95), reach, false, null);
        }
        return offTheBat(random, ball.batterRuns(), ball.extra() == Extra.NO_BALL, towards, kind, placement);
    }

    private static Shot offTheBat(RandomGenerator random, int runs, boolean noBall, Zone towards,
                                  ShotKind kind, FieldPlacement placement) {
        // Half of the balls not scored off are left alone or missed
        if (runs == 0 && (noBall || random.nextBoolean())) {
            return Shot.NOWHERE;
        }
        if (runs >= 6) {
            return new Shot(angleIn(random, towards), between(random, 112, 125), true, null);
        }
        if (runs <= 1) {
            // A dot ball is stopped close in or in the ring, and a single goes to the ring or beyond
            Depth not = runs == 0 ? Depth.DEEP : Depth.CLOSE;
            List<Position> there = new ArrayList<>(Field.SIZE);
            for (Position position : placement.field().positions()) {
                if (position.zone() == towards && position.depth() != not) {
                    there.add(position);
                }
            }
            if (!there.isEmpty()) {
                return toFielder(random, there.get(random.nextInt(there.size())), false);
            }
        }
        if (runs == 4) {
            return new Shot(pastTheRope(random, towards, placement), BOUNDARY, random.nextInt(6) < loftedFours(kind), null);
        }
        int reach = switch (runs) {
            case 0 -> between(random, 8, 40);
            case 1 -> between(random, 35, 72);
            case 2 -> between(random, 58, 85);
            default -> between(random, 72, 95);
        };
        return new Shot(angleIn(random, towards), reach, false, null);
    }

    /**
     * @return how many in six of the fours hit with this shot go through the air for most of the way. A ramp is always
     * helped up over somebody
     */
    private static int loftedFours(ShotKind kind) {
        return switch (kind) {
            case ORTHODOX -> 1;
            case RAMP -> 6;
            case REVERSE_SWEEP -> 2;
            case SWITCH_HIT -> 3;
        };
    }

    /**
     * @return where a ball in the air went for this fielder to get to it
     */
    private static Shot caught(RandomGenerator random, Player fielder, Zone towards, FieldPlacement placement,
                               Player bowler, Player keeper) {
        if (keeper != null && keeper.equals(fielder)) {
            // Mostly off the outside edge
            int side = random.nextInt(5) == 0 ? -1 : 1;
            return new Shot(side * between(random, 166, 178), between(random, 16, 22), true, null);
        }
        if (bowler.equals(fielder)) {
            return new Shot(between(random, -6, 6), between(random, 15, 22), true, null);
        }
        Optional<Position> at = placement.positionOf(fielder);
        if (at.isPresent()) {
            return toFielder(random, at.get(), true);
        }
        int angle = angleIn(random, towards);
        // Catches fine on the off side are taken close in, by the slips and gully
        int reach = angle > 130 ? between(random, 24, 34) : between(random, 38, 88);
        return new Shot(angle, reach, true, null);
    }

    /**
     * @return a ball that went to the fielder there, give or take a step or two, but never out of their zone, so that
     * a ball to first slip isn't taken for one past the keeper
     */
    private static Shot toFielder(RandomGenerator random, Position position, boolean aerial) {
        Zone zone = position.zone();
        int angle = Math.clamp(position.angle() + between(random, -2, 2), zone.from(), zone.to());
        return new Shot(angle, reach(position) - between(random, 0, 3), aerial, position);
    }

    /**
     * @return an angle in the zone that keeps clear of the fielders on the rope there, if there's room
     */
    private static int pastTheRope(RandomGenerator random, Zone towards, FieldPlacement placement) {
        List<Position> positions = placement.field().positions();
        // The angles clear of everyone on the rope in the zone, in order, counted as they're found
        int[] clear = new int[towards.to() - towards.from() + 1];
        int found = 0;
        for (int angle = towards.from(); angle <= towards.to(); angle++) {
            boolean past = true;
            for (int i = 0; past && i < positions.size(); i++) {
                Position position = positions.get(i);
                past = position.zone() != towards || position.depth() != Depth.DEEP
                        || Math.abs(position.angle() - angle) > PAST_A_FIELDER;
            }
            if (past) {
                clear[found++] = angle;
            }
        }
        return found == 0 ? angleIn(random, towards) : clear[random.nextInt(found)];
    }

    /**
     * @return the positions in the field that cover the zone
     */
    static List<Position> in(FieldPlacement placement, Zone zone) {
        return placement.field().positions().stream().filter(p -> p.zone() == zone).toList();
    }

    /**
     * @return how far from the bat a fielder there stands, as a percentage of the way to the boundary, as a
     * {@link Shot}'s reach is. The slips and gully stand back, and the ring is inside the circle drawn
     */
    public static int reach(Position position) {
        return switch (position.depth()) {
            case CLOSE -> switch (position) {
                case FIRST_SLIP, SECOND_SLIP, THIRD_SLIP, FOURTH_SLIP, GULLY -> 28;
                case LEG_SLIP, LEG_GULLY -> 23;
                default -> 13;
            };
            case RING -> 40;
            case DEEP -> 90;
        };
    }

    private static int angleIn(RandomGenerator random, Zone zone) {
        return between(random, zone.from(), zone.to());
    }

    /**
     * @return a number from {@code from} to {@code to}, both included
     */
    private static int between(RandomGenerator random, int from, int to) {
        return random.nextInt(from, to + 1);
    }
}
