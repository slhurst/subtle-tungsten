package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.ToIntFunction;

@Component
public class OverCalculator {

    private final BallCalculator ballCalculator;

    public OverCalculator(BallCalculator ballCalculator) {
        this.ballCalculator = ballCalculator;
    }

    /**
     * Bowls the rest of an over: until six legal balls have been bowled, so a wide or no-ball is bowled again.
     *
     * @param start the over so far, with a batter on strike
     * @return the finished over, or the part-over waiting for a batter
     */
    public Result bowl(PartOver start, Conditions conditions) {
        if (start.needsBatter()) {
            throw new IllegalArgumentException("A batter is needed on strike");
        }
        Player bowler = start.bowler();
        List<BallResult> balls = new ArrayList<>(start.balls());
        Deque<Player> waiting = new ArrayDeque<>(conditions.yetToBat());
        Player striker = start.striker();
        Player nonStriker = start.nonStriker();
        int runsInOver = 0;
        OptionalInt runsNeeded = conditions.runsNeeded();
        int legalBalls = Over.legalBalls(balls);
        while (legalBalls < 6) {
            BallResult ballResult = ballCalculator.calculateBall(bowler, striker, conditions.matchType(),
                    conditions.aggression().apply(striker), conditions.pitch(),
                    ballsFaced(striker, conditions, balls, start.balls().size()), conditions.ballAge(),
                    conditions.fatigue());
            ballResult = withFielder(ballResult, conditions.bowlingTeam(), bowler).withNonStriker(nonStriker);
            balls.add(ballResult);
            if (ballResult.isLegal()) {
                legalBalls++;
            }
            runsInOver += ballResult.runs();
            boolean won = runsNeeded.isPresent() && runsInOver >= runsNeeded.getAsInt();
            // The batters end up where the runs they completed leave them, even if one is then run out, and the new
            // batter takes the end of whoever is out. Other dismissals score no runs, so the new batter takes strike,
            // as the Laws have said they must after a catch since 2022.
            Player out = !ballResult.wicket() ? null : ballResult.nonStrikerOut() ? nonStriker : striker;
            if (ballResult.runsRun() % 2 == 1) {
                Player crossed = striker;
                striker = nonStriker;
                nonStriker = crossed;
            }
            if (out != null) {
                boolean stop = waiting.isEmpty() || (conditions.onWicket() == OnWicket.STOP && !won);
                Player newBatter = stop ? null : waiting.poll();
                if (out.equals(striker)) {
                    striker = newBatter;
                } else {
                    nonStriker = newBatter;
                }
                if (waiting.isEmpty() && newBatter == null) {
                    // All out, so there's nobody left to change ends at the end of the over
                    return new Result.Finished(new Over(bowler, ImmutableList.copyOf(balls), striker, nonStriker));
                }
                if (newBatter == null) {
                    return new Result.Stopped(new PartOver(bowler, ImmutableList.copyOf(balls), striker, nonStriker));
                }
            }
            if (won) {
                break;
            }
        }
        return new Result.Finished(new Over(bowler, ImmutableList.copyOf(balls), nonStriker, striker));
    }

    /**
     * @param bowledSoFar every ball of the over so far, including the {@code fromStart} that were bowled before
     *                    {@link #bowl} was called and so already counted by {@link Conditions#ballsFaced()}
     */
    private static int ballsFaced(Player batter, Conditions conditions, List<BallResult> bowledSoFar, int fromStart) {
        int thisCall = (int) bowledSoFar.subList(fromStart, bowledSoFar.size()).stream()
                .filter(b -> b.faced() && batter.equals(b.batter())).count();
        return conditions.ballsFaced().applyAsInt(batter) + thisCall;
    }

