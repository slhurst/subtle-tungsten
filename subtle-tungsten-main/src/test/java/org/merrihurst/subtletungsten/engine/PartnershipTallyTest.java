package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PartnershipTallyTest {

    private final Team team = Teams.numbered("Batting", 1, "Bat");
    private final Player one = team.players().get(0);
    private final Player two = team.players().get(1);
    private final Player three = team.players().get(2);

    private static BallResult runs(int runs, Player batter, Player partner) {
        return new BallResult(runs, false, batter, null).withNonStriker(partner);
    }

    @Test
    void aWicketEndsAPartnershipAndAChangeOfStrikeDoesNot() {
        PartnershipTally tally = new PartnershipTally();
        tally.add(runs(1, one, two));
        tally.add(runs(4, two, one));
        tally.add(new BallResult(0, true, two, WicketType.BOWLED).withNonStriker(one));
        tally.add(runs(2, three, one));

        assertEquals(List.of(new PartnershipTally.Stand(1, one, two, 5, false),
                new PartnershipTally.Stand(2, three, one, 2, true)), tally.stands());
    }

    @Test
    void aBatterWhoRetiresLeavesTheSameWicketToStartAfresh() {
        PartnershipTally tally = new PartnershipTally();
        tally.add(runs(4, one, two));
        tally.add(runs(1, three, two));

        assertEquals(List.of(new PartnershipTally.Stand(1, one, two, 4, true),
                new PartnershipTally.Stand(1, three, two, 1, true)), tally.stands());
    }
}
