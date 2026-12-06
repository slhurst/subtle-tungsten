package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.BattingApproachChooser;
import org.merrihurst.subtletungsten.engine.BowlerChooser;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.SituationalBattingApproachChooser;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Objects;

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
}
