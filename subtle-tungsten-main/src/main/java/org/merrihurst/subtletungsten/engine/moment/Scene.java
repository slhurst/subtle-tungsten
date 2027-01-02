package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Optional;

/**
 * What a script shows after the ball reaches the batter. Each kind of ending is one of these, and the flight, the
 * figures, the cues and the cameras each say what they do for it, so a new kind is a new record here and the compiler
 * finds everywhere that has to know about it.
 */
sealed interface Scene {

    /** How close to the bat a catch behind square counts as off the edge rather than off the middle. */
    double EDGE_CARRY_M = 25;

    double LOWEST_EDGE_M = 0.45;
    double EDGE_HEIGHT_STEP_M = 0.12;
    int EDGE_HEIGHTS = 5;

    /** The ball hits the stumps. */
    record Bowled() implements Scene {
    }

    /** The ball hits the pad in front of the stumps, and the umpire gives it. */
    record Lbw() implements Scene {
    }

    /**
     * @param catcher the actor who catches it
     * @param hands   where it's caught
     * @param edge    whether it came off the edge, to the keeper or the catchers behind the bat, rather than off the
     *                middle to the field
     */
    record Caught(String catcher, Vec hands, boolean edge) implements Scene {
    }

    /**
     * @param six whether it cleared the rope
     */
    record Boundary(boolean six) implements Scene {
    }

    /**
     * The ball hits the pad where a review's ball-tracking has it, whatever the umpire and the review made of it.
     *
     * @param impact where it struck
     * @param offM   how far that is towards the striker's off side of middle
     */
    record Pad(Vec impact, double offM) implements Scene {
    }

    /**
     * The ball itself and whatever the batter did with it: left, missed, or played for less than a boundary.
     *
     * @param runs    how many the batters ran
     * @param fielder who fields it, or {@code null} for a ball the bat sent nowhere
     */
    record Played(int runs, String fielder) implements Scene {
    }

    /**
     * The striker goes down the pitch, is beaten, and the keeper has the ball with the striker out of their ground.
     *
     * @param taken whether the keeper took the bails off, rather than fumbling the chance
     */
    record Stumped(boolean taken) implements Scene {
    }

    /**
     * The batters run, and one of them is short of their ground when the wicket is broken.
     *
     * @param completed     the runs they finished first
     * @param nonStrikerOut whether it was the non-striker who was out
     * @param fielder       the actor who gathers the ball and throws it
     * @param breaker       the actor who takes the throw and breaks the wicket, or {@code null} for a direct hit
     * @param shortM        how far short of the crease the batter out is as the wicket is broken
     */
    record RunOut(int completed, boolean nonStrikerOut, String fielder, String breaker, double shortM)
            implements Scene {

        /**
         * @return whether the wicket broken is the striker's, which each run they finish swaps
         */
        boolean strikersEnd() {
            return (completed % 2 != 0) != nonStrikerOut;
        }

        /**
         * @return {@code +1} for the striker's end and {@code -1} for the bowler's, as the script's z axis has them
         */
        int endSign() {
            return strikersEnd() ? 1 : -1;
        }
    }

    /**
     * A catch that goes down.
     *
     * @param catcher the actor who drops it
     * @param hands   where it gets to them
     * @param edge    whether it came off the edge
     */
    record Dropped(String catcher, Vec hands, boolean edge) implements Scene {
    }

    /** The striker goes right back and treads on the stumps as the ball goes by. */
    record HitWicket() implements Scene {
    }

    /**
     * The ball hits the batter, who got no bat on it, and drops beside them. Where it hits is the script's
     * {@link Hurt}'s to say, as it is for a ball that hurt the batter and was hit as well, whose scene is the one
     * that any ball hit there has.
     */
    record Struck() implements Scene {
    }

    /** The most runs the batters are shown running, which is all the engine has them run. */
    int MOST_RUNS = 3;

    /** One run out in this many is a direct hit, when the scorecard doesn't say who broke the wicket. */
    int DIRECT_HIT_ONE_IN = 3;

