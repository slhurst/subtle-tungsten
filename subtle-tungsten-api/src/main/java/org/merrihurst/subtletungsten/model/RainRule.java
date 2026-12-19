package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.league.Category;

/**
 * The DLS-style rule that revises a limited-overs target when rain takes overs away. It has the shape of the published
 * Standard Edition, but the constants are fitted to how this engine scores (by the main module's
 * {@code RainRuleCalibrationTest}), so it isn't the official table. The ground and pitch are ignored, as in the real
 * method.
 * <p>
 * Its measure is <em>resources</em>: the share of an innings' scoring still to come, which depends on the overs left
 * and the wickets lost. A side with a full innings has 1. Each stoppage takes away what the side had just before it,
 * less what it has just after ({@link #resourcesLost}), so an innings' resources are 1 less all it has lost. That
 * covers a delayed start, and a chase given fewer overs than the format's, which lose overs with no wickets down
 * before a ball is bowled.
 * <p>
 * Stoppages only come between overs, so overs are whole. They are the format's own overs, of five balls in the
 * hundred.
 * <p>
 * Women's cricket scores differently, so it has constants of its own, fitted the same way, and a rain-hit women's
 * match never uses the men's ({@code docs/womens-cricket.md}).
 */
public final class RainRule {

    private static final int WICKETS = 10;

    /**
     * Lets a whole number of runs that floating point has put a whisker short still count as that number.
     */
    private static final double ROUNDING = 1e-9;

    // Each array has a figure for each number of wickets lost, from none to nine. Neither Z0 nor Z0 * b ever rises
    // from one to the next, which is what keeps a lost wicket from ever adding resources.
    private static final RainRule FIFTY_OVER = new RainRule(50, 260,
            new double[]{386.3, 343.2, 286.4, 228.5, 179.9, 135.2, 100.2, 70.3, 48.6, 25.6},
            new double[]{0.0233, 0.0257, 0.0308, 0.0386, 0.0490, 0.0612, 0.0805, 0.1054, 0.1344, 0.1933});
    private static final RainRule TWENTY_OVER = new RainRule(20, 141,
            new double[]{208.6, 208.5, 176.1, 139.5, 109.2, 83.5, 59.8, 40.1, 26.9, 15.0},
            new double[]{0.0582, 0.0513, 0.0594, 0.0750, 0.0944, 0.1164, 0.1608, 0.2277, 0.3033, 0.4403});

    private static final RainRule WOMENS_FIFTY_OVER = new RainRule(50, 205,
            new double[]{273.9, 238.8, 207.1, 165.4, 135.6, 100.4, 80.9, 53.8, 39.9, 20.6},
            new double[]{0.0295, 0.0337, 0.0377, 0.0472, 0.0563, 0.0717, 0.0806, 0.1135, 0.1241, 0.1740});
    private static final RainRule WOMENS_TWENTY_OVER = new RainRule(20, 118,
            new double[]{166.4, 166.0, 139.5, 112.2, 89.4, 66.0, 53.9, 35.0, 24.5, 12.7},
            new double[]{0.0640, 0.0573, 0.0659, 0.0819, 0.0993, 0.1294, 0.1425, 0.2129, 0.2881, 0.4565});

    private final int overs;
    /** How much of a six-ball over each of the format's overs is. */
    private final double overSize;
    private final double averageScore;
    private final double[] z0;
    private final double[] b;

    private RainRule(int overs, double averageScore, double[] z0, double[] b) {
        this(overs, 1, averageScore, z0, b);
    }

    private RainRule(int overs, double overSize, double averageScore, double[] z0, double[] b) {
        this.overs = overs;
        this.overSize = overSize;
        this.averageScore = averageScore;
        this.z0 = z0;
        this.b = b;
    }

    /**
     * @return the rule for a limited-overs format
     * @throws IllegalArgumentException for a multi-day match, where lost time needs no target
     */
    public static RainRule of(MatchType type) {
        return of(type, Category.MEN);
    }

    /**
     * @return the rule for a limited-overs format of the category's game
     * @throws IllegalArgumentException for a multi-day match, where lost time needs no target
     */
    public static RainRule of(MatchType type, Category category) {
        boolean women = category == Category.WOMEN;
        RainRule fitted = switch (type.tempo()) {
            case ONE_DAY -> women ? WOMENS_FIFTY_OVER : FIFTY_OVER;
            case TWENTY20 -> women ? WOMENS_TWENTY_OVER : TWENTY_OVER;
            case LONG -> throw new IllegalArgumentException(type.getLabel() + " matches have no rain rule");
        };
        return fitted.forInningsOf(type.maxOvers(), type.ballsPerOver());
    }

