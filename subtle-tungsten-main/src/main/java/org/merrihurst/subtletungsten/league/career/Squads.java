package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;

import java.util.Map;

/**
 * What the players carry from match to match, by player id: form, tiredness and injuries, and their statistics.
 */
public record Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records) {

    public Squads {
        conditions = Map.copyOf(conditions);
        records = Map.copyOf(records);
    }

    public Squads withConditions(Map<Integer, PlayerCondition> newConditions) {
        return new Squads(newConditions, records);
    }

    public Squads withRecords(Map<Integer, CareerRecord> newRecords) {
        return new Squads(conditions, newRecords);
    }
}
