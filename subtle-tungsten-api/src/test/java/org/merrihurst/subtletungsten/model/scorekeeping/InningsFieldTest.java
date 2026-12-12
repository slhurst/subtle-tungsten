package org.merrihurst.subtletungsten.model.scorekeeping;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InningsFieldTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Innings innings = InningsFixtures.innings(batting, bowling, MatchType.TEST).overs(2).inProgress()
            .build();

    private final FieldSetting attacking = setting(FieldPreset.ATTACKING);
    private final FieldSetting defensive = setting(FieldPreset.DEFENSIVE);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1));
    }

    private static FieldSetting setting(FieldPreset preset) {
        return new FieldSetting(preset.field(InningsPhase.NONE, BowlingStyle.FAST), preset);
    }

    @Test
    void theStandardFieldIsHadUntilOneIsSet() {
        PartOver over = PartOver.start(bowling.players().get(10), innings.nextStriker(), innings.nextNonStriker());
        BowlingStyle style = over.bowler().bowlingAttributes().style();

        assertEquals(Optional.empty(), innings.getField());
        assertEquals(FieldPreset.STANDARD.field(InningsPhase.NONE, style), innings.fieldFor(over));

        innings.setField(attacking);

        assertEquals(attacking.field(), innings.fieldFor(over));
    }

    @Test
    void aFieldStaysFromTheBallItWasSetBefore() {
        innings.setField(attacking);

        assertEquals(Optional.empty(), innings.fieldAt(11));
        assertEquals(Optional.of(attacking), innings.fieldAt(12));
        assertEquals(Optional.of(attacking), innings.getField());
    }

    @Test
    void onlyChangesAreRecorded() {
        innings.setField(attacking);
        innings.setField(attacking);
        assertEquals(List.of(new FieldChange(12, attacking)), innings.getFieldChanges());

        innings.setField(defensive);
        assertEquals(List.of(new FieldChange(12, defensive)), innings.getFieldChanges());
    }

    @Test
    void fieldsCanBeKeptForBowlersAndForgotten() {
        Player bowler = bowling.players().get(10);
        innings.keepField(bowler, attacking);
        assertEquals(Map.of(bowler, attacking), innings.getKeptFields());

        innings.forgetField(bowler);
        assertEquals(Map.of(), innings.getKeptFields());
    }

    @Test
    void fieldChangesMustBeInOrder() {
        List<FieldChange> changes = List.of(new FieldChange(5, attacking), new FieldChange(5, defensive));

        assertThrows(IllegalArgumentException.class, () -> new Innings.State(List.of(), null, InningsStatus.NEW, false,
                null, 90, Map.of(), changes, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new FieldChange(-1, attacking));
    }
}
