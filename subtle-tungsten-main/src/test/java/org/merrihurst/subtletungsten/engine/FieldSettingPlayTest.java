package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class FieldSettingPlayTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(40 + i), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    /** Takes a wicket with the third ball, and otherwise bowls dots. */
    private static InningsCalculator calculator() {
        AtomicInteger balls = new AtomicInteger();
        BallCalculator wicketThird = delivery -> balls.incrementAndGet() == 3
                ? new BallResult(0, true, delivery.batter(), WicketType.BOWLED)
                : new BallResult(0, false, delivery.batter(), null);
        return new InningsCalculator(new OverCalculator(wicketThird));
    }

    private void bowlOver(InningsCalculator calculator, Innings innings, InningsCalculator.Captains captains) {
        calculator.calculateNextOver(innings, bowling.players().get(10), captains, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    private static FieldSetting preset(FieldPreset preset, InningsPhase phase) {
        return new FieldSetting(preset.field(phase, BowlingStyle.FAST), preset);
    }

    @Test
    void theComputerSetsItsFieldBeforeAnOverAndAfterAWicket() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(40).inProgress().build();
        int before = innings.ballsBowled(null);

        bowlOver(calculator().settingFields(MatchStage.NO_MATCH), innings,
                InningsCalculator.Captains.both(new RulebookCaptain()));

        // The opener on strike is set, and the batter who replaces them is new
        assertEquals(List.of(new FieldChange(before, preset(FieldPreset.DEFENSIVE, InningsPhase.NONE)),
                new FieldChange(before + 3, preset(FieldPreset.ATTACKING, InningsPhase.NONE))),
                innings.getFieldChanges());
    }

    @Test
    void ballsAreBowledToTheFieldSet() {
        List<FieldEffect> bowledTo = new ArrayList<>();
        BallCalculator recording = delivery -> {
            bowledTo.add(delivery.field());
            return new BallResult(0, false, delivery.batter(), null);
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recording));
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        InningsCalculator.Captains captains = new InningsCalculator.Captains(new RulebookCaptain(), new UserCaptain());

        bowlOver(calculator, innings, captains);
        assertEquals(FieldEffect.STANDARD, bowledTo.getLast());

        FieldSetting attacking = preset(FieldPreset.ATTACKING, InningsPhase.NONE);
        innings.setField(attacking);
        calculator.calculateNextOver(innings, bowling.players().get(9), captains, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        assertEquals(FieldEffect.of(attacking.field()), bowledTo.getLast());
    }

    @Test
    void noFieldIsSetUnlessAsked() {
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);

        bowlOver(calculator(), innings, InningsCalculator.Captains.both(new RulebookCaptain()));

        assertEquals(List.of(), innings.getFieldChanges());
    }

    @Test
    void theUsersFieldIsLeftAsItIsWhileItIsLegal() {
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TWENTY_OVER);
        FieldSetting slips = preset(FieldPreset.STANDARD, InningsPhase.POWERPLAY);
        innings.setField(slips);

        bowlOver(calculator().settingFields(MatchStage.NO_MATCH), innings,
                new InningsCalculator.Captains(new RulebookCaptain(), new UserCaptain()));

        assertEquals(List.of(new FieldChange(0, slips)), innings.getFieldChanges());
    }

    @Test
    void theUsersFieldFallsBackToStandardWhenItBecomesIllegal() {
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TWENTY_OVER);
        innings.setField(preset(FieldPreset.DEATH, InningsPhase.DEATH_OVERS));

        bowlOver(calculator().settingFields(MatchStage.NO_MATCH), innings,
                new InningsCalculator.Captains(new RulebookCaptain(), new UserCaptain()));

        assertEquals(preset(FieldPreset.STANDARD, InningsPhase.POWERPLAY), innings.fieldAt(0).orElseThrow());
    }
}
