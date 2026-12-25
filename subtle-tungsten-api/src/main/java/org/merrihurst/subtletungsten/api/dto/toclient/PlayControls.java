package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.pitch.Roller;

import java.util.List;

/**
 * What the page needs, beyond where the innings has got to, to help the user get on with it: choosing a bowler, and
 * knowing when to stop playing several overs in a row.
 *
 * @param bowlers         when the user's side is bowling, everyone it could choose from, in team order; otherwise empty
 * @param suggestedBowler when the user's side is bowling, who the computer's captain would bowl next, which is who bowls
 *                        when several overs are played in a row; otherwise {@code null}
 * @param milestone       the milestones reached in the over just bowled, or bowled so far, e.g.
 *                        {@code "AN Cook reaches 50"}, or {@code null} if there were none
 * @param bowlingChange   when the next over's bowler differs from whoever bowled the last over from that end, e.g.
 *                        {@code "Bowling change: JM Anderson replaces SCJ Broad"}; otherwise {@code null}, as it is
 *                        while an over is in progress, or before an over has been bowled from that end. The next
 *                        bowler is the {@code suggestedBowler} when the user's side is bowling, and the opposition's
 *                        choice when it's batting. When the user's side is bowling it's only a forecast, as the user
 *                        may choose someone else
 * @param expensiveOver   when the over just bowled cost a lot for the format, e.g. {@code "18 off the over"};
 *                        otherwise {@code null}, as it always is while an over is in progress
 * @param newBall         when the user's side is bowling between overs of a multi-day match and a new ball is due, the
 *                        offer of one; otherwise {@code null}
 * @param roller          when the user's side is batting and a roller may be used before the next over, the choice of
 *                        one; otherwise {@code null}
 */
public record PlayControls(List<BowlerOption> bowlers, String suggestedBowler, String milestone, String bowlingChange,
                           String expensiveOver, NewBall newBall, RollerOffer roller) {

    /**
     * Before a new ball can be offered, as in a limited-overs match, which never has one to take.
     */
    public PlayControls(List<BowlerOption> bowlers, String suggestedBowler, String milestone, String bowlingChange,
                        String expensiveOver) {
        this(bowlers, suggestedBowler, milestone, bowlingChange, expensiveOver, null, null);
    }

    /**
     * A new ball the user's side may take before the next over, as it may at any over once one is due. The text is
     * ready to show.
     *
     * @param age     how many overs old the ball in use is
     * @param advice  what the computer's captain would do, e.g. {@code "Your captain would take it now."}
     * @param advised whether the computer's captain would take it now
     */
    public record NewBall(int age, String advice, boolean advised) {
    }

    /**
     * The rollers the user's side may have on the pitch before it bats on. The text is ready to show.
     *
     * @param options every roller, none of them first, exactly one of which is {@code chosen}
     * @param advice  what the computer's captain would do, and so what happens if the user plays on without choosing,
     *                e.g. {@code "Your captain would use the light roller."}
     */
    public record RollerOffer(List<RollerOption> options, String advice) {
    }

    /**
     * @param label  e.g. {@code "Heavy roller"}
     * @param effect what it would do now, in a sentence
     * @param chosen whether it's what will be used as things stand: the user's choice, or until they make one what
     *               the computer's captain advises
     */
    public record RollerOption(Roller roller, String label, String effect, boolean chosen) {
    }

    /**
     * A bowler the user could choose, with what a captain would weigh up. The text is ready to show.
     *
     * @param name             the bowler's name
     * @param type             e.g. "Right-arm fast-medium"
     * @param ability          their general bowling ability, before anything tiredness takes off it
     * @param figures          overs, maidens, runs and wickets this innings, e.g. {@code "4-1-23-2"}, or
     *                         {@code "Yet to bowl"}
     * @param oversLeft        e.g. {@code "2 overs left"}, or {@code null} if there's no limit
     * @param tiredness        how tired they are, and what it would cost them in the next over, e.g.
     *                         {@code "Tiring, rating down 2"}
     * @param tirednessPercent how full to draw a tiredness gauge, from 0 to 100
     * @param unavailable      why they can't bowl the next over, or {@code null} if they can
     * @param offered          whether to select them for the user to begin with
     * @param suggested        whether they're the {@code suggestedBowler}
     */
    public record BowlerOption(String name, String type, int ability, String figures, String oversLeft, String tiredness,
                               int tirednessPercent, String unavailable, boolean offered,
                               boolean suggested) {
    }
}
