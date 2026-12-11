package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;

import java.util.Map;

/**
 * What the players carry from match to match, by player id: form, tiredness and injuries, and their statistics. The desk
 * holds what the user has decided about their own squad.
 */
public record Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk) {

    public Squads {
        conditions = Map.copyOf(conditions);
        records = Map.copyOf(records);
        // A career saved before the desk existed has none
        desk = desk == null ? Desk.EMPTY : desk;
    }

    public Squads withConditions(Map<Integer, PlayerCondition> newConditions) {
        return new Squads(newConditions, records, desk);
    }

    public Squads withRecords(Map<Integer, CareerRecord> newRecords) {
        return new Squads(conditions, newRecords, desk);
    }

    public Squads withDesk(Desk newDesk) {
        return new Squads(conditions, records, newDesk);
    }
}
