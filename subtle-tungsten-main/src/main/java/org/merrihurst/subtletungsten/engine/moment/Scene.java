package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.field.Shot;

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

    /** The ball itself and whatever the batter did with it: left, missed, or played for less than a boundary. */
    record Played() implements Scene {
    }

    /**
     * @param shot where the ball went, as saved or made up
     * @return the scene for the ball, or empty if it's of a kind with no script yet (a run out, a stumping, a chance
     * put down, a ball not off the bat) or its shot can't be what its result says
     */
    static Optional<Scene> of(MomentBall ball, Shot shot, Cast cast, Outfield outfield) {
        BallResult result = ball.result();
        if (result.missed() != null) {
            return Optional.empty();
        }
        if (result.wicket()) {
            return switch (result.wicketType()) {
                case BOWLED -> shot.nowhere() ? Optional.of(new Bowled()) : Optional.empty();
                case LBW -> shot.nowhere() ? Optional.of(new Lbw()) : Optional.empty();
                case CAUGHT -> shot.nowhere() ? caughtBehindOnAppeal(ball, cast, outfield)
                        : Optional.of(caught(ball, shot, cast, outfield));
                default -> Optional.empty();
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
        return Optional.of(new Played());
    }

    /**
     * A catch behind that the umpire had to decide is saved as going nowhere, as the appeals turned down are: it's a
     * thin edge that carries straight on to the keeper.
     */
    private static Optional<Scene> caughtBehindOnAppeal(MomentBall ball, Cast cast, Outfield outfield) {
        BallResult result = ball.result();
        boolean keepers = ball.keeper() != null && ball.keeper().equals(result.fielder());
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

    private static Scene caught(MomentBall ball, Shot shot, Cast cast, Outfield outfield) {
        Vec bat = Outfield.bat();
        Vec spot = outfield.spot(shot.angle(), shot.reach());
        String catcher = catcher(ball, shot, cast, spot);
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
    private static String catcher(MomentBall ball, Shot shot, Cast cast, Vec spot) {
        if (shot.fielder() != null && cast.has(shot.fielder().name())) {
            return shot.fielder().name();
        }
        BallResult result = ball.result();
        if (ball.keeper() != null && ball.keeper().equals(result.fielder())) {
            return Cast.KEEPER;
        }
        if (ball.bowler().equals(result.fielder())) {
            return Cast.BOWLER;
        }
        return ball.placement().players().entrySet().stream()
                .filter(placed -> placed.getValue().equals(result.fielder()) && cast.has(placed.getKey().name()))
                .map(placed -> placed.getKey().name()).findFirst()
                .orElseGet(() -> cast.fieldersNearest(spot).getFirst());
    }
}
