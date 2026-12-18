package org.merrihurst.subtletungsten.league.squad;

/**
 * What a club's medical staff do for its players, whatever the sport: shorten a lay-off and help a player shake off
 * what a fixture took out of them. A sport's {@link Conditioning} decides how hurt or tired a fixture leaves someone;
 * this is only how much of it the spending takes away.
 */
public final class Medical {
    /**
     * How much less of a match's effort a player carries into the next for each standard's worth a club spends on
     * its medical staff above the standard, and how much more below it. Physios and fitness staff can't make a spell
     * any less tiring on the day, which is the sport's, but they can help a player shake it off.
     */
    static final double LOAD_PER_MEDICAL_SHARE = 0.2;

    /** Medical spending beyond twice the standard buys nothing more. */
    static final double MOST_MEDICAL_SHARE = 2;

    /** Medical spending a season that does all it can, and the share of a lay-off it saves. */
    static final long FULL_MEDICAL_SPENDING = 200_000;
    static final double MEDICAL_SAVING = 0.4;

    private Medical() {
    }

    /**
     * @param medicalShare a club's medical spending against its division's standard
     * @return the share of a match's effort its players carry into the next: exactly 1 at the standard, so that a club
     * spending it carries tiredness as clubs did before medical spending counted
     */
    public static double loadKept(double medicalShare) {
        return 1 - LOAD_PER_MEDICAL_SHARE * (Math.clamp(medicalShare, 0, MOST_MEDICAL_SHARE) - 1);
    }

    /**
     * @param medicalSpending a club's spending on its medical staff in a season, in pounds
     * @return the share of a lay-off it saves, from 0 to {@value #MEDICAL_SAVING}
     */
    public static double layOffSaving(long medicalSpending) {
        return MEDICAL_SAVING * Math.clamp((double) medicalSpending / FULL_MEDICAL_SPENDING, 0, 1);
    }
}
