package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;

/**
 * Factors that scale the odds of a ball, on top of the batter's edge over the bowler: how the batter is playing, how
 * settled they are, the field and so on.
 *
 * @param wicketFactor   multiplies the chance of a wicket
 * @param scoringFactor  multiplies the chance of scoring off a ball
 * @param boundaryFactor multiplies the share of scoring balls that go for 4 or 6
 * @param sixFactor      multiplies the share of those 4s and 6s that are 6s (see {@link RunOdds})
 */
record Approach(double wicketFactor, double scoringFactor, double boundaryFactor, double sixFactor) {
    static final Approach NEUTRAL = new Approach(1, 1, 1);

    /**
     * How much a batter's share of 4s and 6s grows for each point their power is above their overall rating, or shrinks
     * for each point below.
     */
    static final double BOUNDARIES_PER_POWER_POINT = 0.01;

    /**
     * How much less often a batter scores off a ball for each point their power is above their overall rating, or more
     * often for each point below. It about cancels what {@link #BOUNDARIES_PER_POWER_POINT} is worth in runs, so power
     * changes how a batter scores much more than how fast.
     */
    static final double SCORING_PER_POWER_POINT = 0.003;

    /**
     * The most points between a batter's power and their overall rating that count, so the most one-sided hitter or
     * nudger still plays something like cricket.
     */
    static final int MOST_POWER_POINTS = 40;

    // The field in each phase of a limited-overs innings (see inPhase). The wicket factor only ever adds or takes away
    // catches, so the other dismissals are as likely in every phase: the powerplay takes away catches worth 15% of all
    // wickets, with 5% more balls scored off and 30% more of those in boundaries; the middle overs have 2% fewer
    // scored off and 10% fewer boundaries; and the death overs add catches worth 65% of all wickets. They were tuned
    // so each format's averages stay in range (see CalibrationReport).
    //
    // The powerplay once had 10% more wickets and the death overs no more than the middle. A T20 then lost a wicket
    // every 11 balls of its powerplay and every 18 at the death, the reverse of the real game, so its cheapest runs
    // came last: a side that won a chase early never batted through them, and runs per wicket batting second were
    // well under batting first's. It also gave the opening seamers so many of the wickets that spinners took under a
    // fifth of a T20's.
    private static final Approach POWERPLAY = new Approach(0.85, 1.05, 1.3);
    private static final Approach DEATH_OVERS = new Approach(1.65, 1, 1);
    private static final Approach MIDDLE_OVERS = new Approach(1.0, 0.98, 0.9);

    /**
     * How a free hit scales the odds on top of attacking, which {@code OverCalculator} has the batter do: with nothing
     * to lose but a run out, they swing at more balls and harder, so more go for 4 or 6. Free hits in T20s go for
     * a little over two runs a ball, more than a third of them boundaries, which this gives a 70-rated batter. The
     * wicket factor is left alone: the wickets attacking brings are swings and misses, dot balls off a free hit.
     */
    static final Approach FREE_HIT = new Approach(1, 1.15, 1.5);

    /**
     * An approach that leaves the split between 4s and 6s as the format has it.
     */
    Approach(double wicketFactor, double scoringFactor, double boundaryFactor) {
        this(wicketFactor, scoringFactor, boundaryFactor, 1);
    }

    /**
     * @return the scoring, boundary and six odds of this approach scaled by {@code field}'s, for the runs off a ball
     * bowled with that field, at that ground, or by a batter with that {@link #power power}. The wicket
     * factor stays this one's, as {@link BallOdds#wicket(java.util.random.RandomGenerator, double, Approach, double)}
     * applies the field's itself.
     */
    Approach withField(Approach field) {
        return new Approach(wicketFactor, scoringFactor * field.scoringFactor(),
                boundaryFactor * field.boundaryFactor(), sixFactor * field.sixFactor());
    }

    /**
     * @return this approach with the chance of a wicket multiplied by {@code factor}
     */
    Approach withWickets(double factor) {
        return new Approach(wicketFactor * factor, scoringFactor, boundaryFactor, sixFactor);
    }

    /**
     * Attacking scores more, especially in boundaries, and gets out more; defending the reverse. The better the
     * batter's ability at that approach, the more it gains and the less it costs: a 100-rated attacker scores
     * faster than a 0-rated one and gets out less often doing it; a 100-rated defender is harder to dismiss and
     * gives up fewer runs.
     *
     * @param ability the batter's aggressive ability when attacking, or defensive ability when defending, 0–100
     */
    static Approach of(BattingAggression aggression, int ability) {
        double skill = Math.clamp(ability / 100.0, 0, 1);
        return switch (aggression) {
            case ATTACK -> new Approach(1.8 - 0.6 * skill, 1.1 + 0.15 * skill, 1.3 + 0.5 * skill);
            case NEUTRAL -> NEUTRAL;
            case DEFEND -> new Approach(0.8 - 0.3 * skill, 0.6 + 0.2 * skill, 0.5 + 0.3 * skill);
        };
    }

