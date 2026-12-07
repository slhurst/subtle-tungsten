package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Iterables;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Plays an innings on over by over. An {@link Innings} is mutable and this doesn't lock it, so a caller that might
 * share one between threads must hold the innings' lock (as {@code MatchService} does).
 */
@Component
public class InningsCalculator {

    private static final String DECIDE_REVIEW_FIRST = "Please decide whether to review first";
    private static final String NO_DECISION_WAITING = "There's no decision waiting";

    private final OverCalculator overCalculator;
    private final Captain captain;

    /**
     * Plays with the computer's captain going by the engine's rules of thumb.
     */
    public InningsCalculator(OverCalculator overCalculator) {
        this(overCalculator, new RulebookCaptain());
    }

    /**
     * @param captain decides, for the side bowling, when to take a new ball
     */
    @Autowired
    public InningsCalculator(OverCalculator overCalculator, Captain captain) {
        this.overCalculator = overCalculator;
        this.captain = captain;
    }

    /**
     * Bowls the next over on a {@link PitchAttributes#MIDWAY} pitch, with the computer's captain sending in a batter
     * whenever a wicket falls.
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler) {
        return calculateNextOver(innings, bowler, false);
    }

    /**
     * Bowls the next over on a {@link PitchAttributes#MIDWAY} pitch.
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler, boolean chooseBatters) {
        return calculateNextOver(innings, bowler, chooseBatters, PitchAttributes.MIDWAY);
    }

    /**
     * @param chooseBatters whether to stop the over when a wicket falls, so the batting side can choose who goes in
     *                      next with {@link #sendInBatter}. It doesn't stop when there's only one batter left to choose
     *                      from, or nobody needs to come in because the innings is over. Otherwise the computer's
     *                      captain chooses (see {@link BattingOrderCaptain})
     * @param pitch         how the pitch is playing. It's taken as the same for the whole over, as the match's pitch
     *                      only changes between overs
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler, boolean chooseBatters, PitchAttributes pitch) {
        return calculateNextOver(innings, bowler, chooseBatters, pitch, Workload.NONE);
    }

    /**
     * @param workload how much the bowling side has bowled, so how tired the bowler is
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler, boolean chooseBatters, PitchAttributes pitch,
                                         Workload workload) {
        return calculateNextOver(innings, bowler, chooseBatters, pitch, workload, Weather.NEUTRAL);
    }

    /**
     * @param weather the weather the over is bowled in (see {@code Match#weatherNow})
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler, boolean chooseBatters, PitchAttributes pitch,
                                         Workload workload, Weather weather) {
        return calculateNextOver(innings, bowler, chooseBatters, pitch, workload, weather, null);
    }

    /**
     * @param userSide the side whose reviews the user asks for, so the over stops for them with
     *                 {@link OverOutcome.NeedsReview}, or {@code null} if the computer's captain decides for both
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler, boolean chooseBatters, PitchAttributes pitch,
                                         Workload workload, Weather weather, Appeal.Side userSide) {
        return innings.getStatus() == InningsStatus.COMPLETE ? OverOutcome.COMPLETE
                : doOverCalculation(innings, bowler, chooseBatters, pitch, workload, weather, userSide);
    }

    /**
     * Sends in a batter after a wicket, then bowls the rest of the over, stopping again if another wicket falls.
     */
    public OverOutcome sendInBatter(Innings innings, Player batter) {
        return sendInBatter(innings, batter, null);
    }

    /**
     * Sends in a batter on a {@link PitchAttributes#MIDWAY} pitch.
     */
    public OverOutcome sendInBatter(Innings innings, Player batter, BattingAggression aggression) {
        return sendInBatter(innings, batter, aggression, PitchAttributes.MIDWAY);
    }

