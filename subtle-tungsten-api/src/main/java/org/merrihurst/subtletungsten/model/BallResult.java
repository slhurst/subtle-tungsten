package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * What happened off one delivery, including a wide or no-ball that has to be bowled again.
 *
 * @param runs           every run the batting side scored off the delivery, extras included, so it adds straight onto
 *                       the total. On a run out, the runs completed before it
 * @param batter         the batter on strike
 * @param wicketType     how the {@linkplain #dismissed() batter out} was out, or {@code null} if {@code wicket} is false
 * @param fielder        the fielder involved in the dismissal (catch, stumping or run out), or {@code null} if there
 *                       wasn't one
 * @param extra          the kind of extra the runs were, or {@code null} if they were all off the bat. For a no-ball,
 *                       any runs beyond the one-run penalty are the batter's
 * @param nonStriker     who was at the non-striker's end, or {@code null} if it isn't known. The ball calculators don't
 *                       know, so {@code OverCalculator} fills it in
 * @param nonStrikerOut  whether the wicket was the non-striker's rather than the striker's, which only a run out can be
 * @param missed         the chance the fielding side let go off this delivery, or {@code null} if there wasn't one. It
 *                       changes nothing in the score
 * @param appeal         the appeal for LBW or a catch behind that the umpire decided, or {@code null} if there wasn't
 *                       one. The rest of the ball is how things stand: as given, or as a review left them
 * @param trajectory     where the ball was aimed and what it did, or {@code null} if that wasn't modelled. The ball
 *                       calculators are told it rather than making it, so {@code OverCalculator} fills it in
 * @param shot           where the ball went once played, which may be {@link Shot#NOWHERE}, or {@code null} if that
 *                       wasn't modelled. {@code OverCalculator} fills it in, after the ball is fielded
 * @param retired        how the ball hurt the batter on strike, who retires hurt once it's over, or {@code null} if it
 *                       didn't. It's never a wicket or an appeal too
 * @param fumble         the fielder's error that gave away some of the runs, or {@code null} if there wasn't one. It's
 *                       only ever off the bat, so never on a wicket, an appeal, a missed chance or an extra
 * @param rareCall       the short run or penalty the umpires signalled, or {@code null} if, as nearly always, there was
 *                       none. Penalty runs to the batting side are in {@code runs}; those to the fielding side aren't.
 *                       It never comes with a wicket, an appeal, a missed chance, an extra or a fumble
 */
public record BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                         Player nonStriker, boolean nonStrikerOut, MissedChance missed, Appeal appeal,
                         Trajectory trajectory, Shot shot, RetiredHurt retired, Fumble fumble,
                         RareCall rareCall) {

    public BallResult {
        if (nonStrikerOut && wicketType != WicketType.RUN_OUT) {
            throw new IllegalArgumentException("Only a run out can dismiss the non-striker");
        }
        if (wicket && missed != null) {
            throw new IllegalArgumentException("A wicket can't also be a missed chance");
        }
        if (appeal != null && (runs != 0 || extra != null || missed != null || nonStrikerOut
                || wicket != appeal.standsAsOut())) {
            throw new IllegalArgumentException("An appeal is for a wicket or a dot ball, as it was decided");
        }
        if (retired != null && (wicket || appeal != null)) {
            throw new IllegalArgumentException("A batter out or appealed against doesn't retire hurt off the ball");
        }
        if (fumble != null && (wicket || appeal != null || missed != null || extra != null || fumble.runs() > runs)) {
            throw new IllegalArgumentException("A fumble gives away runs off the bat, and only some of the ball's");
        }
        if (rareCall != null) {
            checkRareCall(rareCall, runs, wicket || appeal != null || missed != null || extra != null || fumble != null);
        }
    }

    private static void checkRareCall(RareCall call, int runs, boolean anythingElse) {
        // Only a two or a three has a turn to fall short at, which leaves one or two, and the penalties are kept to
        // balls with no other runs
        boolean possible = call == RareCall.SHORT_RUN ? runs == 1 || runs == 2 : runs == call.toBattingSide();
        if (anythingElse || !possible) {
            throw new IllegalArgumentException(call + " can't be called on a ball like this");
        }
    }

    /**
     * A ball the umpires called nothing rare on.
     */
    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                      Player nonStriker, boolean nonStrikerOut, MissedChance missed, Appeal appeal,
                      Trajectory trajectory, Shot shot, RetiredHurt retired, Fumble fumble) {
        this(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed, appeal, trajectory,
                shot, retired, fumble, null);
    }

    /**
     * A ball the fielders made no error on.
     */
    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                      Player nonStriker, boolean nonStrikerOut, MissedChance missed, Appeal appeal,
                      Trajectory trajectory, Shot shot, RetiredHurt retired) {
        this(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed, appeal, trajectory,
                shot, retired, null);
    }

    /**
     * A ball that hurt nobody.
     */
    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                      Player nonStriker, boolean nonStrikerOut, MissedChance missed, Appeal appeal,
                      Trajectory trajectory, Shot shot) {
        this(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed, appeal, trajectory,
                shot, null);
    }

    /**
     * A ball whose path may be modelled, but not where it went once played.
     */
    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                      Player nonStriker, boolean nonStrikerOut, MissedChance missed, Appeal appeal,
                      Trajectory trajectory) {
        this(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed, appeal, trajectory,
                null);
    }

    /**
     * A ball whose path isn't modelled.
     */
    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                      Player nonStriker, boolean nonStrikerOut, MissedChance missed, Appeal appeal) {
        this(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed, appeal, null);
    }

    /**
     * A ball without an appeal.
     */
    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra,
                      Player nonStriker, boolean nonStrikerOut, MissedChance missed) {
        this(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed, null);
    }

    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType) {
        this(runs, wicket, batter, wicketType, null, null);
    }

    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra) {
        this(runs, wicket, batter, wicketType, fielder, extra, null, false, null);
    }

    /**
     * A run out, after the batters had completed some runs.
     *
     * @param runs          the runs completed before the run out, which count and are the striker's
     * @param nonStrikerOut whether it's the non-striker who is out rather than the striker
     */
    public static BallResult runOut(int runs, Player batter, boolean nonStrikerOut) {
        return new BallResult(runs, true, batter, WicketType.RUN_OUT, null, null, null, nonStrikerOut, null);
    }

    /**
     * A delivery that ended in an extra and no wicket.
     *
     * @param runs every run scored, including the penalty for a wide or no-ball, and for a no-ball the batter's runs
     */
    public static BallResult extra(Extra extra, int runs, Player batter) {
        if (extra.rebowled() && runs < 1) {
            throw new IllegalArgumentException("A " + extra + " always costs at least the one-run penalty");
        }
        return new BallResult(runs, false, batter, null, null, extra);
    }

    /**
     * A dot ball off which the fielding side let a chance go.
     */
    public static BallResult missedChance(Player batter, MissedChance missed) {
        return new BallResult(0, false, batter, null, null, null, null, false, missed);
    }

    /**
     * @param runs the runs that stand, which are still the same kind of extra if they were one
     * @return the ball as it is if its run out didn't happen
     */
    public BallResult notRunOut(int runs) {
        if (wicketType != WicketType.RUN_OUT) {
            throw new IllegalStateException("Nobody was run out");
        }
        // With no dismissal there's no fielder in it, and a ball with a wicket had no missed chance, appeal or fumble
        return new BallResult(runs, false, batter, null, null, extra, nonStriker, false, null, null, trajectory, shot,
                retired, null);
    }

    public BallResult withFielder(Player fielder) {
        return new BallResult(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                appeal, trajectory, shot, retired, fumble, rareCall);
    }

    public BallResult withNonStriker(Player nonStriker) {
        return new BallResult(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                appeal, trajectory, shot, retired, fumble, rareCall);
    }

    /**
     * @return this delivery as the umpire's decision on the appeal leaves it: a wicket, or a dot ball
     */
    public BallResult withAppeal(Appeal appeal) {
        boolean out = appeal.standsAsOut();
        return new BallResult(0, out, batter, out ? appeal.type() : null, out ? appeal.fielder() : null, null,
                nonStriker, false, null, appeal, trajectory, shot, null, null);
    }

    public BallResult withTrajectory(Trajectory trajectory) {
        return new BallResult(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                appeal, trajectory, shot, retired, fumble, rareCall);
    }

    public BallResult withShot(Shot shot) {
        return new BallResult(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                appeal, trajectory, shot, retired, fumble, rareCall);
    }

    /**
     * @return the ball, after which its batter retires hurt
     */
    public BallResult withRetired(RetiredHurt retired) {
        return new BallResult(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                appeal, trajectory, shot, retired, fumble, rareCall);
    }

    /**
     * @return the ball, with the runs the fielder's error gave away added to the batter's
     */
    public BallResult withFumble(Fumble fumble) {
        return new BallResult(runs + fumble.runs(), wicket, batter, wicketType, fielder, extra, nonStriker,
                nonStrikerOut, missed, appeal, trajectory, shot, retired, fumble, rareCall);
    }

    /**
     * @return the ball as the call leaves it: a run fewer for a short run, and none of its own with a penalty, whose
     * runs are added if they're the batting side's
     */
    public BallResult withRareCall(RareCall call) {
        int left = call == RareCall.SHORT_RUN ? runs - 1 : call.toBattingSide();
        return new BallResult(left, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                appeal, trajectory, shot, retired, fumble, call);
    }

    /**
     * @return whether the batters ran one more than counted, as one of them turned short
     */
    public boolean ranShort() {
        return rareCall == RareCall.SHORT_RUN;
    }

    /**
     * @return the penalty runs the batting side was given, which are in {@link #runs()} but came off neither the bat
     * nor the bowler
     */
    public int penaltyRuns() {
        return rareCall == null ? 0 : rareCall.toBattingSide();
    }

    /**
     * @return whether a side has yet to decide whether to review this ball
     */
    public boolean awaitingReview() {
        return appeal != null && appeal.status() == Appeal.Status.PENDING;
    }

    /**
     * Settles a ball {@linkplain #awaitingReview() awaiting a review}.
     *
     * @param review whether the side asks for one, which shows what really happened
     * @return the ball as it now stands
     * @throws IllegalStateException if there's nothing to decide
     */
    public BallResult decideReview(boolean review) {
        if (!awaitingReview()) {
            throw new IllegalStateException("There's nothing to review");
        }
        Appeal.Status status = !review ? Appeal.Status.NOT_REVIEWED
                : appeal.out() == appeal.givenOut() ? Appeal.Status.UPHELD : Appeal.Status.OVERTURNED;
        return withAppeal(appeal.withStatus(status));
    }

    /**
     * @return who is out: the striker, or for a run out at the other end the {@linkplain #nonStriker() non-striker};
     * {@code null} if there's no wicket
     * @throws IllegalStateException if the non-striker is out but hasn't been {@linkplain #withNonStriker filled in},
     *                               which {@code OverCalculator} does for every ball it bowls
     */
    public Player dismissed() {
        if (!wicket) {
            return null;
        }
        if (nonStrikerOut && nonStriker == null) {
            throw new IllegalStateException("The non-striker is out, but who they were isn't known");
        }
        return nonStrikerOut ? nonStriker : batter;
    }

    /**
     * @return whether the delivery counts as one of the over's six, so isn't a wide or a no-ball
     */
    public boolean isLegal() {
        return extra == null || !extra.rebowled();
    }

    /**
     * @return whether it counts towards the balls the batter has faced, which every delivery but a wide does
     */
    public boolean faced() {
        return extra != Extra.WIDE;
    }

    /**
     * @return the runs credited to the batter: all of them off the bat, those beyond the penalty off a no-ball, and
     * none from a wide, bye, leg-bye or penalty
     */
    public int batterRuns() {
        if (extra == null) {
            return runs - penaltyRuns();
        }
        return extra == Extra.NO_BALL ? runs - 1 : 0;
    }

    /**
     * @return the runs that weren't the batter's, and so go down as extras
     */
    public int extraRuns() {
        return runs - batterRuns();
    }

    /**
     * @return the runs charged to the bowler: everything but byes, leg-byes and penalty runs, which aren't the
     * bowler's fault
     */
    public int bowlerRuns() {
        return extra == null || extra.rebowled() ? runs - penaltyRuns() : 0;
    }

    /**
     * @return the runs the batters ran, or scored as a boundary, leaving out any penalty and counting a run that was
     * short; when odd, the batters have changed ends
     */
    public int runsRun() {
        return (extra != null && extra.rebowled() ? runs - 1 : runs) - penaltyRuns() + (ranShort() ? 1 : 0);
    }
}
