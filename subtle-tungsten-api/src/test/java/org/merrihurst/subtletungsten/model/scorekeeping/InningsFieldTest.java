package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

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
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(40 + i), i == 1));
        }
        return new Team(players.build(), name, id);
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
