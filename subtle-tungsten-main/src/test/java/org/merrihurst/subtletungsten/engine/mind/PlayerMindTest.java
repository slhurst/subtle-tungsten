package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.ball.Leadership;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BowlingSituation;
import org.merrihurst.subtletungsten.engine.SetUpReader;
import org.merrihurst.subtletungsten.engine.TargetChooser;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Confidence;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.career.squad.Temperament;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.merrihurst.subtletungsten.model.players.Players.player;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.NEUTRAL;

class PlayerMindTest {

    private final Player batter = player("Batter");
    private final Player partner = player("Partner");

    @Test
    void startsHavingSeenNothing() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);

        assertSame(batter, mind.player());
        assertEquals(BatterState.NEW, mind.batterState());
        assertEquals(Pressure.NONE, mind.pressure());
    }

    @Test
    void battersDoAsTheCaptainSays() {
        assertEquals(ATTACK, new PlayerMind(batter, ATTACK, 0).intent());
    }

    @Test
    void battersReadTheFieldByWhatTheyveBeenToldAndHowSetTheyAre() {
        Field standard = FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST);
        Field attacking = FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST);
        BatterState set = BatterState.faced(100);
        assertEquals(FieldReading.SOFT_HANDS, new PlayerMind(batter, NEUTRAL, 0).read(attacking, standard,
                MatchType.TEST, 85));
        assertEquals(FieldReading.TAKE_ON, new PlayerMind(batter, ATTACK, 0).read(attacking, standard,
                MatchType.TEST, 85));
        assertEquals(FieldReading.TAKE_ON, new PlayerMind(batter, NEUTRAL, 0, 0, set, Pressure.NONE)
                .read(attacking, standard, MatchType.TEST, 85));
        assertEquals(FieldReading.NONE, new PlayerMind(batter, NEUTRAL, 0, 0, set, Pressure.NONE)
                .read(standard, standard, MatchType.TEST, 85));
    }

    @Test
    void battersReadASetUpBetterOnceTheyreSet() {
        BatterState set = BatterState.faced(100);
        SetUp fresh = new PlayerMind(batter, NEUTRAL, 0).readSetUp(SetUp.Kind.STRAIGHT_ON, batter.bowlingAttributes());
        SetUp settled = new PlayerMind(batter, NEUTRAL, 0, 0, set, Pressure.NONE)
                .readSetUp(SetUp.Kind.STRAIGHT_ON, batter.bowlingAttributes());

        assertEquals(SetUpReader.read(SetUp.Kind.STRAIGHT_ON, batter.battingAttributes(), 0,
                batter.bowlingAttributes()), fresh);
        assertTrue(settled.readChance() > fresh.readChance());
    }

    @Test
    void fatigueIsWhatItWasGiven() {
        assertEquals(2.5, new PlayerMind(batter, NEUTRAL, 2.5).fatigue());
    }

    @Test
    void bowlersPlanByTheRulebook() {
        BowlingSituation situation = BowlingSituation.of(batter, partner);

        assertEquals(TargetChooser.choose(situation), new PlayerMind(batter, NEUTRAL, 0).plan(situation));
    }

    @Test
    void cannotPlanAnotherBowlersBall() {
        PlayerMind mind = new PlayerMind(partner, NEUTRAL, 0);

        assertThrows(IllegalArgumentException.class, () -> mind.plan(BowlingSituation.of(batter, partner)));
    }

    @Test
    void fatigueCannotBeNegative() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerMind(batter, NEUTRAL, -1));
    }

    @Test
    void batterCountsOnlyTheBallsTheyFace() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);
        BallResult four = new BallResult(4, false, batter, null);
        BallResult single = new BallResult(1, false, partner, null);

        mind.observe(four);
        mind.observe(single);

        assertEquals(BatterState.NEW.after(four), mind.batterState());
    }

    @Test
    void everyoneFeelsThePressure() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);
        BallResult dot = new BallResult(0, false, partner, null);
        BallResult out = new BallResult(0, true, partner, WicketType.BOWLED);

        mind.observe(dot);
        mind.observe(out);

        assertEquals(Pressure.NONE.after(dot).after(out), mind.pressure());
    }

    @Test
    void breakUnsettlesASetBatter() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);
        mind.observe(new BallResult(2, false, batter, null));
        mind.observe(new BallResult(0, false, batter, null));

        mind.observeBreak();

        assertEquals(new BatterState(2, 0, 2), mind.batterState());
    }

    @Test
    void nervesWeighOnTheBattersPressureAndTheBowlersRating() {
        PlayerMind nervous = new PlayerMind(batter, NEUTRAL, 1, 0.5, 0.1, BatterState.NEW, new Pressure(3, 4));
        assertEquals(new Pressure(3, 4, 0.1), nervous.pressure());
        assertEquals(0.1, nervous.nerves());
        assertEquals(1 - 0.5 + 0.1 * PlayerMind.NERVOUS_BOWLING, nervous.bowlingRatingLost(), 1e-12);
        // Kept from over to over: the side's pressure is felt with the player's own nerves
        nervous.settle(NEUTRAL, 0, BatterState.NEW, Pressure.NONE);
        assertEquals(Pressure.NONE.feeling(0.1), nervous.pressure());
        nervous.observe(new BallResult(0, false, batter, null));
        assertEquals(new Pressure(1, 1, 0.1), nervous.pressure());
    }

    @Test
    void aComposedBowlerFeelsTheOccasionLess() {
        Player composed = new Player("Composed", batter.battingAttributes(),
                batter.bowlingAttributes().withDetail(new BowlingDetail(0, 0, 0, 0, 0, 10)));
        PlayerMind mind = new PlayerMind(composed, NEUTRAL, 1, 0.5, 0.1, BatterState.NEW, Pressure.NONE);
        assertEquals(1 - 0.5 + 0.1 * PlayerMind.NERVOUS_BOWLING * 0.5, mind.bowlingRatingLost(), 1e-12);
    }

    @Test
    void aPlayerKeepsTheirConfidenceThroughTheMatch() {
        PlayerMind sure = new PlayerMind(batter, NEUTRAL, 0, 0, 0, 0.4, BatterState.NEW, Pressure.NONE);
        assertEquals(0.4, sure.confidence());
        sure.settle(NEUTRAL, 0, BatterState.faced(10), new Pressure(2, 3));
        sure.observe(new BallResult(0, true, batter, WicketType.BOWLED));
        assertEquals(0.4, sure.confidence());
        assertEquals(0, sure.bowlingRatingLost(), "it isn't taken off the rating, which form already is");
    }

    @Test
    void aBatterAndBowlerFaceEachOtherWithTheirOwnConfidence() {
        PlayerMind sure = new PlayerMind(batter, NEUTRAL, 0, 0, 0, 0.4, BatterState.NEW, Pressure.NONE);
        PlayerMind doubting = new PlayerMind(batter, NEUTRAL, 0, 0, 0, -0.2, BatterState.NEW, Pressure.NONE);
        PlayerMind usual = new PlayerMind(batter, NEUTRAL, 0);
        assertEquals(new Confidence(0.4, -0.2), sure.facing(doubting));
        assertEquals(new Confidence(0, 0.4), usual.facing(sure));
        assertSame(Confidence.NONE, usual.facing(new PlayerMind(batter, NEUTRAL, 0)));
    }

    @Test
    void confidenceIsFromMinusOneToOne() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerMind(batter, NEUTRAL, 0, 0, 0, 1.2, BatterState.NEW, Pressure.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerMind(batter, NEUTRAL, 0, 0, 0, Double.NaN, BatterState.NEW, Pressure.NONE));
    }

    @Test
    void theMostNervousBowlerLosesTwoPoints() {
        assertEquals(2, Temperament.MOST_NERVES * PlayerMind.NERVOUS_BOWLING, 1e-12);
    }

    @Test
    void aCalmPlayerFeelsOnlyTheSidesPressure() {
        PlayerMind calm = new PlayerMind(batter, NEUTRAL, 1, 0.5, BatterState.NEW, new Pressure(3, 4));
        assertEquals(new Pressure(3, 4), calm.pressure());
        assertEquals(0.5, calm.bowlingRatingLost());
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerMind(batter, NEUTRAL, 0, 0, -0.1, BatterState.NEW, Pressure.NONE));
    }

    @Test
    void aBatterAndABowlerFaceEachOtherUnderTheirCaptains() {
        PlayerMind lifted = new PlayerMind(batter, NEUTRAL, 0, 0, 0, 0, 1.5, BatterState.NEW, Pressure.NONE);
        PlayerMind lowered = new PlayerMind(batter, NEUTRAL, 0, 0, 0, 0, -0.5, BatterState.NEW, Pressure.NONE);
        PlayerMind usual = new PlayerMind(batter, NEUTRAL, 0);
        assertEquals(1.5, lifted.lift());
        assertEquals(new Leadership(1.5, -0.5), lifted.facingUnder(lowered));
        assertSame(Leadership.NONE, usual.facingUnder(usual));
    }
}
