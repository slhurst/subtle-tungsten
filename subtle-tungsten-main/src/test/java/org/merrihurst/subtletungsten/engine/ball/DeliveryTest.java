package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeliveryTest {

    private static final Player BOWLER = Players.named("Bowler").batting(10).bowling(70).build();
    private static final Player BATTER = Players.named("Batter").batting(70).bowling(5).build();

    @Test
    void anOrdinaryBallChangesNothing() {
        assertEquals(new Delivery(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                        BatterState.NEW, AttributeBasedBallCalculator.NEW_BALL_OVERS, 0,
                        FieldingAttributes.AVERAGE_RATING, Pressure.NONE, Weather.NEUTRAL, InningsPhase.NONE, null,
                        Landing.NEUTRAL, FieldEffect.STANDARD, null, GroundEffect.NEUTRAL, FieldReading.NONE,
                        Category.MEN, 0, Farming.NONE, false, KeeperStance.USUAL, SetUp.NONE, 0, Confidence.NONE,
                        Leadership.NONE, BallWear.NEUTRAL, 0, ShotKind.ORTHODOX),
                Delivery.of(BOWLER, BATTER, MatchType.TEST));
    }

    @Test
    void eachWithChangesOnlyItsOwnPart() {
        BatterState state = new BatterState(30, 4, 25);
        Pressure pressure = new Pressure(7, 12);
        Weather weather = new Weather(Weather.Sky.OVERCAST, true);
        PitchSpot spot = new PitchSpot(7, -15);
        Landing landing = new Landing.Pitched(
                new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE), PitchAttributes.FRESH);
        FieldEffect field = FieldEffect.of(
                FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST));
        GroundEffect ground = new GroundEffect(Boundary.round(62));
        SetUp setUp = new SetUp(SetUp.Kind.STRAIGHT_ON, 0.4);
        Delivery changed = Delivery.of(BOWLER, BATTER, MatchType.FIFTY_OVER)
                .withAggression(BattingAggression.ATTACK).withPitch(PitchAttributes.WORN).withBatterState(state)
                .withBallAge(63).withFatigue(2.5).withKeeping(85).withPressure(pressure).withWeather(weather)
                .withPhase(InningsPhase.POWERPLAY).withNonStriker(BOWLER).withLanding(landing)
                .withField(field).withTowards(Zone.COVER).withGround(ground).withReading(FieldReading.TAKE_ON)
                .withCategory(Category.WOMEN).withArm(3.5).withFarming(Farming.REFUSE_SINGLES)
                .withFreeHit(true).withKeeperStance(KeeperStance.UP).withSetUp(setUp)
                .withBouncersBowled(1).withConfidence(new Confidence(0.5, -0.25))
                .withLeadership(new Leadership(1.5, -0.75)).withWear(new BallWear(-4, 1.06))
                .withRoleFit(-3).withShot(ShotKind.RAMP);
        assertEquals(new Delivery(BOWLER, BATTER, MatchType.FIFTY_OVER, BattingAggression.ATTACK,
                PitchAttributes.WORN, state, 63, 2.5, 85, pressure, weather, InningsPhase.POWERPLAY, BOWLER, landing,
                field, Zone.COVER, ground, FieldReading.TAKE_ON, Category.WOMEN, 3.5,
                Farming.REFUSE_SINGLES, true, KeeperStance.UP, setUp, 1, new Confidence(0.5, -0.25),
                new Leadership(1.5, -0.75), new BallWear(-4, 1.06), -3, ShotKind.RAMP),
                changed);
        assertEquals(BatterState.faced(12), changed.withBallsFaced(12).batterState());
        Delivery plain = Delivery.of(BOWLER, BATTER, MatchType.TEST);
        assertEquals(plain.withLanding(landing).withTowards(Zone.COVER), plain.withLanding(landing, Zone.COVER));
    }

    @Test
    void everyPartButTheNonStrikerIsNeeded() {
        Delivery ball = Delivery.of(BOWLER, BATTER, MatchType.TEST);
        assertThrows(NullPointerException.class, () -> Delivery.of(null, BATTER, MatchType.TEST));
        assertThrows(NullPointerException.class, () -> Delivery.of(BOWLER, null, MatchType.TEST));
        assertThrows(NullPointerException.class, () -> Delivery.of(BOWLER, BATTER, null));
        assertThrows(NullPointerException.class, () -> ball.withAggression(null));
        assertThrows(NullPointerException.class, () -> ball.withPitch(null));
        assertThrows(NullPointerException.class, () -> ball.withBatterState(null));
        assertThrows(NullPointerException.class, () -> ball.withPressure(null));
        assertThrows(NullPointerException.class, () -> ball.withWeather(null));
        assertThrows(NullPointerException.class, () -> ball.withPhase(null));
        assertThrows(NullPointerException.class, () -> ball.withGround(null));
        assertThrows(NullPointerException.class, () -> ball.withLanding(null));
        assertThrows(NullPointerException.class, () -> ball.withField(null));
        assertThrows(NullPointerException.class, () -> ball.withFarming(null));
        assertThrows(NullPointerException.class, () -> ball.withKeeperStance(null));
        assertThrows(NullPointerException.class, () -> ball.withSetUp(null));
        assertThrows(NullPointerException.class, () -> ball.withShot(null));
        assertThrows(NullPointerException.class, () -> FieldEffect.of(null));
    }

    @Test
    void aBattersFitForTheirPlaceIsANumberOfPoints() {
        Delivery ball = Delivery.of(BOWLER, BATTER, MatchType.TEST);
        assertThrows(IllegalArgumentException.class, () -> ball.withRoleFit(Double.NaN));
    }

    @Test
    void aKeeperUpToPaceLetsMoreByesThrough() {
        Player seamer = Players.named("Seamer").bowling(70, BowlingArm.RIGHT, BowlingStyle.MEDIUM).build();
        Player spinner = Players.named("Spinner").bowling(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build();
        Delivery ball = Delivery.of(seamer, BATTER, MatchType.TEST).withKeeping(80);

        assertEquals(80, ball.keepingForByes());
        assertEquals(80, ball.withKeeperStance(KeeperStance.BACK).keepingForByes());
        assertEquals(80 - Delivery.STANDING_UP_BYES, ball.withKeeperStance(KeeperStance.UP).keepingForByes());
        assertEquals(80, Delivery.of(spinner, BATTER, MatchType.TEST).withKeeping(80)
                .withKeeperStance(KeeperStance.UP).keepingForByes());
    }

    @Test
    void aDeliveryCantFollowNegativeBouncers() {
        assertThrows(IllegalArgumentException.class,
                () -> Delivery.of(BOWLER, BATTER, MatchType.TEST).withBouncersBowled(-1));
    }
}
