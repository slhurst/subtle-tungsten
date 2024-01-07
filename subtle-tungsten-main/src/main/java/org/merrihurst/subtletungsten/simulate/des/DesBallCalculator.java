package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.BallCalculator;
import org.merrihurst.subtletungsten.BowlerChooser;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Bowler;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

public class DesBallCalculator implements BallCalculator {

    private Bowler currentBowler;
    private final EventScheduler scheduler;

    public DesBallCalculator() {
        scheduler = new EventScheduler();
    }

    public void startInnings(Innings innings, BowlerChooser bowlerChooser) {
        currentBowler = bowlerChooser.apply(innings.getBowlingTeam(), innings.getOvers());
        scheduler.add(new BowlerStartsRunUpEvent(0, scheduler, this));
        scheduler.execute();
    }

    public Bowler getCurrentBowler() {
        return currentBowler;
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType) {
        return null;
    }
}
