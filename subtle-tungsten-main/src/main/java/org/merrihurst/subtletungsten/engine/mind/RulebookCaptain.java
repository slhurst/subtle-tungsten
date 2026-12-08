package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.BattingApproachChooser;
import org.merrihurst.subtletungsten.engine.BattingOrderCaptain;
import org.merrihurst.subtletungsten.engine.BowlerChooser;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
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

import java.util.Objects;
import java.util.function.Function;

/**
 * A captain who goes by the engine's rules of thumb, so decides exactly as the computer did before it had a captain.
 */
@Component
public class RulebookCaptain implements Captain {

    private final BowlerChooser bowlerChooser;
    private final BattingApproachChooser battingApproachChooser;

    /**
     * Goes by the rules the app uses.
     */
    public RulebookCaptain() {
        this(new BasedOnPreviousSpellBowlerChooser(), new SituationalBattingApproachChooser());
    }

    @Autowired
    public RulebookCaptain(BowlerChooser bowlerChooser, BattingApproachChooser battingApproachChooser) {
        this.bowlerChooser = Objects.requireNonNull(bowlerChooser, "bowlerChooser");
        this.battingApproachChooser = Objects.requireNonNull(battingApproachChooser, "battingApproachChooser");
    }

    @Override
    public Player chooseBowler(Innings innings, MatchStage stage) {
        return bowlerChooser.choose(innings.getBowlingTeam(), innings.getOvers(), innings.getMaxOversPerBowler(),
                stage, innings.battersAtTheCrease());
    }

    @Override
    public void instructBatters(Innings innings) {
        battingApproachChooser.applyTo(innings);
    }

    @Override
    public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
        return Decision.made(BattingOrderCaptain.nextBatter(innings, stopped, workload));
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
    public boolean batFirst(Match match) {
        return TossChooser.batsFirst(match.type(), match.pitch(), match.weather());
    }

    @Override
    public NewBallRule.BallInUse takeNewBall(Innings innings) {
        return NewBallRule.ballFor(innings);
    }
}
