package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.match.InningsView;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.Arrays;
import java.util.List;

/**
 * The page of an innings in play, as it first loads: the score, the batters, the scorecard and the commentary so far,
 * and the controls for whichever side the user's team is on. The page then follows play over the web socket.
 *
 * @param saveWarning     what to tell the user if the match isn't being saved, if it isn't
 * @param batting         the bowler the user's side faces next, and whether it can declare, while it's batting
 * @param bowlers         who the user can bring on, while their side is bowling
 * @param requiredRunRate empty rather than missing when there's no target, so the script can always fill it
 * @param chasing         whether there's a required rate to show, which the template can't tell from an empty
 *                        string, as Mustache counts one as true
 * @param bowled          whether a ball has been bowled, before which there's no rate to show
 * @param elsewhere       whether the page was sent here because the match was played on without it
 * @param moments         the choices of which balls are played in 3D, from which the page takes its numbers
 * @param battingXi       what the page shows of each batting player's abilities when the user asks
 * @param bowlingXi       the same for the side bowling
 */
record InningsPage(long matchId, String saveWarning, Position position, String battingTeam, Striker striker,
                   NonStriker nonStriker, Scorecard scorecard, List<CommentaryLine> commentary, String bowlingTeam,
                   Batting batting, List<PlayControls.BowlerOption> bowlers, int runs, int wickets, String overs,
                   String runsPerOver, String requiredRunRate, String summary, String format, boolean multiDay,
                   int day, String nextBreak, boolean elsewhere, List<MomentChoice> moments,
                   List<PlayerCard> battingXi, List<PlayerCard> bowlingXi, boolean chasing, boolean bowled) {

    /**
     * One choice of how much the user is shown in 3D. The page has it from here so that the weights stay
     * {@link MomentThreshold}'s alone, and what the page sends back in its {@code moments} header is a name the
     * server knows.
     *
     * @param name     the threshold's name, which the page remembers and tells the server
     * @param label    what the user reads the choice as
     * @param weight   the least a moment can weigh and still be played
     * @param standard whether it's what a user who hasn't chosen gets
     */
    record MomentChoice(String name, String label, int weight, boolean standard) {

        static final List<MomentChoice> ALL = Arrays.stream(MomentThreshold.values()).map(MomentChoice::of).toList();

        private static MomentChoice of(MomentThreshold threshold) {
            String label = switch (threshold) {
                case OFF -> "Off";
                case BIG_MOMENTS -> "Big moments";
                case EVERY_WICKET_AND_SIX -> "Every wicket and six";
            };
            return new MomentChoice(threshold.name(), label, threshold.weight(),
                    threshold == MomentThreshold.DEFAULT);
        }
    }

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
    record Batting(boolean playerBatting, String nextBowler, String nextBowlerType, int nextBowlerAbility, boolean canDeclare,
                   String declareWarning) implements PageModel.Part {
    }

    /**
     * What the scorecard gives as the run rate before a ball is bowled.
     */
    static final String NO_RATE = "-";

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
                        view.nextBowler().bowlingAttributes().bowlingType(),
                        view.nextBowler().bowlingAttributes().overallRating(), view.canDeclare(), view.declareWarning())
                        : null,
                view.playerBatting() ? null : view.controls().bowlers(), view.runs(), view.wickets(),
                scorecard.overs(), scorecard.runsPerOver(),
                view.requiredRunRate() == null ? "" : view.requiredRunRate(), view.summary(),
                view.format().getLabel() + (view.dayNight() ? ", day-night" : ""), view.multiDay(), view.day(), view.nextBreak(), elsewhere,
                MomentChoice.ALL, PlayerCard.of(view.battingXi(), view.confidence(), view.history()),
                PlayerCard.of(view.bowlingXi(), view.confidence(), view.history()),
                view.requiredRunRate() != null, !NO_RATE.equals(scorecard.runsPerOver()));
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
