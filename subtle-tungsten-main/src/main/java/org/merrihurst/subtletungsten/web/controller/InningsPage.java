package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.match.InningsView;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;

/**
 * The page of an innings in play, as it first loads: the score, the batters, the scorecard and the commentary so far,
 * and the controls for whichever side the user's team is on. The page then follows play over the web socket.
 *
 * @param saveWarning     what to tell the user if the match isn't being saved, if it isn't
 * @param batting         the bowler the user's side faces next, and whether it can declare, while it's batting
 * @param bowlers         who the user can bring on, while their side is bowling
 * @param requiredRunRate empty rather than missing when there's no target, so the template can always show it
 * @param elsewhere       whether the page was sent here because the match was played on without it
 */
record InningsPage(long matchId, String saveWarning, Position position, String battingTeam, Striker striker,
                   NonStriker nonStriker, Scorecard scorecard, List<CommentaryLine> commentary, String bowlingTeam,
                   Batting batting, List<PlayControls.BowlerOption> bowlers, int runs, int wickets, String overs,
                   String runsPerOver, String requiredRunRate, String summary, String format, boolean multiDay,
                   int day, String nextBreak, boolean elsewhere) {

    /**
     * The batter on strike, or "New batter" with the rest blank while a wicket waits for the next one, when the page
     * asks who goes in.
     *
     * @param strikerBalls the balls they've faced, in brackets as they follow the runs, e.g. {@code (12)}
     */
    record Striker(String striker, String strikerHand, String strikerScore, String strikerBalls)
            implements PageModel.Part {
    }

    /**
     * The batter at the other end, as {@link Striker} is. It's a record of its own, not a second {@link Striker},
     * because the template reads each end's values under their own names.
     */
    record NonStriker(String nonStriker, String nonStrikerHand, String nonStrikerScore, String nonStrikerBalls)
            implements PageModel.Part {
    }

    /**
     * What the user's side faces while it bats.
     *
     * @param declareWarning what declaring now would cost, if it can declare and is behind
     */
    record Batting(boolean playerBatting, String nextBowler, String nextBowlerType, boolean canDeclare,
                   String declareWarning) implements PageModel.Part {
    }

    static InningsPage of(InningsView view, boolean elsewhere) {
        Scorecard scorecard = view.scorecard();
        InningsView.Batter striker = view.striker();
        InningsView.Batter nonStriker = view.nonStriker();
        return new InningsPage(view.matchId(), view.saveWarning(), view.position(), view.battingTeam(),
                new Striker(name(striker), hand(striker), score(striker), balls(striker, scorecard)),
                new NonStriker(name(nonStriker), hand(nonStriker), score(nonStriker), balls(nonStriker, scorecard)),
                // The feed reads newest first
                scorecard, view.commentary().reversed(), view.bowlingTeam(),
                view.playerBatting() ? new Batting(true, view.nextBowler().name(),
                        view.nextBowler().bowlingAttributes().bowlingType(), view.canDeclare(), view.declareWarning())
                        : null,
                view.playerBatting() ? null : view.controls().bowlers(), view.runs(), view.wickets(),
                scorecard.overs(), scorecard.runsPerOver(),
                view.requiredRunRate() == null ? "" : view.requiredRunRate(), view.summary(),
                view.format().getLabel(), view.multiDay(), view.day(), view.nextBreak(), elsewhere);
    }

    private static String name(InningsView.Batter batter) {
        return batter == null ? "New batter" : batter.name();
    }

    private static String hand(InningsView.Batter batter) {
        return batter == null ? "" : batter.hand();
    }

    private static String score(InningsView.Batter batter) {
        return batter == null ? "" : String.valueOf(batter.score());
    }

    private static String balls(InningsView.Batter batter, Scorecard scorecard) {
        return batter == null ? "" : ballsFaced(scorecard, batter.name());
    }

    /**
     * @return the balls a batter has faced, in brackets as they follow the runs, e.g. {@code (12)}
     */
    static String ballsFaced(Scorecard scorecard, String batter) {
        int balls = scorecard.batters().stream().filter(b -> b.name().equals(batter))
                .mapToInt(Scorecard.Batter::balls).findFirst().orElse(0);
        return "(" + balls + ")";
    }
}
