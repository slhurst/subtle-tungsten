package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.Function;

@Component
public class OverCalculator {

    private final BallCalculator ballCalculator;
    private final Fielding fielding;
    private final Umpiring umpiring;

    /**
     * Fields with {@link Fielding#unseeded()}, under a {@linkplain Umpiring#perfect() perfect} umpire.
     */
    public OverCalculator(BallCalculator ballCalculator) {
        this(ballCalculator, Fielding.unseeded());
    }

    /**
     * Plays under a {@linkplain Umpiring#perfect() perfect} umpire.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding) {
        this(ballCalculator, fielding, Umpiring.perfect());
    }

    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring) {
        this.ballCalculator = ballCalculator;
        this.fielding = fielding;
        this.umpiring = umpiring;
    }

    /**
     * The app's: unseeded fielding, and an umpire who makes mistakes unless that's switched off, as it is for tests
     * that play the whole app, so that chance doesn't stop them for a review.
     */
    @Autowired
    public OverCalculator(BallCalculator ballCalculator,
                          @Value("${subtletungsten.umpiring-errors:true}") boolean umpiringErrors) {
        this(ballCalculator, Fielding.unseeded(), umpiringErrors ? Umpiring.unseeded() : Umpiring.perfect());
    }

    /**
     * Bowls the rest of an over: until six legal balls have been bowled, so a wide or no-ball is bowled again.
     *
     * @param start the over so far, with a batter on strike
     * @return the finished over, or the part-over waiting for a batter or a review
     */
    public Result bowl(PartOver start, Conditions conditions) {
        if (start.awaitingReview()) {
            throw new IllegalArgumentException("A review is waiting to be decided");
        }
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
        Pressure pressure = conditions.pressure();
        int keeping = keeping(conditions.bowlingTeam());
        while (legalBalls < 6) {
            BallResult ballResult = ballCalculator.calculateBall(conditions.delivery(bowler, striker,
                    nonStriker, batterState(striker, conditions, balls, start.balls().size()), keeping, pressure));
            ballResult = fielding.field(ballResult, conditions.bowlingTeam(), bowler);
            ballResult = umpiring.umpire(ballResult, conditions.bowlingTeam(), conditions.matchType())
                    .withNonStriker(nonStriker);
            if (ballResult.awaitingReview()) {
                ballResult = review(ballResult, conditions, balls.subList(start.balls().size(), balls.size()),
                        waiting.isEmpty());
            }
            balls.add(ballResult);
            if (ballResult.awaitingReview()) {
                // Nobody comes in until it's decided, even if the wicket would end the innings
                return new Result.UnderReview(new PartOver(bowler, ImmutableList.copyOf(balls),
                        ballResult.wicket() ? null : striker, nonStriker));
            }
            // After fielding, so a dropped catch counts as the dot ball it is
            pressure = pressure.after(ballResult);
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
     * Decides an appeal, unless it's the user's to decide, in which case it's left waiting for them.
     *
     * @param bowledSinceStart the balls bowled since {@link #bowl} was called, whose lost reviews
     *                         {@link Conditions#reviews()} doesn't count yet
     * @param nobodyWaiting    whether a wicket would end the innings
     */
    private static BallResult review(BallResult ball, Conditions conditions, List<BallResult> bowledSinceStart,
                                     boolean nobodyWaiting) {
        Appeal appeal = ball.appeal();
        Appeal.Side side = appeal.reviewer();
        int left = conditions.reviews().left(side) - Appeal.reviewsLost(bowledSinceStart, side);
        if (left <= 0) {
            return ball.decideReview(false);
        }
        if (side == conditions.reviews().userSide()) {
            return ball;
        }
        return ball.decideReview(ReviewRule.reviews(appeal.doubt(), left, ball.wicket() && nobodyWaiting));
    }

    /**
     * @param bowledSoFar every ball of the over so far, including the {@code fromStart} that were bowled before
     *                    {@link #bowl} was called and so already counted by {@link Conditions#batters()}
     */
    private static BatterState batterState(Player batter, Conditions conditions, List<BallResult> bowledSoFar,
                                           int fromStart) {
        BatterState state = conditions.batters().apply(batter);
        for (BallResult ball : bowledSoFar.subList(fromStart, bowledSoFar.size())) {
            if (batter.equals(ball.batter())) {
                state = state.after(ball);
            }
        }
        return state;
    }

    /**
     * What an over is bowled under, apart from how far it has got.
     *
     * @param matchType   sets the odds of each ball
     * @param yetToBat    who comes in next when a wicket falls, in order
     * @param bowlingTeam where fielders for dismissals are picked from, and whose keeper decides how many byes get
     *                    through; if {@code null} no fielders are assigned, no chances are missed and the keeping is
     *                    average
     * @param runsNeeded  the runs the batting side still needs to win, not counting those already scored in the over
     *                    so far, or empty if it isn't chasing. The over stops on the ball that gets them there
     * @param onWicket    what happens when a wicket falls
     * @param aggression  how each batter has been told to play
     * @param pitch       how the pitch is playing
     * @param batters     where each batter's innings had got to at the start of the (part-)over being bowled, so how
     *                    set, tired and nervous they are
     * @param ballAge     how many overs old the ball is; the same for the whole over, as a new one is only taken
     *                    between overs
     * @param fatigue     the bowling rating points the bowler has lost to tiredness. It's the same for the whole over,
     *                    as tiredness only changes between overs
     * @param pressure    the pressure on the batting side at the start of the (part-)over being bowled, like
     *                    {@code batters}; it's carried on ball by ball from there
     * @param weather     the weather the over is bowled in. It's the same for the whole over, as the day and the
     *                    innings, which decide it, only change between overs
     * @param phase       the phase of the innings the over is bowled in, which sets the field
     * @param reviews     the reviews each side had left at the start of the (part-)over being bowled, and whose are the
     *                    user's to ask for
     */
    public record Conditions(MatchType matchType, List<Player> yetToBat, Team bowlingTeam, OptionalInt runsNeeded,
                             OnWicket onWicket, Function<Player, BattingAggression> aggression,
                             PitchAttributes pitch, Function<Player, BatterState> batters, int ballAge, double fatigue,
                             Pressure pressure, Weather weather, InningsPhase phase, Reviews reviews) {
        /**
         * Conditions for a fresh bowler with a new ball, at the start of an innings with no pressure on the batting
         * side, in {@link Weather#NEUTRAL} weather and outside any phase of the innings, so with the field set as in
         * a Test, and with no reviews. The {@code with} methods change one thing from there.
         */
        public static Conditions of(MatchType matchType, List<Player> yetToBat, Team bowlingTeam,
                                    OptionalInt runsNeeded, OnWicket onWicket,
                                    Function<Player, BattingAggression> aggression, PitchAttributes pitch,
                                    Function<Player, BatterState> batters) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, aggression, pitch, batters,
                    0, 0, Pressure.NONE, Weather.NEUTRAL, InningsPhase.NONE, Reviews.NONE);
        }

        public Conditions withBallAge(int ballAge) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, aggression, pitch, batters,
                    ballAge, fatigue, pressure, weather, phase, reviews);
        }

        public Conditions withPhase(InningsPhase phase) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, aggression, pitch, batters,
                    ballAge, fatigue, pressure, weather, phase, reviews);
        }

        public Conditions withReviews(Reviews reviews) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, aggression, pitch, batters,
                    ballAge, fatigue, pressure, weather, phase, reviews);
        }

        /**
         * The ball the {@code striker} faces next, which differs from the others of the over only in who is at which
         * end, what the striker's innings has come to and the pressure.
         */
        Delivery delivery(Player bowler, Player striker, Player nonStriker, BatterState batterState, int keeping,
                          Pressure pressure) {
            return new Delivery(bowler, striker, matchType, aggression.apply(striker), pitch, batterState, ballAge,
                    fatigue, keeping, pressure, weather, phase, nonStriker);
        }

        public Conditions {
            Objects.requireNonNull(matchType, "matchType");
            yetToBat = List.copyOf(Objects.requireNonNull(yetToBat, "yetToBat"));
            Objects.requireNonNull(runsNeeded, "runsNeeded");
            Objects.requireNonNull(onWicket, "onWicket");
            Objects.requireNonNull(aggression, "aggression");
            Objects.requireNonNull(pitch, "pitch");
            Objects.requireNonNull(batters, "batters");
            Objects.requireNonNull(pressure, "pressure");
            Objects.requireNonNull(weather, "weather");
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(reviews, "reviews");
        }
    }

    /**
     * The reviews to be had.
     *
     * @param batting  how many the batting side has left
     * @param bowling  how many the bowling side has left
     * @param userSide the side whose reviews the user asks for, so the over stops for them, or {@code null} if the
     *                 computer's captain decides for both
     */
    public record Reviews(int batting, int bowling, Appeal.Side userSide) {
        public static final Reviews NONE = new Reviews(0, 0, null);

        int left(Appeal.Side side) {
            return side == Appeal.Side.BATTING ? batting : bowling;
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
     * Either a finished over, or one stopped part way through, for a batter or a review.
     */
    public sealed interface Result {
        /**
         * The over has stopped for the user to decide whether to review its last ball.
         */
        record UnderReview(PartOver partOver) implements Result {
        }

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
     * @return the keeping rating of the bowling side's wicketkeeper, or an average one's if there's no side or no
     * keeper to say
     */
    private static int keeping(Team bowlingTeam) {
        Player keeper = bowlingTeam == null ? null : bowlingTeam.wicketkeeper();
        return keeper == null ? FieldingAttributes.AVERAGE_RATING : keeper.fielding().keeping();
    }
}
