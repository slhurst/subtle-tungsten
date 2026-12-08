package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Objects;
import java.util.function.Function;

/**
 * The captain of the user's side, who leaves the decisions that stop play to the user. It stands in for the flags the
 * engine takes today for the user's side:
 * <ul>
 *     <li>{@link #nextBatter} always asks the user, as {@code chooseBatters} being {@code true} on
 *     {@code InningsCalculator} does: the over stops with {@code OverOutcome.NeedsBatter}.</li>
 *     <li>{@link #review} asks the user whenever the side has a review left, as the appeal's reviewer being
 *     {@code userSide} does in {@code OverCalculator.review}: the over stops with {@code OverOutcome.NeedsReview}.
 *     With none left it declines there and then, as that does.</li>
 *     <li>{@link #declare(Match, Team)} never declares, as {@code DeclarationRule.forCaptainOf} never does for the
 *     user's side: the user declares when they choose.</li>
 * </ul>
 * The user's other decisions come with their requests rather than from a captain, so the rest only advise or follow
 * the rules the engine applies to both sides. Auto-mode can hand the user's side to a {@link RulebookCaptain} for a
 * stretch instead.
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
     * @param adviser whose choice of bowler and of whether to bat first is offered to the user as a suggestion, and
     *                who decides the new ball, as the user doesn't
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
    public void instructBatters(Innings innings) {
        // The user's instructions are already on the innings, and this mustn't overwrite them
    }

    @Override
    public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
        return Decision.askUser();
    }

    @Override
    public Decision<Boolean> review(Appeal appeal, int left, boolean lastWicket) {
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
    public boolean batFirst(Match match) {
        return adviser.batFirst(match);
    }

    /**
     * The new ball is taken by the same rule whichever side is bowling, as the user isn't asked.
     */
    @Override
    public NewBallRule.BallInUse takeNewBall(Innings innings) {
        return adviser.takeNewBall(innings);
    }
}
