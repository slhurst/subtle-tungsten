package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;

import java.util.Map;

/**
 * What the players carry from match to match, by player id: form, tiredness and injuries, and their statistics. The desk
 * holds what the user has decided about their own squad.
 *
 * @param unsigned how many seasons running each player without a club has ended without one; a player with a club isn't
 *                 in it. A career saved before this was counted reads as none
 */
public record Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk,
                     Map<Integer, Integer> unsigned) {

    public Squads {
        conditions = Map.copyOf(conditions);
        records = Map.copyOf(records);
        // A career saved before the desk existed has none
        desk = desk == null ? Desk.EMPTY : desk;
        unsigned = unsigned == null ? Map.of() : Map.copyOf(unsigned);
    }

    /**
     * Squads in which nobody has yet been counted as going without a club.
     */
    public Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk) {
        this(conditions, records, desk, Map.of());
    }

    public Squads withConditions(Map<Integer, PlayerCondition> newConditions) {
        return new Squads(newConditions, records, desk, unsigned);
    }

    public Squads withRecords(Map<Integer, CareerRecord> newRecords) {
        return new Squads(conditions, newRecords, desk, unsigned);
    }

    public Squads withDesk(Desk newDesk) {
        return new Squads(conditions, records, newDesk, unsigned);
    }

    public Squads withUnsigned(Map<Integer, Integer> newUnsigned) {
        return new Squads(conditions, records, desk, newUnsigned);
    }
}