    /**
     * @param shot where the ball went, as saved or made up
     * @return the scene for the ball, or empty if it's of a kind with no script (a ball not off the bat, or one of the
     * dismissals that aren't about the ball: obstructing the field, hitting it twice, retiring or being timed out) or
     * its shot can't be what its result says
     */
    static Optional<Scene> of(MomentBall ball, Shot shot, Cast cast, Outfield outfield) {
        BallResult result = ball.result();
        // Whatever else it was, a bye or a leg bye among them, a ball that hurt the batter without being hit is shown
        // hitting them
        if (shot.nowhere() && Hurt.blow(result, shot).isPresent()) {
            return Optional.of(new Struck());
        }
        if (result.missed() != null) {
            if (result.missed().type() == WicketType.STUMPED) {
                return shot.nowhere() ? Optional.of(new Stumped(false)) : Optional.empty();
            }
            Optional<Scene> chance = shot.nowhere() ? caughtBehindOnAppeal(ball, result.missed().fielder(), cast,
                    outfield) : Optional.of(caught(ball, result.missed().fielder(), shot, cast, outfield));
            return chance.map(scene -> {
                Caught caught = (Caught) scene;
                return new Dropped(caught.catcher(), caught.hands(), caught.edge());
            });
        }
        if (result.wicket()) {
            return switch (result.wicketType()) {
                case BOWLED -> shot.nowhere() ? Optional.of(new Bowled()) : Optional.empty();
                case LBW -> shot.nowhere() ? Optional.of(new Lbw()) : Optional.empty();
                case CAUGHT -> shot.nowhere() ? caughtBehindOnAppeal(ball, result.fielder(), cast, outfield)
                        : Optional.of(caught(ball, result.fielder(), shot, cast, outfield));
                case STUMPED -> shot.nowhere() ? Optional.of(new Stumped(true)) : Optional.empty();
                case HIT_WICKET -> shot.nowhere() ? Optional.of(new HitWicket()) : Optional.empty();
                case RUN_OUT -> shot.nowhere() || result.extra() != null ? Optional.empty()
                        : Optional.of(runOut(ball, shot, cast, outfield));
                case RETIRED_OUT, HIT_THE_BALL_TWICE, OBSTRUCTING_THE_FIELD, TIMED_OUT -> Optional.empty();
            };
        }
        if (result.extra() != null && result.extra() != Extra.NO_BALL) {
            return Optional.empty();
        }
        int runs = result.batterRuns();
        // A six has cleared the rope, so its shot must have; a four only has to get there
        if (runs == 6) {
            return shot.reach() > 100 ? Optional.of(new Boundary(true)) : Optional.empty();
        }
        if (runs == 4) {
            return shot.reach() >= 100 ? Optional.of(new Boundary(false)) : Optional.empty();
        }
        if (shot.nowhere()) {
            return Optional.of(new Played(0, null));
        }
        // The fielder the shot went to fields it, or whoever is nearest to where it was going
        String fielder = shot.fielder() != null && cast.has(shot.fielder().name()) ? shot.fielder().name()
                : cast.fieldersNearest(outfield.spot(shot.angle(), shot.reach())).getFirst();
        return Optional.of(new Played(Math.min(result.runsRun(), MOST_RUNS), fielder));
    }

    /**
     * A catch behind that the umpire had to decide is saved as going nowhere, as the appeals turned down are: it's a
     * thin edge that carries straight on to the keeper.
     */
    private static Optional<Scene> caughtBehindOnAppeal(MomentBall ball, Player fielder, Cast cast,
                                                        Outfield outfield) {
        BallResult result = ball.result();
        boolean keepers = ball.keeper() != null && ball.keeper().equals(fielder);
        if (!keepers && result.appeal() == null) {
            return Optional.empty();
        }
        Vec keeper = cast.place(Cast.KEEPER);
        Vec hands = new Vec(outfield.offSign() * 0.5, edgeHeight(ball), keeper.z());
        return Optional.of(new Caught(Cast.KEEPER, hands, true));
    }

