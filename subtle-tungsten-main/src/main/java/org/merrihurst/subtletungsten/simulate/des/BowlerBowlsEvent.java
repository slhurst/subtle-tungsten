package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.model.players.Player;

public final class BowlerBowlsEvent extends Event {
    private final Player bowler;

    public BowlerBowlsEvent(int eventTime, Player bowler, DesBallCalculator manager) {
        super(eventTime, manager);
        this.bowler = bowler;
    }

    @Override
    public Event execute() {
        int speedInMph = bowler.speedInMph();//TODO: calculate time of bounce, possibility of full toss
        //calculateLength(speedInMph);
        //calculateLine(bowler);
        // Pitch object to define evenness of bounce, cracks, rough etc
        // Does the ball calculator need a detailed view of the ball's position?
        return new BallPitchesEvent(this.getEventTime()+500, getManager()); //TODO: ball doesn't pitch, pitch time other than half a second
    }
}
