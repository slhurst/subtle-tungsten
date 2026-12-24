package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.UnorthodoxOdds;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The rulebook for when a batter plays a ramp, a reverse sweep or a switch hit rather than a shot from the coaching
 * book. It draws nothing: it says how likely each is, and {@link Improvising} decides. How likely goes by, multiplied
 * together:
 * <ul>
 *     <li><b>the occasion</b>: most at the death of a limited-overs innings, by a batter told to attack or facing a free
 *     hit, less by one playing normally, and never by one told to defend. In a multi-day match only one told to attack
 *     tries it, and seldom;</li>
 *     <li><b>the batter</b>: how good they are at it (see {@link UnorthodoxOdds#ability}), how much more they like to
 *     attack than defend, and whether they place the ball or hit it hard: a placer ramps and reverse-sweeps, and a
 *     hitter switch-hits. One who has only just come in looks at a few balls first, but for in a super over, which is
 *     over before they could, and a tailender never tries;</li>
 *     <li><b>the ball</b>: quick bowling is ramped and spin swept, off the lengths and lines it can be;</li>
 *     <li><b>the field</b>: a zone with nobody in it is a temptation, a ring fielder there is one to go over, and a
 *     fielder on the rope puts them off.</li>
 * </ul>
 */
public final class UnorthodoxShots {

    /** How often a good player of it, attacking at the death of a T20, ramps a quick bowler's good ball. */
    static final double RAMP = 0.2;

    /** Like {@link #RAMP}, for reverse-sweeping a spinner. */
    static final double REVERSE_SWEEP = 0.14;

    /** Like {@link #RAMP}, for switch-hitting a spinner, which few batters do and seldom. */
    static final double SWITCH_HIT = 0.025;

    /** A bowler slower than this gives the ball too little pace to be helped over the keeper. */
    static final int QUICK_ENOUGH_TO_RAMP_MPH = 70;

    /** A batter no better at one of these shots than this never tries it. */
    static final int NOVICE = 35;

    /** How far above {@link #NOVICE} a batter must be to try one as often as a good player of it does. */
    static final int PRACTICE = 40;

    /** A batter who has faced fewer balls than this is still having a look. */
    static final int HAVING_A_LOOK = 6;

    /** The most of the balls bowled to them that any batter plays one of these at. */
    static final double MOST = 0.3;

    private UnorthodoxShots() {
    }

    /**
     * What the batter sees of a ball as it's bowled.
     *
     * @param freeHit whether only a run out can get them out, so they've nothing to lose
     */
    public record Ball(Trajectory trajectory, BowlingAttributes bowling, Category category, Field field,
                       MatchType matchType, InningsPhase phase, boolean freeHit) {
        public Ball {
            Objects.requireNonNull(trajectory, "trajectory");
            Objects.requireNonNull(bowling, "bowling");
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(matchType, "matchType");
            Objects.requireNonNull(phase, "phase");
        }
    }

    /**
     * One shot the batter may play at a ball.
     *
     * @param chance how likely they are to, from 0 to 1
     */
    public record Option(ShotKind shot, Zone towards, double chance) {
    }

    /**
     * @param instruction how the batter has been told to play
     * @param ballsFaced  how many balls they've faced this innings
     * @return the unorthodox shots the batter may play at the ball, whose chances come to no more than {@link #MOST},
     * or none
     */
    public static List<Option> options(Ball ball, BattingAttributes batting, BattingAggression instruction,
                                       int ballsFaced) {
        double occasion = occasion(ball, instruction);
        if (occasion == 0) {
            return List.of();
        }
        if (ballsFaced < HAVING_A_LOOK && !ball.matchType().isSuperOver()) {
            occasion /= 2;
        }
        BowlingAttributes bowling = ball.bowling();
        Length length = Length.of(ball.trajectory().landed(), bowling.speedInMph());
        Line line = Line.of(ball.trajectory().landed(), batting.hand());
        List<Option> options = new ArrayList<>(4);
        if (bowling.style().isSpin()) {
            double sweepable = sweepable(length) * reachable(line);
            double reverse = occasion * sweepable * REVERSE_SWEEP * liking(ShotKind.REVERSE_SWEEP, batting);
            add(options, ball.field(), ShotKind.REVERSE_SWEEP, Zone.THIRD_MAN, reverse * 0.6);
            add(options, ball.field(), ShotKind.REVERSE_SWEEP, Zone.POINT, reverse * 0.4);
            double switched = occasion * sweepable * SWITCH_HIT * liking(ShotKind.SWITCH_HIT, batting);
            add(options, ball.field(), ShotKind.SWITCH_HIT, Zone.POINT, switched * 0.5);
            add(options, ball.field(), ShotKind.SWITCH_HIT, Zone.COVER, switched * 0.5);
        } else if (bowling.speedAsMensInMph(ball.category()) >= QUICK_ENOUGH_TO_RAMP_MPH) {
            double ramp = occasion * rampable(length) * RAMP * liking(ShotKind.RAMP, batting);
            add(options, ball.field(), ShotKind.RAMP, Zone.FINE_LEG, ramp * fineLeg(line, length));
            add(options, ball.field(), ShotKind.RAMP, Zone.THIRD_MAN, ramp * third(line));
        }
        return atMost(options);
    }

    private static void add(List<Option> options, Field field, ShotKind shot, Zone towards, double chance) {
        double tempted = chance * temptation(field, towards);
        if (tempted > 0) {
            options.add(new Option(shot, towards, tempted));
        }
    }

    private static List<Option> atMost(List<Option> options) {
        double total = 0;
        for (Option option : options) {
            total += option.chance();
        }
        if (total <= MOST) {
            return options;
        }
        double share = MOST / total;
        return options.stream().map(o -> new Option(o.shot(), o.towards(), o.chance() * share)).toList();
    }

    /**
     * @return how much the moment asks for something different, against attacking at the death of a T20
     */
    private static double occasion(Ball ball, BattingAggression instruction) {
        boolean attacking = ball.freeHit() || instruction == BattingAggression.ATTACK;
        if (!attacking && (instruction == BattingAggression.DEFEND || ball.matchType().isMultiDay())) {
            return 0;
        }
        double format = switch (ball.matchType().tempo()) {
            case TWENTY20 -> 1;
            case ONE_DAY -> 0.7;
            case LONG -> 0.6;
        };
        double stage = switch (ball.phase()) {
            case DEATH_OVERS -> 1;
            case MIDDLE_OVERS -> 0.6;
            case POWERPLAY -> 0.4;
            case NONE -> 0.3;
        };
        return format * stage * (attacking ? 1 : 0.4);
    }

    /**
     * @return how much the batter goes in for the shot, from 0 for a tailender, about 1 for a good player of it
     */
    static double liking(ShotKind shot, BattingAttributes batting) {
        double skill = Math.clamp((UnorthodoxOdds.ability(shot, batting) - NOVICE) / (double) PRACTICE, 0, 1.4);
        double daring = Math.clamp(1 + (batting.aggressiveAbility() - batting.defensiveAbility()) / 40.0, 0.3, 2);
        double hitting = (batting.powerAbility() - batting.overallRating()) / 40.0;
        double touch = Math.clamp(shot == ShotKind.SWITCH_HIT ? 1 + hitting : 1 - hitting, 0.5, 1.5);
        return skill * daring * touch;
    }

    private static double rampable(Length length) {
        return switch (length) {
            case FULL -> 1.2;
            case GOOD -> 1;
            case BACK_OF_LENGTH -> 0.8;
            case FULL_TOSS, SHORT -> 0.5;
            case YORKER -> 0.3;
        };
    }

    /** A bouncer is only ever helped over the slips, and a ball outside off has to be fetched to scoop it to leg. */
    private static double fineLeg(Line line, Length length) {
        if (length == Length.SHORT) {
            return 0;
        }
        return switch (line) {
            case LEG -> 0.9;
            case STUMPS -> 0.7;
            case OFF_CHANNEL -> 0.35;
            case WIDE_DOWN_LEG, WIDE_OUTSIDE_OFF -> 0;
        };
    }

    private static double third(Line line) {
        return switch (line) {
            case OFF_CHANNEL -> 0.65;
            case WIDE_OUTSIDE_OFF -> 0.5;
            case STUMPS -> 0.3;
            case LEG, WIDE_DOWN_LEG -> 0;
        };
    }

    private static double sweepable(Length length) {
        return switch (length) {
            case FULL, GOOD -> 1;
            case FULL_TOSS -> 0.5;
            case YORKER, BACK_OF_LENGTH -> 0.3;
            case SHORT -> 0;
        };
    }

    private static double reachable(Line line) {
        return switch (line) {
            case STUMPS, OFF_CHANNEL -> 1;
            case LEG -> 0.8;
            case WIDE_OUTSIDE_OFF -> 0.5;
            case WIDE_DOWN_LEG -> 0;
        };
    }

    /**
     * @return how much the field tempts the batter to hit there
     */
    private static double temptation(Field field, Zone zone) {
        boolean ring = field.count(zone, Depth.RING) > 0;
        boolean deep = field.count(zone, Depth.DEEP) > 0;
        if (deep) {
            return ring ? 0.1 : 0.25;
        }
        return ring ? 0.8 : 1.5;
    }
}
