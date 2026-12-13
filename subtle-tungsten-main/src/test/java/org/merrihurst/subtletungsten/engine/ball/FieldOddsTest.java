package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldOddsTest {

    /** How the preset's odds compare with the standard field's, wherever it's on offer in one of these phases. */
    private static void compare(FieldPreset preset, Consumer<BallOdds.Approach> check, InningsPhase... phases) {
        int compared = 0;
        for (MatchType type : MatchType.values()) {
            for (InningsPhase phase : phases) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    if ((phase == InningsPhase.NONE) != type.isMultiDay() || !preset.suits(type, phase, style)) {
                        continue;
                    }
                    BallOdds.Approach set = FieldOdds.of(FieldEffect.of(preset.field(phase, style)), phase, style);
                    BallOdds.Approach standard = FieldOdds.of(FieldEffect.STANDARD, phase, style);
                    check.accept(new BallOdds.Approach(set.wicketFactor() / standard.wicketFactor(),
                            set.scoringFactor() / standard.scoringFactor(),
                            set.boundaryFactor() / standard.boundaryFactor()));
                    compared++;
                }
            }
        }
        assertTrue(compared > 0, preset.name());
    }

    @Test
    void theStandardFieldGivesExactlyThePhasesOdds() {
        for (InningsPhase phase : InningsPhase.values()) {
            for (BowlingStyle style : BowlingStyle.values()) {
                assertEquals(BallOdds.inPhase(phase), FieldOdds.of(FieldEffect.STANDARD, phase, style));
                assertEquals(BallOdds.inPhase(phase), FieldOdds.of(
                        FieldEffect.of(FieldPreset.STANDARD.field(phase, style)), phase, style));
            }
        }
    }

    @Test
    void theFieldOnItsOwnIsNeutralForTheStandardField() {
        for (InningsPhase phase : InningsPhase.values()) {
            for (BowlingStyle style : BowlingStyle.values()) {
                Player bowler = Players.named("Bowler").batting(10).bowling(70, BowlingArm.RIGHT, style).build();
                Delivery delivery = Delivery.of(bowler, Players.named("Batter").bowling(5)
                        .build(), MatchType.TEST).withPhase(phase);
                assertEquals(BallOdds.Approach.NEUTRAL, FieldOdds.relative(delivery));
                assertEquals(BallOdds.Approach.NEUTRAL, FieldOdds.relative(
                        delivery.withField(FieldEffect.of(FieldPreset.STANDARD.field(phase, style)))));
            }
        }
    }

    @Test
    void theFieldOnItsOwnLeavesOutThePhaseAndTheLanding() {
        InningsPhase phase = InningsPhase.POWERPLAY;
        FieldEffect attacking = FieldEffect.of(FieldPreset.ATTACKING.field(phase, BowlingStyle.FAST));
        BallOdds.Approach relative = FieldOdds.relative(
                landed(FieldPreset.SHORT_BALL_TRAP, 11, -20).withPhase(phase).withField(attacking));
        BallOdds.Approach inPhase = BallOdds.inPhase(phase);
        BallOdds.Approach unlanded = FieldOdds.of(attacking, phase, BowlingStyle.FAST);
        assertEquals(unlanded.wicketFactor(), inPhase.wicketFactor() * relative.wicketFactor());
        assertEquals(unlanded.scoringFactor(), inPhase.scoringFactor() * relative.scoringFactor());
        assertEquals(unlanded.boundaryFactor(), inPhase.boundaryFactor() * relative.boundaryFactor());
        assertTrue(relative.wicketFactor() > 1, relative.toString());
    }

    @Test
    void catchersTakeWicketsButLeaveGaps() {
        for (FieldPreset preset : new FieldPreset[]{FieldPreset.ATTACKING, FieldPreset.SPIN_ATTACKING}) {
            compare(preset, odds -> {
                assertTrue(odds.wicketFactor() > 1, preset + " " + odds);
                assertTrue(odds.boundaryFactor() > 1, preset + " " + odds);
            }, InningsPhase.NONE, InningsPhase.MIDDLE_OVERS, InningsPhase.DEATH_OVERS);
        }
        compare(FieldPreset.SHORT_BALL_TRAP, odds -> assertTrue(odds.wicketFactor() > 1, odds.toString()),
                InningsPhase.NONE, InningsPhase.MIDDLE_OVERS, InningsPhase.DEATH_OVERS);
    }

    @Test
    void sweepersSaveBoundariesButTakeFewerWickets() {
        Consumer<BallOdds.Approach> defends = odds -> {
            assertTrue(odds.wicketFactor() < 1, odds.toString());
            assertTrue(odds.boundaryFactor() < 1, odds.toString());
            assertTrue(odds.scoringFactor() > 1, odds.toString());
        };
        compare(FieldPreset.DEFENSIVE, defends, InningsPhase.NONE, InningsPhase.MIDDLE_OVERS);
        compare(FieldPreset.SPIN_DEFENSIVE, defends, InningsPhase.NONE, InningsPhase.MIDDLE_OVERS);
    }

    @Test
    void theDeathPresetSavesBoundariesForPaceAndSpin() {
        // A spinner's standard field at the death already has four out, so their fifth has to be where it counts
        compare(FieldPreset.DEATH, odds -> assertTrue(odds.boundaryFactor() < 0.97, odds.toString()),
                InningsPhase.DEATH_OVERS);
    }

    @Test
    void thePowerplayPresetPutsAsManyOutAsItMayToSaveBoundaries() {
        compare(FieldPreset.POWERPLAY, odds -> assertTrue(odds.boundaryFactor() < 1, odds.toString()),
                InningsPhase.POWERPLAY);
    }

    @Test
    void aRingSavesSinglesButNotBoundaries() {
        compare(FieldPreset.SAVE_THE_SINGLE, odds -> {
            assertTrue(odds.scoringFactor() < 1, odds.toString());
            assertTrue(odds.boundaryFactor() > 1, odds.toString());
        // A Test's standard field has hardly anyone back to begin with
        }, InningsPhase.POWERPLAY, InningsPhase.MIDDLE_OVERS, InningsPhase.DEATH_OVERS);
    }

    private static Delivery landed(FieldPreset preset, double fromStumpsM, double offsideCm) {
        return landed(preset, fromStumpsM, offsideCm, BattingHand.RIGHT);
    }

    private static Delivery landed(FieldPreset preset, double fromStumpsM, double offsideCm, BattingHand hand) {
        Player bowler = Players.named("Bowler").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST).build();
        Player batter = Players.named("Batter").batting(50, hand).bowling(5).build();
        PitchSpot spot = PitchSpot.forBatter(fromStumpsM, offsideCm, hand);
        return Delivery.of(bowler, batter, MatchType.TEST)
                .withLanding(new Landing.Pitched(
                        new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE), PitchAttributes.MIDWAY))
                .withField(FieldEffect.of(preset.field(InningsPhase.NONE, BowlingStyle.FAST)));
    }

    @Test
    void theStandardFieldStaysNeutralWhereverTheBallLands() {
        assertEquals(BallOdds.inPhase(InningsPhase.NONE), FieldOdds.of(landed(FieldPreset.STANDARD, 11, -30)));
        assertEquals(BallOdds.inPhase(InningsPhase.NONE), FieldOdds.of(landed(FieldPreset.STANDARD, 2, 60)));
    }

    @Test
    void aLegTrapOnlyWorksWithShortBallsOnTheBody() {
        double shortOnTheBody = FieldOdds.of(landed(FieldPreset.SHORT_BALL_TRAP, 11, -20)).wicketFactor();
        double fullOutsideOff = FieldOdds.of(landed(FieldPreset.SHORT_BALL_TRAP, 4, 60)).wicketFactor();
        assertTrue(shortOnTheBody > 1, "short " + shortOnTheBody);
        assertTrue(shortOnTheBody > fullOutsideOff, shortOnTheBody + " " + fullOutsideOff);
    }

    @Test
    void aFieldMirrorsItselfForALeftHander() {
        assertEquals(FieldOdds.of(landed(FieldPreset.SHORT_BALL_TRAP, 11, -20, BattingHand.RIGHT)),
                FieldOdds.of(landed(FieldPreset.SHORT_BALL_TRAP, 11, -20, BattingHand.LEFT)));
    }

    @Test
    void averagedOverWhereShotsAreAimedTheOddsAreAsWithoutAnAim() {
        for (FieldPreset preset : List.of(FieldPreset.STANDARD, FieldPreset.ATTACKING, FieldPreset.SHORT_BALL_TRAP)) {
            Delivery delivery = landed(preset, 7, 20);
            Landing.Pitched pitched = (Landing.Pitched) delivery.landing();
            int[] shots = ShotZones.shots(pitched.trajectory(), BattingHand.RIGHT,
                    delivery.bowler().bowlingAttributes().speedInMph());
            double total = Arrays.stream(shots).sum();
            double wickets = 0;
            double scoring = 0;
            double boundaries = 0;
            for (Zone zone : Zone.values()) {
                BallOdds.Approach aimed = FieldOdds.of(delivery.withTowards(zone));
                double share = shots[zone.ordinal()] / total;
                wickets += share * aimed.wicketFactor();
                scoring += share * aimed.scoringFactor();
                boundaries += share * aimed.boundaryFactor();
            }
            BallOdds.Approach unaimed = FieldOdds.of(delivery);
            assertEquals(unaimed.wicketFactor(), wickets, 1e-9, preset.name());
            assertEquals(unaimed.scoringFactor(), scoring, 1e-9, preset.name());
            assertEquals(unaimed.boundaryFactor(), boundaries, 1e-9, preset.name());
        }
    }

    @Test
    void aShotAimedAtAFielderOnTheRopeIsLessLikelyToGoForFour() {
        // The defensive field has long on back, and nobody at backward point
        Delivery delivery = landed(FieldPreset.DEFENSIVE, 7, 20);
        assertTrue(FieldOdds.of(delivery.withTowards(Zone.MID_ON)).boundaryFactor()
                < FieldOdds.of(delivery.withTowards(Zone.BACKWARD_POINT)).boundaryFactor());
    }

    @Test
    void theStandardFieldWithoutAnAimIsStillNeutral() {
        assertEquals(BallOdds.inPhase(InningsPhase.NONE),
                FieldOdds.of(landed(FieldPreset.STANDARD, 7, 20).withField(FieldEffect.STANDARD)
                        .withTowards(Zone.COVER)));
    }

    @Test
    void theCalculatorBowlsToTheField() {
        Player bowler = Players.named("Bowler").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST).build();
        Delivery standard = Delivery.of(bowler,
                Players.named("Batter").bowling(5).build(), MatchType.TEST);
        Delivery defensive = standard.withField(
                FieldEffect.of(FieldPreset.DEFENSIVE.field(InningsPhase.NONE, BowlingStyle.FAST)));
        Delivery attacking = standard.withField(
                FieldEffect.of(FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST)));
        assertTrue(wickets(defensive) < wickets(standard));
        assertTrue(wickets(attacking) > wickets(standard));
    }

    private static long wickets(Delivery delivery) {
        BallCalculator calculator = new AttributeBasedBallCalculator(31);
        long wickets = 0;
        for (int i = 0; i < 200_000; i++) {
            BallResult ball = calculator.calculateBall(delivery);
            wickets += ball.wicket() ? 1 : 0;
        }
        return wickets;
    }

    @Test
    void onlyADeepFielderWhereTheShotGoesTakesCatchesInTheDeep() {
        Delivery ball = Delivery.of(Players.named("Bowler").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST)
                .build(), Players.named("Batter").bowling(5).build(), MatchType.TEST)
                .withField(FieldEffect.of(Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY,
                        Position.POINT, Position.COVER, Position.MID_OFF, Position.MID_ON, Position.LONG_LEG,
                        Position.DEEP_SQUARE_LEG)));
        assertEquals(0, FieldOdds.caughtInTheDeep(ball.withTowards(Zone.COVER)));
        double aimed = FieldOdds.caughtInTheDeep(ball.withTowards(Zone.SQUARE_LEG));
        double unaimed = FieldOdds.caughtInTheDeep(ball);
        assertTrue(aimed > unaimed && unaimed > 0, aimed + " vs " + unaimed);
        // Never more than the catches the keeper and the bowler leave
        assertTrue(aimed < 0.75 * 0.95);
        assertEquals(unaimed, FieldOdds.caughtInTheDeepUsually(ball.withTowards(Zone.SQUARE_LEG)), 1e-9);
        // With no field set, it's the standard field's deep fielders that count
        assertTrue(FieldOdds.caughtInTheDeepUsually(ball.withField(FieldEffect.STANDARD)
                .withPhase(InningsPhase.DEATH_OVERS)) > 0);
    }
}