    /**
     * What an over is bowled under, apart from how far it has got.
     *
     * @param matchType   sets the odds of each ball
     * @param yetToBat    who comes in next when a wicket falls, in order
     * @param bowlingTeam where fielders for dismissals are picked from; if {@code null} no fielders are assigned
     * @param runsNeeded  the runs the batting side still needs to win, not counting those already scored in the over
     *                    so far, or empty if it isn't chasing. The over stops on the ball that gets them there
     * @param onWicket    what happens when a wicket falls
     * @param aggression  how each batter has been told to play
     * @param pitch       how the pitch is playing
     * @param ballsFaced  how many balls each batter has faced this innings up to the start of the (part-)over being
     *                    bowled, so how set they are
     * @param ballAge     how many overs old the ball is; the same for the whole over, as a new one is only taken
     *                    between overs
     * @param fatigue     the bowling rating points the bowler has lost to tiredness. It's the same for the whole over,
     *                    as tiredness only changes between overs
     */
    public record Conditions(MatchType matchType, List<Player> yetToBat, Team bowlingTeam, OptionalInt runsNeeded,
                             OnWicket onWicket, Function<Player, BattingAggression> aggression,
                             PitchAttributes pitch, ToIntFunction<Player> ballsFaced, int ballAge, double fatigue) {
        /**
         * Conditions for a fresh bowler with a new ball.
         */
        public Conditions(MatchType matchType, List<Player> yetToBat, Team bowlingTeam, OptionalInt runsNeeded,
                          OnWicket onWicket, Function<Player, BattingAggression> aggression,
                          PitchAttributes pitch, ToIntFunction<Player> ballsFaced) {
            this(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, aggression, pitch, ballsFaced, 0, 0);
        }

        public Conditions {
            Objects.requireNonNull(matchType, "matchType");
            yetToBat = List.copyOf(Objects.requireNonNull(yetToBat, "yetToBat"));
            Objects.requireNonNull(runsNeeded, "runsNeeded");
            Objects.requireNonNull(onWicket, "onWicket");
            Objects.requireNonNull(aggression, "aggression");
            Objects.requireNonNull(pitch, "pitch");
            Objects.requireNonNull(ballsFaced, "ballsFaced");
        }
    }

    /**
     * What happens when a wicket falls part way through an over.
     */
    public enum OnWicket {
        /** The first of {@link Conditions#yetToBat()} comes in and the over carries on */
        SEND_IN_NEXT,
        /**
         * The over stops so the next batter can be chosen. It doesn't stop if nobody is left to come in, or the
         * wicket fell on the ball that won the match
         */
        STOP
    }

    /**
     * Either a finished over, or one stopped part way through.
     */
    public sealed interface Result {
        /**
         * The over was bowled to its end, or until the match was won or the batting side was all out.
         */
        record Finished(Over over) implements Result {
        }

        /**
         * A wicket has stopped the over, which waits for the next batter.
         */
        record Stopped(PartOver partOver) implements Result {
        }
    }

    /**
     * Picks the fielder separately from the ball calculator, so it doesn't disturb its (seeded) random stream.
     * The wicketkeeper takes every stumping and a quarter of the catches. Bowlers can take catches (caught and bowled) but not stumpings.
     */
    private static BallResult withFielder(BallResult ballResult, Team bowlingTeam, Player bowler) {
        if (bowlingTeam == null || !ballResult.wicket() || ballResult.wicketType() == null || !ballResult.wicketType().fielderRequired) {
            return ballResult;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        WicketType type = ballResult.wicketType();
        Player keeper = bowlingTeam.wicketkeeper();
        if (keeper != null && (type == WicketType.STUMPED || (type == WicketType.CAUGHT && random.nextInt(4) == 0))) {
            return ballResult.withFielder(keeper);
        }
        List<Player> candidates = bowlingTeam.players().stream()
                .filter(p -> type != WicketType.STUMPED || !p.equals(bowler))
                .filter(p -> type != WicketType.CAUGHT || keeper == null || !p.equals(keeper))
                .toList();
        return ballResult.withFielder(candidates.get(random.nextInt(candidates.size())));
    }
}