    /**
     * @return this approach with each of its factors multiplied by {@code other}'s
     */
    Approach times(Approach other) {
        return new Approach(wicketFactor * other.wicketFactor, scoringFactor * other.scoringFactor,
                boundaryFactor * other.boundaryFactor);
    }

    /**
     * How playing the field scales the odds, on top of how the batter has been told to play. Each reading gives
     * something up for what it gains, and the better the batter at what it asks of them, the more it gains:
     * running for working the singles, aggression for hitting over the top, and defence for soft hands.
     * <p>
     * Working the singles scores off more balls but sends fewer to the rope, and is out no more often than
     * usual: the wickets it saves come from aiming away from the ring's catchers. Hitting over the
     * top finds more boundaries and is caught more often. Soft hands get out less and score less. Against the
     * short-ball trap, hooking (by short-ball ability) finds more boundaries and is caught more often, the more so
     * the worse the batter is at it, and ducking (by short-ball ability too) gives the trap fewer catches but
     * scores off fewer balls. Hitting into the open side of a packed field (by aggression) scores off more balls
     * and is out a little more often, playing against the line. Where the batter aims (see {@code Strokeplay})
     * adds to the singles and the boundaries when the ball lands, as the gaps they aim at have nobody to stop it.
     */
    static Approach of(FieldReading reading, BattingAttributes batting) {
        return of(reading, switch (reading) {
            case NONE -> batting.overallRating();
            case WORK_SINGLES -> batting.runningAbility();
            case TAKE_ON, INTO_THE_OFF_SIDE, INTO_THE_LEG_SIDE -> batting.aggressiveAbility();
            case SOFT_HANDS -> batting.defensiveAbility();
            case HOOK, DUCK -> batting.shortBallAbility();
        });
    }

    /**
     * Like {@link #of(FieldReading, BattingAttributes)}, for a batter whose ability at what the reading asks of
     * them is given, 0–100.
     */
    static Approach of(FieldReading reading, int ability) {
        double skill = Math.clamp(ability / 100.0, 0, 1);
        return switch (reading) {
            case NONE -> NEUTRAL;
            case WORK_SINGLES -> new Approach(1, 1.02 + 0.05 * skill, 0.8);
            case TAKE_ON -> new Approach(1.25 - 0.15 * skill, 1, 1.15 + 0.2 * skill);
            case SOFT_HANDS -> new Approach(0.95 - 0.05 * skill, 0.88 + 0.04 * skill, 0.85);
            case HOOK -> new Approach(1.3 - 0.2 * skill, 1, 1.15 + 0.25 * skill);
            case DUCK -> new Approach(0.95 - 0.1 * skill, 0.85, 0.75);
            case INTO_THE_OFF_SIDE, INTO_THE_LEG_SIDE -> new Approach(1.1 - 0.05 * skill, 1.03 + 0.05 * skill, 1);
        };
    }

    /**
     * Like {@link #of(BattingAggression, int)}, with the ability that suits the approach: the batter's aggressive
     * ability when attacking (or playing neutral, when it doesn't matter), and defensive ability when defending.
     */
    static Approach of(BattingAggression aggression, BattingAttributes batting) {
        return of(aggression, aggression == BattingAggression.DEFEND ? batting.defensiveAbility() : batting.aggressiveAbility());
    }

    /**
     * How the field in each phase of a limited-overs innings scales the odds, on top of the batter's approach. With
     * only two fielders out in the powerplay, more shots reach the boundary, and fewer are caught, as a ball hit over
     * the ring lands safe. In the middle overs the field spreads out, so boundaries are harder to find and batters
     * settle for singles. The death overs keep the middle overs' field, but the batters attack (see
     * {@code SituationalBattingApproachChooser}), so the boundary share there is left as it is, and more of what they
     * hit in the air goes to the fielders on the rope. Over a whole innings the phases about cancel out, so averages
     * stay close to where they were before phases counted.
     */
    static Approach inPhase(InningsPhase phase) {
        return switch (phase) {
            case POWERPLAY -> POWERPLAY;
            case MIDDLE_OVERS -> MIDDLE_OVERS;
            case DEATH_OVERS -> DEATH_OVERS;
            case NONE -> Approach.NEUTRAL;
        };
    }

    /**
     * How a batter's power shifts the odds: more of their scoring shots go for 4 or 6, but they score off fewer balls,
     * while one who'd rather rotate the strike does the reverse. {@link Approach#NEUTRAL} when their power equals their
     * overall rating.
     */
    static Approach power(BattingAttributes batting) {
        int gap = Math.clamp(batting.powerAbility() - batting.overallRating(), -MOST_POWER_POINTS, MOST_POWER_POINTS);
        return new Approach(1, 1 - gap * SCORING_PER_POWER_POINT, 1 + gap * BOUNDARIES_PER_POWER_POINT);
    }
}
