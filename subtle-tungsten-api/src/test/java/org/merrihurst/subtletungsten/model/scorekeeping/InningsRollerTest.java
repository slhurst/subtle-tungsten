package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InningsRollerTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl");

    private Innings bowled(int overs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).overs(overs).inProgress().build();
    }

    private PartOver partOver() {
        return new PartOver(bowling.players().getLast(), ImmutableList.of(), batting.players().get(0),
                batting.players().get(1));
    }

    @Test
    void thePitchIsOnlyRolledInAnInningsThatOffersIt() {
        Innings innings = bowled(10);
        assertFalse(innings.isRollable());
        assertEquals(List.of(), innings.getRollings());
        assertEquals(Optional.empty(), innings.getRollerForNextOver());
        assertThrows(IllegalStateException.class, () -> innings.roll(Roller.HEAVY, 100));

        assertTrue(innings.offerRollers().isRollable());
        assertEquals(Optional.empty(), innings.getRollerForNextOver());
    }

    @Test
    void aChoiceMayBeChangedUntilTheNextOver() {
        Innings innings = bowled(10).offerRollers();
        innings.roll(Roller.HEAVY, 100);
        innings.roll(Roller.NONE, 100);
        assertEquals(List.of(new Rolled(10, 100, Roller.NONE)), innings.getRollings());
        assertEquals(Optional.of(Roller.NONE), innings.getRollerForNextOver());
        assertSame(innings, innings.offerRollers());
        assertEquals(1, innings.getRollings().size(), "offering them again forgets nothing");

        innings.addOver(innings.getOvers().getFirst());
        assertEquals(Optional.empty(), innings.getRollerForNextOver());
        innings.roll(Roller.LIGHT, 101);
        assertEquals(2, innings.getRollings().size());
    }

    @Test
    void thePitchIsNotRolledDuringAnOver() {
        Innings innings = bowled(10).offerRollers();
        innings.roll(Roller.HEAVY, 100);
        innings.setPartOver(partOver());
        assertEquals(Optional.empty(), innings.getRollerForNextOver());
        assertThrows(IllegalStateException.class, () -> innings.roll(Roller.LIGHT, 100));
    }

    @Test
    void declaringPutsTheRollerBack() {
        Innings innings = bowled(10).offerRollers();
        innings.roll(Roller.HEAVY, 100);
        innings.declare();
        assertEquals(List.of(), innings.getRollings());
        assertThrows(IllegalStateException.class, () -> innings.roll(Roller.HEAVY, 100));
    }

    @Test
    void aCopyKeepsTheRollersUsedForItsOvers() {
        Innings innings = bowled(10).offerRollers();
        innings.roll(Roller.HEAVY, 100);
        Rolled rolled = new Rolled(10, 100, Roller.HEAVY);

        assertEquals(List.of(), innings.copyAt(10, null, _ -> false).getRollings(), "the over hasn't begun");
        assertTrue(innings.copyAt(10, null, _ -> false).isRollable());
        assertEquals(List.of(rolled), innings.copyAt(10, partOver(), _ -> false).getRollings());
        innings.addOver(innings.getOvers().getFirst());
        assertEquals(List.of(rolled), innings.copyAt(11, null, _ -> false).getRollings());
        assertEquals(List.of(), innings.copyAt(9, partOver(), _ -> false).getRollings());
        assertFalse(bowled(10).copyAt(5, null, _ -> false).isRollable());
    }

    @Test
    void choicesAreRestoredInOrder() {
        List<Rolled> rollings = List.of(new Rolled(0, 90, Roller.LIGHT), new Rolled(10, 100, Roller.NONE));
        assertEquals(rollings, restored(rollings).getRollings());
        assertThrows(IllegalArgumentException.class, () -> restored(rollings.reversed()));
        assertThrows(IllegalArgumentException.class, () -> restored(List.of(new Rolled(11, 100, Roller.LIGHT))));
    }

    private Innings restored(List<Rolled> rollings) {
        Innings innings = bowled(10);
        return Innings.restore(bowling, batting, _ -> false, MatchType.TEST,
                new Innings.State(innings.getOvers(), null, InningsStatus.IN_PROGRESS, false, null,
                        innings.getMaxOvers(), Map.of(), List.of(), Map.of(), Set.of(), null, rollings));
    }
}
