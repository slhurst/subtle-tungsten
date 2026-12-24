package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;

/**
 * What playing a shot that isn't in the coaching book does to a ball's odds: the ramp, the reverse sweep and the switch
 * hit. Each scores off fewer balls and gets the batter out more often than the shot they would have played, and what
 * makes it worth playing is where it goes: the odds judge the field on the zone it's aimed at (see {@link FieldOdds}),
 * so into an open one it finds the rope more often, and into a guarded one it doesn't. So the shots move runs and
 * wickets about rather than adding either, which {@code docs/unorthodox-shots.md} has the figures for.
 * <p>
 * They also change how the batter gets out: one who moves across to ramp leaves the stumps open, and one who sweeps has
 * the front pad in the way of them.
 *
 * @param scoring how it scales the runs off the ball
 * @param wickets multiplies the chance of a wicket
 * @param bowled  multiplies the bowled share of the dismissal mix
 * @param lbw     multiplies the LBW share
 * @param stumped multiplies the stumped share
 */
public record UnorthodoxOdds(Approach scoring, double wickets, double bowled, double lbw, double stumped) {

    private static final UnorthodoxOdds NONE = new UnorthodoxOdds(Approach.NEUTRAL, 1, 1, 1, 1);

    /*
     * How often a mistimed one goes to each zone, relative to the others, in the order of Zone's constants. They're only
     * for finding who catches it when nobody stands where it was aimed, so no zone is left out altogether.
     */
    private static final int[] RAMPED = {1, 1, 1, 3, 6, 14, 1, 1, 4, 14};
    private static final int[] REVERSED = {1, 1, 4, 14, 12, 12, 1, 1, 3, 4};
    private static final int[] SWITCHED = {2, 4, 14, 14, 4, 2, 1, 2, 2, 1};

    static UnorthodoxOdds of(Delivery delivery) {
        return of(delivery.shot(), delivery.batter().battingAttributes());
    }

    static UnorthodoxOdds of(ShotKind shot, BattingAttributes batting) {
        double skill = Math.clamp(ability(shot, batting) / 100.0, 0, 1);
        return switch (shot) {
            case ORTHODOX -> NONE;
            case RAMP -> new UnorthodoxOdds(new Approach(1, 0.75 + 0.2 * skill, 1.1 + 0.3 * skill, 0.8),
                    1.4 - 0.44 * skill, 1.1, 0.9, 1);
            case REVERSE_SWEEP -> new UnorthodoxOdds(new Approach(1, 0.85 + 0.2 * skill, 0.9 + 0.25 * skill, 0.4),
                    1.36 - 0.4 * skill, 0.7, 1.4, 0.5);
            case SWITCH_HIT -> new UnorthodoxOdds(new Approach(1, 0.7 + 0.2 * skill, 1.1 + 0.4 * skill, 1.4),
                    2.15 - 0.6 * skill, 1, 1.1, 1);
        };
    }

    /**
     * How good a batter is at one of these shots, from 0 to 100. Nobody rates batters at them, so it follows from what
     * they are rated at: all of them take a batter who can attack, the ramp one who sees pace early and the others one
     * who can play spin, and a switch hit is hit as hard as they can, so it takes power too. Their overall rating for an
     * orthodox shot, which nothing asks.
     */
    public static int ability(ShotKind shot, BattingAttributes batting) {
        return switch (shot) {
            case ORTHODOX -> batting.overallRating();
            case RAMP -> (batting.aggressiveAbility() + batting.seamAbility()) / 2;
            case REVERSE_SWEEP -> (batting.aggressiveAbility() + batting.spinAbility()) / 2;
            case SWITCH_HIT -> (batting.aggressiveAbility() + batting.spinAbility() + batting.powerAbility()) / 3;
        };
    }

    /**
     * @return how often a mistimed shot of this kind goes to each zone, relative to the others, in the order of
     * {@code Zone}'s constants, or {@code null} for an orthodox one, which goes by the ball's line and length (see
     * {@link ShotZones})
     */
    public static int[] mishits(ShotKind shot) {
        return switch (shot) {
            case ORTHODOX -> null;
            case RAMP -> RAMPED.clone();
            case REVERSE_SWEEP -> REVERSED.clone();
            case SWITCH_HIT -> SWITCHED.clone();
        };
    }

    /**
     * @return the dismissal mix of a ball that shot is played at, given the mix for the ball
     */
    DismissalMix applyTo(DismissalMix mix) {
        // Left alone for an orthodox shot, so that no rounding can change which dismissal a seeded roll gives
        return this == NONE ? mix : mix.landed(bowled, lbw, stumped);
    }
}