    /**
     * The same curves for an innings of another length. An over of fewer than six balls is that much less of an over,
     * and an average score is what these curves give for the innings' length.
     */
    private RainRule forInningsOf(int inningsOvers, int ballsPerOver) {
        double size = ballsPerOver / 6.0;
        if (inningsOvers == overs && ballsPerOver == 6) {
            return this;
        }
        double average = averageScore * runsToCome(inningsOvers * size, 0) / runsToCome(overs, 0);
        return new RainRule(inningsOvers, size, average, z0, b);
    }

    /**
     * @param oversLeft   how many overs the side has still to face
     * @param wicketsLost how many wickets it has lost, from 0 to 10
     * @return the resources it has left: 1 for a full innings with no wickets down, and 0 with no overs or no wickets
     * left
     */
    public double resources(int oversLeft, int wicketsLost) {
        if (oversLeft < 0 || oversLeft > overs) {
            throw new IllegalArgumentException("Overs left must be from 0 to " + overs + ", not " + oversLeft);
        }
        if (wicketsLost < 0 || wicketsLost > WICKETS) {
            throw new IllegalArgumentException("Wickets lost must be from 0 to " + WICKETS + ", not " + wicketsLost);
        }
        return wicketsLost == WICKETS ? 0 : runsToCome(oversLeft, wicketsLost) / runsToCome(overs, 0);
    }

    private double runsToCome(double oversLeft, int wicketsLost) {
        return z0[wicketsLost] * -Math.expm1(-b[wicketsLost] * oversLeft * overSize);
    }

    /**
     * The resources one stoppage takes from the innings it interrupts, whichever innings that is. A stoppage that ends
     * the innings leaves no overs.
     *
     * @param oversLeftBefore how many overs the side had still to face when play stopped
     * @param oversLeftAfter  how many it has when play starts again
     * @param wicketsLost     how many wickets it had lost
     * @throws IllegalArgumentException if the stoppage would add overs
     */
    public double resourcesLost(int oversLeftBefore, int oversLeftAfter, int wicketsLost) {
        if (oversLeftAfter > oversLeftBefore) {
            throw new IllegalArgumentException("A stoppage can't add overs");
        }
        return resources(oversLeftBefore, wicketsLost) - resources(oversLeftAfter, wicketsLost);
    }

    /**
     * The runs the side batting second needs to win. With less to bat with than the first side had, its target shrinks
     * in proportion. With more, it grows by what an average side would score with the extra, as scaling up a big or
     * small first innings would distort it.
     *
     * @param firstInningsRuns the first side's score
     * @param firstResources   the resources the first side had: 1 less what its stoppages took
     * @param secondResources  the resources the second side has, likewise
     */
    public int target(int firstInningsRuns, double firstResources, double secondResources) {
        if (firstInningsRuns < 0 || !(firstResources > 0) || !(secondResources >= 0)) {
            throw new IllegalArgumentException("There's no target from " + firstInningsRuns + " runs off "
                    + firstResources + " resources, chased with " + secondResources);
        }
        double toTie = secondResources <= firstResources
                ? firstInningsRuns * secondResources / firstResources
                : firstInningsRuns + averageScore * (secondResources - firstResources);
        return (int) Math.floor(toTie + ROUNDING) + 1;
    }

    /**
     * The score that ties a chase stopped where it stands: more wins and fewer loses. It goes by the resources the
     * side has used, so once none are left it's one short of the {@linkplain #target target}.
     *
     * @param firstInningsRuns the first side's score
     * @param firstResources   the resources the first side had
     * @param secondResources  the resources the second side has for its whole innings, counting only the stoppages
     *                         that had come by this point
     * @param oversLeft        how many overs the second side still has to face
     * @param wicketsLost      how many wickets it has lost
     */
    public int parScore(int firstInningsRuns, double firstResources, double secondResources, int oversLeft,
                        int wicketsLost) {
        double used = Math.max(0, secondResources - resources(oversLeft, wicketsLost));
        return target(firstInningsRuns, firstResources, used) - 1;
    }

    /**
     * @return what a side scores on average from a full first innings, as fitted
     */
    public double averageScore() {
        return averageScore;
    }
}