    /**
     * @return how high an edge is taken. The engine doesn't model height, so it varies by the ball's numbers, from
     * shin to chest
     */
    private static double edgeHeight(MomentBall ball) {
        return LOWEST_EDGE_M + Math.floorMod(ball.numbers(), EDGE_HEIGHTS) * EDGE_HEIGHT_STEP_M;
    }

    /**
     * @param fielder who the scorecard says caught it, or put it down
     */
    private static Scene caught(MomentBall ball, Player fielder, Shot shot, Cast cast, Outfield outfield) {
        Vec bat = Outfield.bat();
        Vec spot = outfield.spot(shot.angle(), shot.reach());
        String catcher = catcher(ball, fielder, shot, cast, spot);
        boolean keeper = catcher.equals(Cast.KEEPER);
        double keeperZ = cast.place(Cast.KEEPER).z();
        if (keeper && spot.z() > bat.z() + 0.5) {
            // The keeper takes it where they stand, which to spin is much nearer than an edge carries to pace
            spot = bat.towards(spot, (keeperZ - bat.z()) / (spot.z() - bat.z()));
        }
        double carry = spot.groundDistanceTo(bat);
        boolean edge = keeper || (Math.abs(shot.angle()) > 100 && carry < EDGE_CARRY_M);
        double height = edge ? edgeHeight(ball) : carry < EDGE_CARRY_M ? 1.0 : 1.6;
        return new Caught(catcher, spot.atHeight(height), edge);
    }

    /**
     * @return who caught it: the fielder the shot went to, the keeper or bowler if the scorecard says it was them, and
     * otherwise whoever was nearest
     */
    private static String catcher(MomentBall ball, Player fielder, Shot shot, Cast cast, Vec spot) {
        if (shot.fielder() != null && cast.has(shot.fielder().name())) {
            return shot.fielder().name();
        }
        if (ball.keeper() != null && ball.keeper().equals(fielder)) {
            return Cast.KEEPER;
        }
        if (ball.bowler().equals(fielder)) {
            return Cast.BOWLER;
        }
        return placed(ball, fielder, cast).orElseGet(() -> cast.fieldersNearest(spot).getFirst());
    }

    /**
     * @return the actor for a player who has a place in the field
     */
    private static Optional<String> placed(MomentBall ball, Player fielder, Cast cast) {
        return ball.placement().players().entrySet().stream()
                .filter(placed -> placed.getValue().equals(fielder) && cast.has(placed.getKey().name()))
                .map(placed -> placed.getKey().name()).findFirst();
    }

    /**
     * The fielder the shot went to gathers it and throws. The wicket is broken by whoever is at that end, the keeper
     * or the bowler, unless the throw hits: which it does when the scorecard credits a fielder in the field and the
     * ball's numbers say so.
     */
    private static Scene runOut(MomentBall ball, Shot shot, Cast cast, Outfield outfield) {
        BallResult result = ball.result();
        Vec spot = outfield.spot(shot.angle(), shot.reach());
        String fielder = shot.fielder() != null && cast.has(shot.fielder().name()) ? shot.fielder().name()
                : placed(ball, result.fielder(), cast).orElseGet(() -> cast.fieldersNearest(spot).getFirst());
        // The engine doesn't say how close it was, so that varies by the ball's numbers. Even the closest leaves the
        // bat short of the crease at full stretch, which reaches well over a metre in front of the batter, or the
        // batter would look in
        double shortM = 1.5 + Math.floorMod(ball.numbers() / DIRECT_HIT_ONE_IN, 4) * 0.1;
        RunOut direct = new RunOut(Math.min(result.runs(), MOST_RUNS), result.nonStrikerOut(), fielder, null,
                shortM);
        boolean atTheStumps = ball.bowler().equals(result.fielder())
                || (ball.keeper() != null && ball.keeper().equals(result.fielder()));
        if (!atTheStumps && Math.floorMod(ball.numbers(), DIRECT_HIT_ONE_IN) == 0) {
            return direct;
        }
        return new RunOut(direct.completed(), direct.nonStrikerOut(), fielder,
                direct.strikersEnd() ? Cast.KEEPER : Cast.BOWLER, shortM);
    }
}
