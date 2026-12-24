package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchType;

import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.NEW_BALL_OVERS;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.REVERSE_SWING_BUILDS_OVER;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.REVERSE_SWING_FROM;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.SOFT_BALL_OVERS;

/**
 * The state of the ball in words. It lives beside {@link AttributeBasedBallCalculator} and goes by the same ages, so
 * what the user is told can't drift from what the ball does.
 *
 * @param name   e.g. {@code "New ball"} or {@code "Reversing"}
 * @param detail how old the ball is and what that does, in sentences
 */
public record BallCondition(String name, String detail) {

    /**
     * How close a Test's next new ball has to be before it's worth mentioning, in overs.
     */
    private static final int NEW_BALL_DUE_NOTICE = 10;

    /**
     * The condition of the ball if every new one is taken as soon as it's due. A captain may hold one back, so for an
     * innings in play, ask the engine's {@code NewBallRule} which ball is in use.
     *
     * @param oversBowled the overs of the innings finished, so the condition is that of the ball for the over to come,
     *                    or the one in progress
     */
    public static BallCondition of(MatchType type, int oversBowled) {
        return of(type, type.ballAge(oversBowled),
                type.isMultiDay() ? oversBowled / MatchType.OVERS_PER_TEST_BALL : 0);
    }

    /**
     * @param age          how many overs old the ball is
     * @param earlierBalls how many balls the innings used before this one
     */
    public static BallCondition of(MatchType type, int age, int earlierBalls) {
        return of(type, age, earlierBalls, age);
    }

    /**
     * Like {@link #of(MatchType, int, int)}, for a ball that may have been replaced by one that plays older or newer
     * (see the engine's {@code BallChanges}). What it does goes by how old it plays, and when the next new ball is
     * due by how long it has been in use.
     *
     * @param ageInPlay how many overs old the ball plays as
     */
    public static BallCondition of(MatchType type, int age, int earlierBalls, int ageInPlay) {
        return of(type, age, earlierBalls, ageInPlay, false);
    }

    /**
     * Like {@link #of(MatchType, int, int, int)}, for a ball that may be a day-night match's {@link PinkBall}, which
     * hardly reverses however old it gets.
     */
    public static BallCondition of(MatchType type, int age, int earlierBalls, int ageInPlay, boolean pink) {
        String name;
        String effect;
        if (ageInPlay < NEW_BALL_OVERS) {
            // Half way through its spell it's still helping, but calling it new would sound odd
            name = ageInPlay < NEW_BALL_OVERS / 2 ? newBallName(earlierBalls) : "Newish ball";
            effect = "Helping the seamers, a little less as it ages.";
        } else if (ageInPlay == NEW_BALL_OVERS) {
            name = "Older ball";
            effect = "No longer helping the seamers.";
        } else if (ageInPlay < NEW_BALL_OVERS + SOFT_BALL_OVERS) {
            name = "Going soft";
            effect = "Batting against the seamers is getting easier.";
        } else if (ageInPlay <= REVERSE_SWING_FROM) {
            name = "Soft ball";
            effect = "The easiest time to bat against the seamers.";
        } else if (pink) {
            name = "Old pink ball";
            effect = "Soft, and its lacquer keeps it from reversing much.";
        } else if (ageInPlay < REVERSE_SWING_FROM + REVERSE_SWING_BUILDS_OVER) {
            name = "Starting to reverse";
            effect = "Soft, but beginning to reverse swing for the quicker bowlers.";
        } else {
            name = "Reversing";
            effect = "Full reverse swing for the quicker bowlers.";
        }
        if (type.isMultiDay()) {
            effect += wear(ageInPlay);
        }
        StringBuilder detail = new StringBuilder(age == 0 ? "Brand new" : overs(age) + " old");
        if (type.tempo() == MatchType.Tempo.ONE_DAY) {
            detail.append(", with one in use from each end");
        }
        if (ageInPlay != age) {
            detail.append(", but a replacement that plays as if ").append(overs(ageInPlay)).append(" old");
        }
        detail.append(". ").append(effect);
        int untilNewBall = MatchType.OVERS_PER_TEST_BALL - age;
        if (type.isMultiDay() && untilNewBall <= 0) {
            detail.append(" A new ball is due, but the captain is keeping this one for now.");
        } else if (type.isMultiDay() && untilNewBall <= NEW_BALL_DUE_NOTICE) {
            detail.append(" New ball due in ").append(overs(untilNewBall)).append('.');
        }
        return new BallCondition(name, detail.toString());
    }

    /**
     * @return what the ball's wear does beyond its help to the seamers (see {@link BallWear}), in a sentence with a
     * space before it, or an empty string if it does nothing worth mentioning
     */
    private static String wear(int ageInPlay) {
        if (ageInPlay < NEW_BALL_OVERS / 2) {
            return " Hard enough to race off the bat, and too shiny for the spinners to grip.";
        } else if (ageInPlay >= NEW_BALL_OVERS + SOFT_BALL_OVERS && ageInPlay <= REVERSE_SWING_FROM) {
            return " Slower off the bat.";
        } else if (ageInPlay > REVERSE_SWING_FROM) {
            return " Slower off the bat, and rough enough for the spinners to grip.";
        }
        return "";
    }

    private static String newBallName(int earlierBalls) {
        return switch (earlierBalls) {
            case 0 -> "New ball";
            case 1 -> "Second new ball";
            case 2 -> "Third new ball";
            default -> "Another new ball";
        };
    }

    private static String overs(int count) {
        return count + (count == 1 ? " over" : " overs");
    }
}
