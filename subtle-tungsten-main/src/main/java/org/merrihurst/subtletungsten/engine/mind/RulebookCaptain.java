package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.BattingOrderCaptain;
import org.merrihurst.subtletungsten.engine.ConcussionReplacement;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.engine.FieldChooser;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.ReviewRule;
import org.merrihurst.subtletungsten.engine.SituationalBattingApproachChooser;
import org.merrihurst.subtletungsten.engine.TossChooser;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Function;

/**
 * A captain who goes by the engine's rules of thumb, so decides exactly as the computer did before it had a captain.
 */
@Component
public class RulebookCaptain implements Captain {

    private final BasedOnPreviousSpellBowlerChooser bowlerChooser;
    /** What follows the balls an innings has used, or {@code null} for a captain who keeps nothing. */
    private final NewBallRule.Following newBall;
    private final SituationalBattingApproachChooser battingApproachChooser = new SituationalBattingApproachChooser();

    /**
     * A captain who keeps nothing between decisions, so can be shared by every match, as the app's is.
     */
    @Autowired
    public RulebookCaptain() {
        this(new BasedOnPreviousSpellBowlerChooser(), null);
    }

    private RulebookCaptain(BasedOnPreviousSpellBowlerChooser bowlerChooser, NewBallRule.Following newBall) {
        this.bowlerChooser = bowlerChooser;
        this.newBall = newBall;
    }

    /**
     * A captain for whoever plays a whole match over by over on one thread, as the simulators do: it follows the
     * bowlers' tiredness and the balls used through each innings rather than reading every over before each choice.
     * It decides exactly as any other, but mustn't be shared between matches being played at once.
     */
    public static RulebookCaptain followingTheInnings() {
        return new RulebookCaptain(new BasedOnPreviousSpellBowlerChooser(new Workload.Following()),
                new NewBallRule.Following());
    }

    @Override
    public Player chooseBowler(Innings innings, MatchStage stage) {
        return bowlerChooser.choose(innings.getBowlingTeam(), innings.getOvers(), innings.getMaxOversPerBowler(),
                stage, innings.battersAtTheCrease(), innings.getUnfit());
    }

    @Override
    public void instructBatters(Innings innings, int lead) {
        battingApproachChooser.applyTo(innings, lead);
    }

    @Override
    public void setField(Innings innings, PartOver current, MatchStage stage) {
        innings.setField(FieldChooser.choose(innings, current, stage, takeNewBall(innings).age()), current);
    }

    @Override
    public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
        return Decision.made(BattingOrderCaptain.nextBatter(innings, stopped, workload));
    }

    @Override
    public Decision<Player> replaceConcussed(Innings innings, PartOver stopped, List<Player> reserves) {
        return Decision.made(ConcussionReplacement.likeForLike(innings.battingSide(stopped),
                stopped.awaitingReplacement(), reserves));
    }

    @Override
    public Decision<Boolean> review(Appeal appeal, int left, boolean lastWicket) {
        return Decision.made(ReviewRule.reviews(appeal.doubt(), left, lastWicket));
    }

    /**
     * The user declares their own side's innings when they choose, so this never declares for them.
     */
    @Override
    public Function<ImmutableList<Over>, Boolean> declare(Match match, Team battingTeam) {
        return DeclarationRule.forCaptainOf(match, battingTeam);
    }

    @Override
    public Function<ImmutableList<Over>, Boolean> declare(MatchType type) {
        return DeclarationRule.forSingleInnings(type);
    }

    @Override
    public boolean batFirst(Match match, Team side) {
        return TossChooser.batsFirst(match.type(), TossChooser.pitchAsRead(match.surface().type(), match.ground(), side),
                match.weather());
    }

    @Override
    public NewBallRule.BallInUse takeNewBall(Innings innings) {
        return newBall == null ? NewBallRule.ballFor(innings) : newBall.ballFor(innings);
    }
}