    /**
     * @param aggression how the new batter should play, or {@code null} to leave it as it was
     * @param pitch      how the pitch is playing for the rest of the over
     */
    public OverOutcome sendInBatter(Innings innings, Player batter, BattingAggression aggression,
                                    PitchAttributes pitch) {
        return sendInBatter(innings, batter, aggression, pitch, Workload.NONE);
    }

    /**
     * @param workload how much the bowling side has bowled, so how tired the bowler of the over is
     */
    public OverOutcome sendInBatter(Innings innings, Player batter, BattingAggression aggression,
                                    PitchAttributes pitch, Workload workload) {
        return sendInBatter(innings, batter, aggression, pitch, workload, Weather.NEUTRAL);
    }

    /**
     * @param weather the weather the rest of the over is bowled in
     */
    public OverOutcome sendInBatter(Innings innings, Player batter, BattingAggression aggression,
                                    PitchAttributes pitch, Workload workload, Weather weather) {
        return sendInBatter(innings, batter, aggression, pitch, workload, weather, null);
    }

    /**
     * @param userSide as for {@link #calculateNextOver}
     */
    public OverOutcome sendInBatter(Innings innings, Player batter, BattingAggression aggression,
                                    PitchAttributes pitch, Workload workload, Weather weather, Appeal.Side userSide) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null && partOver.awaitingReview()) {
            return rejected(DECIDE_REVIEW_FIRST);
        }
        if (partOver == null || !partOver.needsBatter()) {
            return rejected("No batter is needed at the moment");
        }
        if (!innings.yetToBat().contains(batter)) {
            return rejected(batter.name() + " can't come in! Please choose someone still to bat");
        }
        if (aggression != null) {
            innings.setAggression(batter, aggression);
        }
        return bowl(innings, partOver.withNewBatter(batter), true, pitch, workload, weather, userSide);
    }

    /**
     * Settles the review the over is waiting on, then bowls the rest of the over, unless that leaves a batter for the
     * user to choose.
     *
     * @param review   whether the user's side asks for a review
     * @param userSide the user's side. If it's the batting side, a wicket stops the over as in {@link #sendInBatter}
     * @param pitch    how the pitch is playing for the rest of the over
     */
    public OverOutcome decideReview(Innings innings, boolean review, Appeal.Side userSide, PitchAttributes pitch,
                                    Workload workload, Weather weather) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        if (partOver == null || !partOver.awaitingReview()) {
            return rejected("There's nothing to review at the moment");
        }
        PartOver decided = partOver.decideReview(review);
        boolean chooseBatters = userSide == Appeal.Side.BATTING;
        if (!decided.needsBatter()) {
            return bowl(innings, decided, chooseBatters, pitch, workload, weather, userSide);
        }
        List<Player> choices = innings.yetToBat(decided);
        if (choices.isEmpty()) {
            innings.addOver(new Over(decided.bowler(), decided.balls(), decided.striker(), decided.nonStriker()));
            return OverOutcome.COMPLETE;
        }
        if (chooseBatters && canChooseBatter(innings, decided, choices)) {
            innings.setPartOver(decided);
            return new OverOutcome.NeedsBatter(decided);
        }
        return bowl(innings, sendComputersBatter(innings, decided, choices, workload), chooseBatters, pitch, workload,
                weather, userSide);
    }

    /**
     * Lets the computer's captain make the decision the over is waiting on for the user's side, then goes on exactly
     * as if the user had made it: as {@link #decideReview} for a review, or as {@link #sendInBatter} for the next
     * batter, whose aggression is left as it was. The captain decides as it does for its own side, by
     * {@link ReviewRule} and {@link BattingOrderCaptain}, both of which work from the scorecard alone, so the decision
     * draws no random numbers and the balls after it are drawn as they would have been had the user chosen the same.
     *
     * @param userSide the user's side, which is the only one play ever waits for
     */
    public OverOutcome captainDecides(Innings innings, Appeal.Side userSide, PitchAttributes pitch, Workload workload,
                                      Weather weather) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null && partOver.awaitingReview()) {
            BallResult appealed = partOver.balls().getLast();
            // As OverCalculator judges it while bowling: the appeal's ball hasn't cost a review yet, and with nobody
            // left to come in, a wicket would end the innings
            boolean lastWicket = appealed.wicket() && innings.yetToBat(partOver).isEmpty();
            boolean review = ReviewRule.reviews(appealed.appeal().doubt(),
                    innings.reviewsLeft(appealed.appeal().reviewer(), partOver), lastWicket);
            return decideReview(innings, review, userSide, pitch, workload, weather);
        }
        if (partOver != null && partOver.needsBatter() && userSide == Appeal.Side.BATTING) {
            return sendInBatter(innings, BattingOrderCaptain.nextBatter(innings, partOver, workload), null, pitch,
                    workload, weather, userSide);
        }
        return rejected(NO_DECISION_WAITING);
    }

    /**
     * Sends someone in without asking the user: the {@linkplain BattingOrderCaptain computer's captain's} choice, or,
     * with nothing to choose, the next in the order.
     */
    private static PartOver sendComputersBatter(Innings innings, PartOver stopped, List<Player> choices,
                                                Workload workload) {
        return stopped.withNewBatter(canChooseBatter(innings, stopped, choices)
                ? BattingOrderCaptain.nextBatter(innings, stopped, workload) : choices.getFirst());
    }

    /**
     * @return whether it's worth stopping for the next batter to be chosen: there's more than one to choose from, and
     * the innings has a ball left for them to come in for
     */
    private static boolean canChooseBatter(Innings innings, PartOver stopped, List<Player> choices) {
        boolean lastBallOfInnings = stopped.legalBalls() == 6 && innings.getOvers().size() + 1 >= innings.getMaxOvers();
        return choices.size() > 1 && !lastBallOfInnings;
    }

    /**
     * Ends the innings by declaring.
     */
    public OverOutcome declare(Innings innings) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        if (!innings.canDeclare()) {
            return rejected("You can't declare now");
        }
        innings.declare();
        return OverOutcome.COMPLETE;
    }

    private OverOutcome doOverCalculation(Innings innings, Player bowler, boolean chooseBatters,
                                          PitchAttributes pitch, Workload workload, Weather weather,
                                          Appeal.Side userSide) {
        if (innings.getPartOver() != null) {
            return rejected(innings.getPartOver().awaitingReview() ? DECIDE_REVIEW_FIRST
                    : "Please choose the next batter first");
        }
        ImmutableList<Over> previousOvers = innings.getOvers();
        Over previousOver = previousOvers.isEmpty() ? null : previousOvers.getLast();
        Player previousBowler = previousOver == null ? null : previousOver.bowler();
        if (bowler.equals(previousBowler)) {
            return rejected(previousBowler.name() + " bowled the last over! Please choose someone else");
        }
        if (!innings.getBowlingTeam().players().contains(bowler)) {
            return rejected(bowler.name() + " isn't in the " + innings.getBowlingTeam().name() + " XI! Please choose someone else");
        }
        if (bowler.equals(innings.getBowlingTeam().wicketkeeper())) {
            return rejected(bowler.name() + " is the wicketkeeper and can't bowl! Please choose someone else");
        }
        if (innings.hasBowledOutAllowance(bowler)) {
            int allowance = innings.getMaxOversPerBowler();
            return rejected(bowler.name() + " has bowled their " + allowance + (allowance == 1 ? " over" : " overs")
                    + "! Please choose someone else");
        }
        return bowl(innings, PartOver.start(bowler, innings.nextStriker(), innings.nextNonStriker()), chooseBatters,
                pitch, workload, weather, userSide);
    }

    /**
     * Bowls on from {@code start}. The innings is only changed once the over has finished or stopped again, so if
     * anything goes wrong on the way, the part-over it had is kept.
     */
    private OverOutcome bowl(Innings innings, PartOver start, boolean chooseBatters, PitchAttributes pitch,
                             Workload workload, Weather weather, Appeal.Side userSide) {
        // The innings' overs don't include this one, so the bowler is as tired as when it started
        double fatigue = workload.ratingCost(start.bowler(), innings.getOvers());
        List<BallResult> ballsInFinishedOvers = innings.getOvers().stream().flatMap(o -> o.ballResults().stream()).toList();
        int runsInFinishedOvers = ballsInFinishedOvers.stream().mapToInt(BallResult::runs).sum();
        int oversBeforeBreak = workload.oversBeforeLatestBreak(innings.getOvers().size());
        PartOver state = start;
        while (true) {
            PartOver current = state;
            // Counting means going through the whole innings, so do it once per batter rather than once per ball
            Map<Player, BatterState> batters = new HashMap<>();
            int runsSoFar = runsInFinishedOvers + state.balls().stream().mapToInt(BallResult::runs).sum();
            OptionalInt runsNeeded = innings.getRunsToWin() == null ? OptionalInt.empty()
                    : OptionalInt.of(innings.getRunsToWin() - runsSoFar);
            OverCalculator.Result result = overCalculator.bowl(state, new OverCalculator.Conditions(innings.getMatchType(),
                    innings.yetToBat(state), innings.getBowlingTeam(), runsNeeded,
                    OverCalculator.OnWicket.STOP,
                    innings::getAggression, pitch,
                    batter -> batters.computeIfAbsent(batter, b -> batterState(innings, current, b, oversBeforeBreak)),
                    captain.takeNewBall(innings).age(), fatigue,
                    Pressure.of(Iterables.concat(ballsInFinishedOvers, current.balls())), weather,
                    InningsPhase.of(innings.getMatchType(), innings.getMaxOvers(), innings.getOvers().size()),
                    new OverCalculator.Reviews(innings.reviewsLeft(Appeal.Side.BATTING, current),
                            innings.reviewsLeft(Appeal.Side.BOWLING, current), userSide)));
            switch (result) {
                case OverCalculator.Result.Finished(Over over) -> {
                    innings.addOver(over);
                    return innings.getStatus() == InningsStatus.COMPLETE ? OverOutcome.COMPLETE : new OverOutcome.Bowled(over);
                }
                case OverCalculator.Result.UnderReview(PartOver underReview) -> {
                    innings.setPartOver(underReview);
                    return new OverOutcome.NeedsReview(underReview);
                }
                case OverCalculator.Result.Stopped(PartOver stopped) -> {
                    List<Player> choices = innings.yetToBat(stopped);
                    if (chooseBatters && canChooseBatter(innings, stopped, choices)) {
                        innings.setPartOver(stopped);
                        return new OverOutcome.NeedsBatter(stopped);
                    }
                    state = sendComputersBatter(innings, stopped, choices, workload);
                }
            }
        }
    }

    /**
     * @param oversBeforeBreak how many of the innings' overs had been bowled when the latest break fell, or 0 if none
     *                         has
     * @return where the batter's innings has got to, in the finished overs and {@code current}
     */
    static BatterState batterState(Innings innings, PartOver current, Player batter, int oversBeforeBreak) {
        List<List<BallResult>> overs = new ArrayList<>();
        innings.getOvers().forEach(o -> overs.add(o.ballResults()));
        overs.add(current.balls());
        BatterState state = BatterState.NEW;
        for (int i = 0; i < overs.size(); i++) {
            // Only the latest break matters, as each one starts the count again. One before the first over is no
            // break for the batters, who haven't faced a ball yet
            if (i == oversBeforeBreak && i > 0) {
                state = state.afterBreak();
            }
            for (BallResult ball : overs.get(i)) {
                if (batter.equals(ball.batter())) {
                    state = state.after(ball);
                }
            }
        }
        return state;
    }

    private static OverOutcome rejected(String reason) {
        return new OverOutcome.Rejected(reason);
    }
}
