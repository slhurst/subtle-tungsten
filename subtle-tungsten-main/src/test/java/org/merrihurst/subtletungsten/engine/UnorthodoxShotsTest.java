package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class UnorthodoxShotsTest {

    private static final BattingAttributes GOOD = new BattingAttributes(80, BattingHand.RIGHT);
    private static final BattingAttributes TAILENDER = new BattingAttributes(20, BattingHand.RIGHT);
    private static final int SET = 20;

    /** Nobody behind square on either side, nor at point. */
    private static final Field OPEN = Field.of(Position.FIRST_SLIP, Position.COVER, Position.EXTRA_COVER,
            Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.LONG_OFF, Position.LONG_ON,
            Position.DEEP_MIDWICKET);
    /** Somebody on the rope wherever the unorthodox shots go. */
    private static final Field GUARDED = Field.of(Position.DEEP_THIRD_MAN, Position.LONG_LEG, Position.DEEP_POINT,
            Position.DEEP_COVER, Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.LONG_OFF,
            Position.LONG_ON);

    private static UnorthodoxShots.Ball ball(BowlingStyle style, Length length, double offsideCm, Field field,
                                             MatchType type, InningsPhase phase, boolean freeHit) {
        BowlingAttributes bowling = new BowlingAttributes(60, BowlingArm.RIGHT, style);
        PitchSpot spot = PitchSpot.forBatter(length.middleM(bowling.speedInMph()), offsideCm, BattingHand.RIGHT);
        return new UnorthodoxShots.Ball(new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE), bowling,
                Category.MEN, field, type, phase, freeHit);
    }

    private static UnorthodoxShots.Ball death(BowlingStyle style, Field field) {
        return ball(style, Length.GOOD, 0, field, MatchType.TWENTY_OVER, InningsPhase.DEATH_OVERS, false);
    }

    private static double total(List<UnorthodoxShots.Option> options) {
        return options.stream().mapToDouble(UnorthodoxShots.Option::chance).sum();
    }

    private static double chance(UnorthodoxShots.Ball ball, BattingAttributes batting, BattingAggression instruction) {
        return total(UnorthodoxShots.options(ball, batting, instruction, SET));
    }

    private static double attacking(UnorthodoxShots.Ball ball) {
        return chance(ball, GOOD, BattingAggression.ATTACK);
    }

    @Test
    void paceIsRampedAndSpinIsSwept() {
        assertEquals(Set.of(ShotKind.RAMP), UnorthodoxShots.options(death(BowlingStyle.FAST, OPEN), GOOD,
                BattingAggression.ATTACK, SET).stream().map(UnorthodoxShots.Option::shot).collect(Collectors.toSet()));
        assertEquals(Set.of(ShotKind.REVERSE_SWEEP, ShotKind.SWITCH_HIT),
                UnorthodoxShots.options(death(BowlingStyle.WRIST_SPIN, OPEN), GOOD, BattingAggression.ATTACK, SET)
                        .stream().map(UnorthodoxShots.Option::shot).collect(Collectors.toSet()));
    }

    @Test
    void anOpenFieldTemptsAndAGuardedOneDoesNot() {
        for (BowlingStyle style : List.of(BowlingStyle.FAST, BowlingStyle.FINGER_SPIN)) {
            assertTrue(attacking(death(style, OPEN)) > 4 * attacking(death(style, GUARDED)), style.name());
        }
    }

    @Test
    void theyAreForAttackingAndTheDeath() {
        UnorthodoxShots.Ball death = death(BowlingStyle.FAST, OPEN);
        assertTrue(attacking(death) > 2 * chance(death, GOOD, BattingAggression.NEUTRAL));
        assertEquals(0, chance(death, GOOD, BattingAggression.DEFEND));
        for (InningsPhase phase : List.of(InningsPhase.MIDDLE_OVERS, InningsPhase.POWERPLAY)) {
            assertTrue(attacking(death) > attacking(ball(BowlingStyle.FAST, Length.GOOD, 0, OPEN,
                    MatchType.TWENTY_OVER, phase, false)), phase.name());
        }
        assertTrue(attacking(death) > attacking(ball(BowlingStyle.FAST, Length.GOOD, 0, OPEN, MatchType.FIFTY_OVER,
                InningsPhase.DEATH_OVERS, false)));
    }

    @Test
    void onlyABatterToldToAttackTriesOneInAMultiDayMatch() {
        UnorthodoxShots.Ball test = ball(BowlingStyle.FINGER_SPIN, Length.GOOD, 0, OPEN, MatchType.TEST,
                InningsPhase.NONE, false);
        assertEquals(0, chance(test, GOOD, BattingAggression.NEUTRAL));
        assertTrue(attacking(test) > 0);
        assertTrue(attacking(test) < attacking(death(BowlingStyle.FINGER_SPIN, OPEN)) / 3);
    }

    @Test
    void aFreeHitIsPlayedAsIfAttackingWhateverTheBatterWasTold() {
        UnorthodoxShots.Ball free = ball(BowlingStyle.FAST, Length.GOOD, 0, OPEN, MatchType.TWENTY_OVER,
                InningsPhase.DEATH_OVERS, true);
        assertEquals(attacking(death(BowlingStyle.FAST, OPEN)), chance(free, GOOD, BattingAggression.DEFEND));
    }

    @Test
    void aTailenderNeverTriesAndANewBatterLooksFirst() {
        UnorthodoxShots.Ball death = death(BowlingStyle.FAST, OPEN);
        assertEquals(0, chance(death, TAILENDER, BattingAggression.ATTACK));
        // Told to play normally, as attacking is held at the most a batter tries
        assertEquals(chance(death, GOOD, BattingAggression.NEUTRAL) / 2,
                total(UnorthodoxShots.options(death, GOOD, BattingAggression.NEUTRAL, 0)), 1e-9);
    }

    @Test
    void aBallDownLegCannotBeReachedAndABouncerGoesOnlyToThird() {
        for (BowlingStyle style : List.of(BowlingStyle.FAST, BowlingStyle.FINGER_SPIN)) {
            assertEquals(0, attacking(ball(style, Length.GOOD, -60, OPEN, MatchType.TWENTY_OVER,
                    InningsPhase.DEATH_OVERS, false)), style.name());
        }
        UnorthodoxShots.Ball bouncer = ball(BowlingStyle.FAST, Length.SHORT, 0, OPEN, MatchType.TWENTY_OVER,
                InningsPhase.DEATH_OVERS, false);
        assertEquals(List.of(Zone.THIRD_MAN), UnorthodoxShots.options(bouncer, GOOD, BattingAggression.ATTACK, SET)
                .stream().map(UnorthodoxShots.Option::towards).toList());
    }

    @Test
    void everyKindOfBallHasASensibleChance() {
        for (BowlingStyle style : BowlingStyle.values()) {
            for (Length length : Length.values()) {
                for (double line : new double[]{-60, -14, 0, 20, 50}) {
                    for (BattingAttributes batting : List.of(GOOD, TAILENDER,
                            new BattingAttributes(100, BattingHand.RIGHT))) {
                        double chance = chance(ball(style, length, line, OPEN, MatchType.TWENTY_OVER,
                                InningsPhase.DEATH_OVERS, false), batting, BattingAggression.ATTACK);
                        assertTrue(chance >= 0 && chance <= UnorthodoxShots.MOST + 1e-9, style + " " + length);
                    }
                }
            }
        }
    }

    @Test
    void improvisingChoosesEachShotAboutAsOftenAsItsChance() {
        List<UnorthodoxShots.Option> options = List.of(
                new UnorthodoxShots.Option(ShotKind.REVERSE_SWEEP, Zone.THIRD_MAN, 0.2),
                new UnorthodoxShots.Option(ShotKind.SWITCH_HIT, Zone.COVER, 0.05));
        Improvising improvising = Improvising.seeded(new SplittableRandom(3));
        int[] chosen = new int[2];
        for (int i = 0; i < 20_000; i++) {
            UnorthodoxShots.Option option = improvising.choose(options);
            if (option != null) {
                chosen[options.indexOf(option)]++;
            }
        }
        assertEquals(4_000, chosen[0], 250);
        assertEquals(1_000, chosen[1], 150);
    }

    @Test
    void batterWhoNeverImprovisesPlaysOrthodoxShotsAndSoDoesOneWithNoOptions() {
        List<UnorthodoxShots.Option> certain = List.of(
                new UnorthodoxShots.Option(ShotKind.RAMP, Zone.FINE_LEG, 1));
        assertNull(Improvising.never().choose(certain));
        assertFalse(Improvising.never().improvises());
        assertNull(Improvising.unseeded().choose(List.of()));
        assertEquals(certain.getFirst(), Improvising.unseeded().choose(certain));
        assertEquals(certain.getFirst(), Improvising.forMatch(4).choose(certain));
    }

    @Test
    void aSuperOverIsAllDeathWithNoTimeForALook() {
        InningsPhase phase = InningsPhase.of(MatchType.SUPER_OVER, 1, 0);
        for (BowlingStyle style : List.of(BowlingStyle.FAST, BowlingStyle.WRIST_SPIN)) {
            UnorthodoxShots.Ball superOver = ball(style, Length.GOOD, 0, OPEN, MatchType.SUPER_OVER, phase, false);
            assertEquals(attacking(death(style, OPEN)),
                    total(UnorthodoxShots.options(superOver, GOOD, BattingAggression.ATTACK, 0)), style.name());
            assertTrue(total(UnorthodoxShots.options(death(style, OPEN), GOOD, BattingAggression.ATTACK, 0))
                    < attacking(death(style, OPEN)), "a new batter in the match itself has a look");
        }
    }
}
