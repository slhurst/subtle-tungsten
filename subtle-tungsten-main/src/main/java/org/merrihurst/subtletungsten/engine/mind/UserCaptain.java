package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.FollowOnRule;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The captain of the user's side, who leaves the decisions that stop play to the user:
 * <ul>
 *     <li>{@link #nextBatter} always asks the user, so the over stops with {@code OverOutcome.NeedsBatter}. It's
 *     only asked when there's a choice to make, so with one batter left, or no ball left for them, play goes on.</li>
 *     <li>{@link #replaceConcussed} always asks the user, so the over stops with
 *     {@code OverOutcome.NeedsReplacement}. It's only asked when there's more than one reserve to choose from.</li>
 *     <li>{@link #review} asks the user whenever the side has a review left, so the over stops with
 *     {@code OverOutcome.NeedsReview}. With none left it declines there and then.</li>
 *     <li>{@link #declare(Match, Team)} never declares: the user declares when they choose.</li>
 *     <li>{@link #forfeits} never forfeits an innings, which the user does when they choose.</li>
 *     <li>{@link #takeNewBall} keeps the old ball until the user takes a new one, which the innings keeps.</li>
 *     <li>{@link #chooseRoller} is advice, and what happens if the user plays on without choosing one.</li>
 * </ul>
 * The user's other decisions come with their requests rather than from a captain, so the rest only advise or follow
 * the rules the engine applies to both sides. Auto-mode has a {@link RulebookCaptain} make the decision play is
 * waiting on instead, through {@code InningsCalculator.captainDecides}.
 * <p>
 * The side's own captain's tactics (see {@link Captaincy}) only reach what the adviser decides or suggests: a call the
 * user makes is made as they make it, however poor a tactician their captain is.
 */
public final class UserCaptain implements Captain {

    private final Captain adviser;

    /**
     * Advises as the computer's captain would.
     */
    public UserCaptain() {
        this(new RulebookCaptain());
    }

    /**
     * @param adviser whose choice of bowler, of whether to bat first and of whether to enforce the follow-on is offered
     *                to the user as a suggestion, and who works out the ball in use from the user's new-ball calls
     */
    public UserCaptain(Captain adviser) {
        this.adviser = Objects.requireNonNull(adviser, "adviser");
    }

    /**
     * The user picks their own bowler with each over, so this is only the suggestion offered to them.
     */
    @Override
    public Player chooseBowler(Innings innings, MatchStage stage) {
        return adviser.chooseBowler(innings, stage);
    }

    /**
     * Leaves each batter playing as the user last told them, as the user instructs their batters themselves.
     */
    @Override
    public void instructBatters(Innings innings, int lead) {
        // The user's instructions are already on the innings, and this mustn't overwrite them
    }

    /**
     * Leaves the user's field as they set it, except that a field kept for the bowler comes back at the start of their
     * over, and a preset which differs by phase or bowler, such as the standard field, follows them. A field the phase
     * has made illegal falls back to the standard one.
     */
    @Override
    public void setField(Innings innings, PartOver current, MatchStage stage) {
        int ball = innings.ballsBowled(current);
        // After a wicket, the field kept for the bowler mustn't undo a change made during the over
        Optional<FieldSetting> field = current.balls().isEmpty()
                ? fieldToStartAnOver(innings, current.bowler(), ball)
                : innings.fieldAt(ball).map(set -> follow(set, innings, current.bowler()));
        field.ifPresent(set -> innings.setField(set, current));
    }

    /**
     * @return the field the user's side will have if the bowler bowls the next over, or empty if they've set none, in
     * which case it's the standard one
     */
    public static Optional<FieldSetting> fieldToStartAnOver(Innings innings, Player bowler) {
        return fieldToStartAnOver(innings, bowler, innings.ballsBowled(null));
    }

    private static Optional<FieldSetting> fieldToStartAnOver(Innings innings, Player bowler, int ball) {
        return Optional.ofNullable(innings.getKeptFields().get(bowler))
                .or(() -> innings.fieldAt(ball))
                .map(set -> follow(set, innings, bowler));
    }

    private static FieldSetting follow(FieldSetting set, Innings innings, Player bowler) {
        MatchType type = innings.getMatchType();
        InningsPhase phase = innings.phase();
        BowlingStyle style = bowler.bowlingAttributes().style();
        FieldPreset preset = set.preset();
        int fielders = innings.getBowlingTeam().fielders();
        if (!set.adjusted() && preset.suits(type, phase, style)) {
            return new FieldSetting(preset.field(phase, style).thinnedTo(fielders), preset);
        }
        if (FieldRestrictions.check(set.field(), type, phase).isPresent()) {
            return new FieldSetting(FieldPreset.STANDARD.field(phase, style).thinnedTo(fielders), FieldPreset.STANDARD);
        }
        return set;
    }

    @Override
    public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
        return Decision.askUser();
    }

    @Override
    public Decision<Player> replaceConcussed(Innings innings, PartOver stopped, List<Player> reserves) {
        return Decision.askUser();
    }

    @Override
    public Decision<Boolean> review(Team side, Appeal appeal, int left, boolean lastWicket,
                                    Captaincy.Juncture juncture) {
        return left > 0 ? Decision.askUser() : Decision.made(false);
    }

    @Override
    public Function<ImmutableList<Over>, Boolean> declare(Match match, Team battingTeam) {
        return _ -> false;
    }

    @Override
    public Function<ImmutableList<Over>, Boolean> declare(MatchType type) {
        return _ -> false;
    }

    /**
     * The user chooses for themselves when they win the toss, so this is only advice.
     */
    @Override
    public boolean batFirst(Match match, Team side) {
        return adviser.batFirst(match, side);
    }

    /**
     * The user chooses for themselves whether to enforce the follow-on, so this is only advice.
     */
    @Override
    public FollowOnRule.Judgement followOn(Match match) {
        return adviser.followOn(match);
    }

    /**
     * The user takes their side's new balls themselves, between overs, and the innings keeps their calls (see
     * {@link Innings#getNewBallCalls()}), which the adviser goes by. An innings saved before the user made their own
     * has them made by the adviser's rule, as they always were, so there their captain's tactics count.
     */
    @Override
    public NewBallRule.BallInUse takeNewBall(Innings innings) {
        return adviser.takeNewBall(innings);
    }

    @Override
    public Roller chooseRoller(Match match) {
        return adviser.chooseRoller(match);
    }
}
