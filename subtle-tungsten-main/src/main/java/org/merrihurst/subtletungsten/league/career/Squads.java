package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.squad.Academy;
import org.merrihurst.subtletungsten.league.squad.Accolade;
import org.merrihurst.subtletungsten.league.squad.ById;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.DressingRoom;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;

import java.util.List;
import java.util.Map;

/**
 * What the players carry from match to match, by player id: form, tiredness and injuries, and their statistics. The desk
 * holds what the user has decided about their own squad.
 *
 * @param unsigned how many seasons running each player without a club has ended without one; a player with a club isn't
 *                 in it. A career saved before this was counted reads as none
 * @param accolades the awards each player has won. A career saved before there were any reads as none
 * @param dressingRoom how the user's side feels. A career saved before there was one reads as content
 * @param academy  each club's youngsters not yet in its squad. A career saved before there were academies reads as
 *                 none founded, and each club's is founded the next winter
 */
public record Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk,
                     Map<Integer, Integer> unsigned, Academy academy, Map<Integer, List<Accolade>> accolades,
                     DressingRoom dressingRoom) {

    public Squads {
        conditions = ById.copyOf(conditions);
        records = ById.copyOf(records);
        // A career saved before the desk existed has none
        desk = desk == null ? Desk.EMPTY : desk;
        unsigned = unsigned == null ? Map.of() : ById.copyOf(unsigned);
        academy = academy == null ? Academy.NONE : academy;
        accolades = accolades == null ? Map.of() : ById.copyOf(accolades);
        dressingRoom = dressingRoom == null ? DressingRoom.EMPTY : dressingRoom;
    }

    /**
     * Squads whose dressing room is content.
     */
    public Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk,
                  Map<Integer, Integer> unsigned, Academy academy, Map<Integer, List<Accolade>> accolades) {
        this(conditions, records, desk, unsigned, academy, accolades, DressingRoom.EMPTY);
    }

    /**
     * Squads nobody in which has won an award.
     */
    public Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk,
                  Map<Integer, Integer> unsigned, Academy academy) {
        this(conditions, records, desk, unsigned, academy, Map.of());
    }

    /**
     * Squads without academies.
     */
    public Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk,
                  Map<Integer, Integer> unsigned) {
        this(conditions, records, desk, unsigned, Academy.NONE);
    }

    /**
     * Squads in which nobody has yet been counted as going without a club.
     */
    public Squads(Map<Integer, PlayerCondition> conditions, Map<Integer, CareerRecord> records, Desk desk) {
        this(conditions, records, desk, Map.of());
    }

    public Squads withConditions(Map<Integer, PlayerCondition> newConditions) {
        return new Squads(newConditions, records, desk, unsigned, academy, accolades, dressingRoom);
    }

    public Squads withRecords(Map<Integer, CareerRecord> newRecords) {
        return new Squads(conditions, newRecords, desk, unsigned, academy, accolades, dressingRoom);
    }

    public Squads withDesk(Desk newDesk) {
        return new Squads(conditions, records, newDesk, unsigned, academy, accolades, dressingRoom);
    }

    public Squads withUnsigned(Map<Integer, Integer> newUnsigned) {
        return new Squads(conditions, records, desk, newUnsigned, academy, accolades, dressingRoom);
    }

    public Squads withAcademy(Academy newAcademy) {
        return new Squads(conditions, records, desk, unsigned, newAcademy, accolades, dressingRoom);
    }

    public Squads withAccolades(Map<Integer, List<Accolade>> newAccolades) {
        return new Squads(conditions, records, desk, unsigned, academy, newAccolades, dressingRoom);
    }

    public Squads withDressingRoom(DressingRoom newDressingRoom) {
        return new Squads(conditions, records, desk, unsigned, academy, accolades, newDressingRoom);
    }
}
