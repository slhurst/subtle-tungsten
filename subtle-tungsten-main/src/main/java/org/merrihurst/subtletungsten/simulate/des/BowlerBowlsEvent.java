package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.model.players.Bowler;

public class BowlerBowlsEvent extends Event {
    private final Bowler bowler;

    public BowlerBowlsEvent(int eventTime, Bowler bowler) {
        super(eventTime);
        this.bowler = bowler;
    }

    @Override
    public boolean execute() {
        bowler.speedInMph(); //TODO: calculate time of bounce, possibility of full toss
        return false;
    }
}
