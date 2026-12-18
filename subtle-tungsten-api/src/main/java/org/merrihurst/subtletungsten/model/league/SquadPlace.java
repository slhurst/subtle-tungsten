package org.merrihurst.subtletungsten.model.league;

import java.util.List;

/**
 * A place in a squad as a club shopping for players counts it, such as a sport's specialists. A sport's places are
 * usually an enum's constants, of which {@link #places} gives every one.
 */
public interface SquadPlace {

    /**
     * @return how many players of this place a balanced roster has
     */
    int wanted();

    /**
     * @return every place of the sport, in the order a club short of several looks to fill them
     */
    List<? extends SquadPlace> places();
}
