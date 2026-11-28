package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

@Component
public class OverCalculator {

    private final BallCalculator ballCalculator;

    public OverCalculator(BallCalculator ballCalculator) {
        this.ballCalculator = ballCalculator;
    }

    public Over calculateOver(Team battingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType) {
        return calculateOver(battingTeam, null, bowler, firstBatter, otherBatter, matchType, null);
    }

    public Over calculateOver(Team battingTeam, Team bowlingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType) {
        return calculateOver(battingTeam, bowlingTeam, bowler, firstBatter, otherBatter, matchType, null);
    }

    /**
     * Bowls a whole over. When a wicket falls the next batter in the order comes in.
     *
     * @param bowlingTeam where fielders for dismissals are picked from; if {@code null} no fielders are assigned
     * @param runsNeeded  the runs the batting side still needs to win, or {@code null} if it isn't chasing. The over
     *                    stops on the ball that gets them there
     */
    public Over calculateOver(Team battingTeam, Team bowlingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType, Integer runsNeeded) {
        // Whoever is lower in the order of the two batters in, everyone below them is still to come
        int lowest = Math.max(battingTeam.players().indexOf(firstBatter), battingTeam.players().indexOf(otherBatter));
        List<Player> yetToBat = battingTeam.players().subList(lowest + 1, battingTeam.players().size());
        return bowl(bowlingTeam, PartOver.start(bowler, firstBatter, otherBatter), matchType, runsNeeded, yetToBat, false).over();
    }

    /**
     * Bowls the rest of an over.
     *
     * @param start          the over so far, with a batter on strike
     * @param runsNeeded     the runs the batting side still needs to win, not counting those already scored in
     *                       {@code start}, or {@code null} if it isn't chasing. The over stops on the ball that gets them there
     * @param yetToBat       who comes in next when a wicket falls, in order
     * @param stopAtWicket   whether to stop the over when a wicket falls, so the next batter can be chosen, rather than
     *                       sending in the first of {@code yetToBat}. It doesn't stop if nobody is left to come in, or
     *                       the wicket fell on the ball that won the match
     * @return the finished over, or the part-over waiting for a batter
     */
    public Result bowl(Team bowlingTeam, PartOver start, MatchType matchType, Integer runsNeeded, List<Player> yetToBat, boolean stopAtWicket) {
        return bowl(bowlingTeam, start, matchType, runsNeeded, yetToBat, stopAtWicket, p -> BattingAggression.NEUTRAL);
    }

    /**
     * Like {@link #bowl(Team, PartOver, MatchType, Integer, List, boolean)}, with each batter playing as told.
     *
     * @param aggression how each batter has been told to play
     */
    public Result bowl(Team bowlingTeam, PartOver start, MatchType matchType, Integer runsNeeded, List<Player> yetToBat,
                       boolean stopAtWicket, Function<Player, BattingAggression> aggression) {
        if (start.needsBatter()) {
            throw new IllegalArgumentException("A batter is needed on strike");
        }
        Player bowler = start.bowler();
        List<BallResult> balls = new ArrayList<>(start.balls());
        Deque<Player> waiting = new ArrayDeque<>(yetToBat);
        Player striker = start.striker();
        Player nonStriker = start.nonStriker();
        int runsInOver = 0;
        while (balls.size() < 6) {
            BallResult ballResult = ballCalculator.calculateBall(bowler, striker, matchType, aggression.apply(striker));
            ballResult = withFielder(ballResult, bowlingTeam, bowler);
            balls.add(ballResult);
            runsInOver += ballResult.runs();
            boolean won = runsNeeded != null && runsInOver >= runsNeeded;
            // The striker is always the one out, and the batters never cross on a wicket ball.
            // TODO: model run outs (runs completed first, either batter out) and crossing while out caught (#45)
            if (ballResult.wicket()) {
                if (waiting.isEmpty()) {
                    return Result.of(new Over(bowler, ImmutableList.copyOf(balls), null, nonStriker));
                }
                if (stopAtWicket && !won) {
                    return Result.of(new PartOver(bowler, ImmutableList.copyOf(balls), null, nonStriker));
                }
                striker = waiting.poll();
            } else if (ballResult.runs() % 2 == 1) {
                Player crossed = striker;
                striker = nonStriker;
                nonStriker = crossed;
            }
            if (won) {
                break;
            }
        }
        return Result.of(new Over(bowler, ImmutableList.copyOf(balls), nonStriker, striker));
    }

    /**
     * Either a finished over, or one stopped part way through.
     */
    public record Result(Over over, PartOver partOver) {
        static Result of(Over over) {
            return new Result(over, null);
        }

        static Result of(PartOver partOver) {
            return new Result(null, partOver);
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
