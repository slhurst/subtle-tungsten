package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.field.ShotKind;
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
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void aBatterWhoImprovisesHasTheirShotBowledAtAndRecorded() {
        assertImprovised(Weather.NEUTRAL);
    }

    @Test
    void theWindDoesNotTurnAnUnorthodoxShotAside() {
        assertImprovised(Weather.NEUTRAL.withWind(new Wind(30, 90)));
        assertImprovised(Weather.NEUTRAL.withWind(new Wind(30, 270)));
    }

    private void assertImprovised(Weather weather) {
        List<ShotKind> bowledAt = new ArrayList<>();
        BallCalculator fours = delivery -> {
            bowledAt.add(delivery.shot());
            assertEquals(weather, delivery.weather());
            List<Zone> meant = switch (delivery.shot()) {
                case ORTHODOX -> List.of(Zone.values());
                case RAMP -> List.of(Zone.FINE_LEG, Zone.THIRD_MAN);
                case REVERSE_SWEEP -> List.of(Zone.THIRD_MAN, Zone.POINT);
                case SWITCH_HIT -> List.of(Zone.POINT, Zone.COVER);
            };
            assertTrue(meant.contains(delivery.towards()), delivery.shot() + " to " + delivery.towards());
            return new BallResult(4, false, delivery.batter(), null);
        };
        MatchMinds minds = new MatchMinds(
                new SideMinds(batting, captain, p -> new PlayerMind(p, BattingAggression.ATTACK, 0)),
                new SideMinds(bowling, captain, p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)));
        OverCalculator.Conditions conditions = OverCalculator.Conditions.of(MatchType.TWENTY_OVER,
                batting.players().subList(2, 11), bowling, OptionalInt.empty(), OverCalculator.OnWicket.SEND_IN_NEXT,
                PitchAttributes.MIDWAY, minds).withPhase(InningsPhase.DEATH_OVERS).withWeather(weather)
                .withLandingOn(new PitchInPlay(PitchSurface.NEUTRAL, Footmarks.NONE, 0, 1, List.of()), End.B);
        SplittableRandom random = new SplittableRandom(8);
        OverCalculator calculator = new OverCalculator(fours, Fielding.seeded(random.split()),
                Umpiring.seeded(random.split()), Delivering.seeded(random.split()), Strokeplay.seeded(random.split()),
                Knocks.unseeded(), Fumbling.never(), Variations.never(),
                Improvising.seeded(random.split()));
        List<ShotKind> recorded = new ArrayList<>();
        for (int over = 0; over < 100; over++) {
            OverCalculator.Result.Finished finished = assertInstanceOf(OverCalculator.Result.Finished.class,
                    calculator.bowl(PartOver.start(bowling.players().get(10), batting.players().get(0),
                            batting.players().get(1)), conditions));
            finished.over().ballResults().forEach(ball -> recorded.add(ball.shot().kind()));
        }
        assertEquals(bowledAt, recorded);
        assertTrue(recorded.stream().anyMatch(kind -> kind != ShotKind.ORTHODOX));
        assertTrue(recorded.stream().filter(kind -> kind != ShotKind.ORTHODOX).count() < recorded.size() * 0.3);
    }
}
