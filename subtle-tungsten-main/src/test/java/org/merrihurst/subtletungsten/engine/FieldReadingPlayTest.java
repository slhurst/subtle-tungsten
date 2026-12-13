package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.PlayerMind;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.SideMinds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Each ball of an over is bowled to a batter who has read the field, by what they've been told and how set they are.
 */
class FieldReadingPlayTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.bowling(10));
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl", (i, b) -> b.bowling(40 + i).keeper(i == 1));
    private final Captain captain = new RulebookCaptain();

    private List<FieldReading> readings(FieldEffect field, BattingAggression instruction) {
        List<FieldReading> readings = new ArrayList<>();
        BallCalculator dots = delivery -> {
            readings.add(delivery.reading());
            return new BallResult(0, false, delivery.batter(), null);
        };
        MatchMinds minds = new MatchMinds(
                new SideMinds(batting, captain, p -> new PlayerMind(p, instruction, 0)),
                new SideMinds(bowling, captain, p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)));
        OverCalculator.Conditions conditions = OverCalculator.Conditions.of(MatchType.TEST,
                batting.players().subList(2, 11), bowling, OptionalInt.empty(), OverCalculator.OnWicket.SEND_IN_NEXT,
                PitchAttributes.MIDWAY, minds).withField(field);
        new OverCalculator(dots).bowl(PartOver.start(bowling.players().get(10), batting.players().get(0),
                batting.players().get(1)), conditions);
        return readings;
    }

    private static FieldEffect placed(FieldPreset preset) {
        return FieldEffect.of(preset.field(InningsPhase.NONE, BowlingStyle.FAST));
    }

    @Test
    void nothingIsReadIntoTheStandardField() {
        assertEquals(Set.of(FieldReading.NONE), Set.copyOf(readings(FieldEffect.STANDARD, BattingAggression.ATTACK)));
    }

    @Test
    void aNewBatterWorksASpreadFieldForSingles() {
        assertEquals(Set.of(FieldReading.WORK_SINGLES),
                Set.copyOf(readings(placed(FieldPreset.DEFENSIVE), BattingAggression.NEUTRAL)));
    }

    @Test
    void aBatterToldToAttackHitsOverTheCatchers() {
        assertEquals(Set.of(FieldReading.TAKE_ON),
                Set.copyOf(readings(placed(FieldPreset.ATTACKING), BattingAggression.ATTACK)));
        assertEquals(Set.of(FieldReading.SOFT_HANDS),
                Set.copyOf(readings(placed(FieldPreset.ATTACKING), BattingAggression.DEFEND)));
    }
}
