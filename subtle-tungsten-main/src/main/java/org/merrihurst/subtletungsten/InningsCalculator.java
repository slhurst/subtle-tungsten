package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.OptionalInt;

@Component
public class InningsCalculator {

    private final OverCalculator overCalculator;

    public InningsCalculator(OverCalculator overCalculator) {
        this.overCalculator = overCalculator;
    }

    /**
     * Bowls the next over, sending in the next batter in the order whenever a wicket falls.
     */
    public InningsState calculateNextOver(Innings innings, Player bowler) {
        return calculateNextOver(innings, bowler, false);
    }

    /**
     * @param chooseBatters whether to stop the over when a wicket falls, so the batting side can choose who goes in
     *                      next with {@link #sendInBatter}. It doesn't stop when there's only one batter left to choose
     *                      from, or nobody needs to come in because the innings is over
     */
    public InningsState calculateNextOver(Innings innings, Player bowler, boolean chooseBatters) {
        // Innings is mutable; stop two requests adding overs to the same innings at once
        synchronized (innings) {
            return switch (innings.getStatus()) {
                case NEW, IN_PROGRESS -> doOverCalculation(innings, bowler, chooseBatters);
                case PAUSED -> paused();
                // Report completion rather than an error, so the client moves on to the end of the innings
                case COMPLETE -> complete(innings);
            };
        }
    }

    /**
     * Sends in a batter after a wicket, then bowls the rest of the over, stopping again if another wicket falls.
     */
    public InningsState sendInBatter(Innings innings, Player batter) {
        return sendInBatter(innings, batter, null);
    }

    /**
     * @param aggression how the new batter should play, or {@code null} to leave it as it was
     */
    public InningsState sendInBatter(Innings innings, Player batter, BattingAggression aggression) {
        synchronized (innings) {
            return switch (innings.getStatus()) {
                case NEW, IN_PROGRESS -> {
                    PartOver partOver = innings.getPartOver();
                    if (partOver == null || !partOver.needsBatter()) {
                        yield error("No batter is needed at the moment");
                    }
                    if (!innings.yetToBat().contains(batter)) {
                        yield error(batter.name() + " can't come in! Please choose someone still to bat");
                    }
                    if (aggression != null) {
                        innings.setAggression(batter, aggression);
                    }
                    yield bowl(innings, partOver.withStriker(batter), true);
                }
                case PAUSED -> paused();
                case COMPLETE -> complete(innings);
            };
        }
    }

    /**
     * Ends the innings by declaring.
     */
    public InningsState declare(Innings innings) {
        synchronized (innings) {
            if (innings.getStatus() == InningsStatus.COMPLETE) {
                return complete(innings);
            }
            if (!innings.canDeclare()) {
                return error("You can't declare now");
            }
            innings.declare();
            return complete(innings);
        }
    }

    private InningsState doOverCalculation(Innings innings, Player bowler, boolean chooseBatters) {
        if (innings.getPartOver() != null) {
            return error("Please choose the next batter first");
        }
        ImmutableList<Over> previousOvers = innings.getOvers();
        Over previousOver = previousOvers.isEmpty() ? null : previousOvers.getLast();
        Player previousBowler = previousOver == null ? null : previousOver.bowler();
        if (bowler.equals(previousBowler)) {
            return error(previousBowler.name() + " bowled the last over! Please choose someone else");
        }
        if (!innings.getBowlingTeam().players().contains(bowler)) {
            return error(bowler.name() + " isn't in the " + innings.getBowlingTeam().name() + " XI! Please choose someone else");
        }
        if (bowler.equals(innings.getBowlingTeam().wicketkeeper())) {
            return error(bowler.name() + " is the wicketkeeper and can't bowl! Please choose someone else");
        }
        return bowl(innings, PartOver.start(bowler, innings.nextStriker(), innings.nextNonStriker()), chooseBatters);
    }

    /**
     * Bowls on from {@code start}. The innings is only changed once the over has finished or stopped again, so if
     * anything goes wrong on the way, the part-over it had is kept.
     */
    private InningsState bowl(Innings innings, PartOver start, boolean chooseBatters) {
        int runsInFinishedOvers = innings.getOvers().stream().flatMap(o -> o.ballResults().stream()).mapToInt(BallResult::runs).sum();
        PartOver state = start;
        while (true) {
            int runsSoFar = runsInFinishedOvers + state.balls().stream().mapToInt(BallResult::runs).sum();
            OptionalInt runsNeeded = innings.getRunsToWin() == null ? OptionalInt.empty()
                    : OptionalInt.of(innings.getRunsToWin() - runsSoFar);
            OverCalculator.Result result = overCalculator.bowl(state, new OverCalculator.Conditions(innings.getMatchType(),
                    innings.yetToBat(state), innings.getBowlingTeam(), runsNeeded,
                    chooseBatters ? OverCalculator.OnWicket.STOP : OverCalculator.OnWicket.SEND_IN_NEXT, innings::getAggression));
            switch (result) {
                case OverCalculator.Result.Finished(Over over) -> {
                    innings.addOver(over);
                    return new InningsState(innings, over.nextOverStriker(), over.nextOverNonStriker(), over.bowler(),
                            innings.getStatus() == InningsStatus.COMPLETE, null);
                }
                case OverCalculator.Result.Stopped(PartOver stopped) -> {
                    List<Player> choices = innings.yetToBat(stopped);
                    boolean lastBallOfInnings = stopped.balls().size() == 6 && innings.getOvers().size() + 1 >= innings.getMaxOvers();
                    if (choices.size() > 1 && !lastBallOfInnings) {
                        innings.setPartOver(stopped);
                        return new InningsState(innings, null, stopped.nonStriker(), stopped.bowler(), false, null);
                    }
                    // Nothing to choose: send in the next batter and carry on
                    state = stopped.withStriker(choices.getFirst());
                }
            }
        }
    }

    private static InningsState error(String message) {
        return new InningsState(null, null, null, null, false, message);
    }

    private static InningsState paused() {
        return error("Innings is paused! Please resume via main menu");
    }

    private static InningsState complete(Innings innings) {
        return new InningsState(innings, null, null, null, true, null);
    }
}
