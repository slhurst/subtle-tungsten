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
        int speedInMph = bowler.speedInMph();//TODO: calculate time of bounce, possibility of full toss
        calculateLength(speedInMph);
        calculateLine(bowler);
        // Pitch object to define evenness of bounce, cracks, rough etc
        // Does the ball calculator need a detailed view of the ball's position?
        return false;
    }
}
