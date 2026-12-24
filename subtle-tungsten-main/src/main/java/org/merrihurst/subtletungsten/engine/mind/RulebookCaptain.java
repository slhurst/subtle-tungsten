package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.BattingOrderCaptain;
import org.merrihurst.subtletungsten.engine.ConcussionReplacement;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.engine.FieldChooser;
import org.merrihurst.subtletungsten.engine.FollowOnRule;
import org.merrihurst.subtletungsten.engine.ForfeitureRule;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.ReviewRule;
import org.merrihurst.subtletungsten.engine.RollerChooser;
import org.merrihurst.subtletungsten.engine.SituationalBattingApproachChooser;
import org.merrihurst.subtletungsten.engine.TossChooser;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * A captain who goes by the engine's rules of thumb, so decides exactly as the computer did before it had a captain,
 * for a side with nobody named as captain. For a side with a captain, the rules of thumb are the right call, which the
 * player who captains now and then misses, by their tactics and nerve (see {@link Captaincy#lapses}): they bring on
 * the bowler the rules would have turned to next, misjudge how the batters should play, set the standard field when the
 * situation asked for another, choose the other way at the toss, review when the rules wouldn't or not when they
 * would, bat on past a declaration, misjudge when to take the new ball, choose the other way over the follow-on, or send
 * for the wrong roller. The game's {@link Difficulty} makes them miss more often, or never ({@link #at}).
 */
@Component
public class RulebookCaptain implements Captain {

    private final BasedOnPreviousSpellBowlerChooser bowlerChooser;
    /** What follows the balls an innings has used, or {@code null} for a captain who keeps nothing. */
    private final NewBallRule.Following newBall;
    private final SituationalBattingApproachChooser battingApproachChooser = new SituationalBattingApproachChooser();

    /** How well each side's captain is to play, which a difficulty other than normal changes. */
    private final Function<Team, Difficulty> difficulty;
    /**
     * Whether the ball's wear counts (see {@code BallWear}), so that the captain weighs the spinners when taking a new
     * ball. It doesn't as the engine was calibrated.
     */
    private final boolean wearCounts;

    /**
     * A captain who keeps nothing between decisions, so can be shared by every match, as the app's is.
     */
    @Autowired
    public RulebookCaptain() {
        this(new BasedOnPreviousSpellBowlerChooser(), null, _ -> Difficulty.NORMAL, true);
    }

    private RulebookCaptain(BasedOnPreviousSpellBowlerChooser bowlerChooser, NewBallRule.Following newBall,
                            Function<Team, Difficulty> difficulty, boolean wearCounts) {
        this.bowlerChooser = bowlerChooser;
        this.newBall = newBall;
        this.difficulty = difficulty;
        this.wearCounts = wearCounts;
    }

    /**
     * A captain for whoever plays a whole match over by over on one thread, as the simulators do: it follows the
     * bowlers' tiredness and the balls used through each innings rather than reading every over before each choice.
     * It decides exactly as any other, but mustn't be shared between matches being played at once.
     */
    public static RulebookCaptain followingTheInnings() {
        return new RulebookCaptain(new BasedOnPreviousSpellBowlerChooser(new Workload.Following()),
                new NewBallRule.Following(), _ -> Difficulty.NORMAL, true);
    }

    /**
     * @return this captain, taking the new ball as the engine was calibrated, when the ball's wear didn't count (see
     * {@code InningsCalculator.asCalibrated}): by the wickets alone, as spinners there don't mind how old the ball is
     */
    public RulebookCaptain asCalibrated() {
        return new RulebookCaptain(bowlerChooser, newBall, difficulty, false);
    }

    @Override
    public RulebookCaptain at(Difficulty level) {
        return judging(_ -> level);
    }

    /**
     * @param levels how well the captain of each side is to play, for one captain who decides for both sides
     * @return this captain, playing each side as well as its level says
     */
    public RulebookCaptain judging(Function<Team, Difficulty> levels) {
        return new RulebookCaptain(bowlerChooser, newBall, levels, wearCounts);
    }

    private boolean misses(Team side, Captaincy.Call call, Innings innings, PartOver current) {
        return misses(side, call, () -> Captaincy.lapses(side, call, innings, current),
                () -> Captaincy.situation(innings, current));
    }

    /**
     * @param ordinarily whether the captain misses the call by their own tactics and nerve
     * @param situation  what the call is made on, which seeds an easy game's lapses
     * @return whether the side's captain misses the call: as they would ordinarily at normal difficulty, more often
     * on an easy game, and never on a hard one
     */
    private boolean misses(Team side, Captaincy.Call call, BooleanSupplier ordinarily, LongSupplier situation) {
        return misses(difficulty.apply(side), side, call, ordinarily, situation);
    }

    private static boolean misses(Difficulty level, Team side, Captaincy.Call call, BooleanSupplier ordinarily,
                                  LongSupplier situation) {
        return switch (level) {
            case NORMAL -> ordinarily.getAsBoolean();
            case EASY -> ordinarily.getAsBoolean() || Captaincy.easedOff(side, call, situation.getAsLong());
            case HARD -> false;
        };
    }

    @Override
    public Player chooseBowler(Innings innings, MatchStage stage) {
        Team side = innings.getBowlingTeam();
        // The ball the side will bowl with, as its captain or the user has taken it, so that the chooser doesn't
        // open with seam to a new ball that was never taken
        int ballAge = takeNewBall(innings).age();
        Player chosen = bowlerChooser.choose(side, innings.getOvers(), innings.getMaxOversPerBowler(), stage,
                innings.battersAtTheCrease(), innings.getCannotBowl(), ballAge);
        if (!misses(side, Captaincy.Call.BOWLER, innings, null)) {
            return chosen;
        }
        // The one the rules would have turned to without them, who is whoever's left if there's nobody else
        Set<Player> passedOver = new HashSet<>(innings.getCannotBowl());
        passedOver.add(chosen);
        return bowlerChooser.choose(side, innings.getOvers(), innings.getMaxOversPerBowler(), stage,
                innings.battersAtTheCrease(), passedOver, ballAge);
    }

    @Override
    public void instructBatters(Innings innings, int lead) {
        BattingAggression approach = battingApproachChooser.choose(innings, lead);
        Team side = innings.getBattingTeam();
        BattingAggression told = misses(side, Captaincy.Call.BATTING, innings, null)
                ? misjudged(approach, innings) : approach;
        // Every batter on the side, so that one who comes in part way through the over plays the same way
        List<Player> batters = side.players();
        for (int i = 0; i < batters.size(); i++) {
            innings.setAggression(batters.get(i), told);
        }
    }

    /**
     * @return how a captain who misjudges the situation tells the batters to play: normally when they should attack
     * or defend, and when they should play normally, one or the other, by the overs bowled. Which way is a stand-in
     * for chance that draws nothing, so the same situation is always misjudged the same way
     */
    private static BattingAggression misjudged(BattingAggression approach, Innings innings) {
        if (approach != BattingAggression.NEUTRAL) {
            return BattingAggression.NEUTRAL;
        }
        return innings.getOvers().size() % 2 == 0 ? BattingAggression.ATTACK : BattingAggression.DEFEND;
    }

    @Override
    public void setField(Innings innings, PartOver current, MatchStage stage) {
        FieldSetting field = misses(innings.getBowlingTeam(), Captaincy.Call.FIELD, innings, current)
                ? FieldChooser.standard(innings, current, stage)
                : FieldChooser.choose(innings, current, stage, takeNewBall(innings).age());
        innings.setField(field, current);
    }

    @Override
    public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
        return Decision.made(BattingOrderCaptain.nextBatter(innings, stopped, workload));
    }

    @Override
    public Decision<Player> replaceConcussed(Innings innings, PartOver stopped, List<Player> reserves) {
        return Decision.made(ConcussionReplacement.likeForLike(innings.battingSide(stopped),
                stopped.awaitingReplacement(), reserves));
    }

    /**
     * A captain who misses the call reviews when the rule wouldn't, wasting a review on a hopeless appeal, or lets a
     * decision the rule would have reviewed stand. With none left, there's nothing to miss.
     */
    @Override
    public Decision<Boolean> review(Team side, Appeal appeal, int left, boolean lastWicket,
                                    Captaincy.Juncture juncture) {
        boolean reviews = ReviewRule.reviews(appeal.doubt(), left, lastWicket);
        if (left <= 0) {
            return Decision.made(reviews);
        }
        boolean missed = misses(side, Captaincy.Call.REVIEW,
                () -> Captaincy.lapses(side, Captaincy.Call.REVIEW, juncture.critical(), juncture.situation()),
                juncture::situation);
        return Decision.made(reviews != missed);
    }

    /**
     * Declares by {@link DeclarationRule}, for whichever side it's asked about: the user's side has a
     * {@link UserCaptain}, who never does. A captain who misses the call bats on for another over when the rule would
     * declare, and is asked again after it. They never declare when the rule wouldn't, as a declaration can't be taken
     * back, and being asked after every over, a poor captain would otherwise declare within a few overs of the start.
     */
    @Override
    public Function<ImmutableList<Over>, Boolean> declare(Match match, Team battingTeam) {
        Function<ImmutableList<Over>, Boolean> rule = DeclarationRule.forNextInnings(match, battingTeam);
        Difficulty level = difficulty.apply(battingTeam);
        // Nothing is worked out for a side that never misses, so it declares exactly as the rule does
        if ((battingTeam.captain() == null && level == Difficulty.NORMAL) || level == Difficulty.HARD) {
            return rule;
        }
        Team bowlingTeam = battingTeam.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        return overs -> rule.apply(overs) && !misses(level, battingTeam, Captaincy.Call.DECLARATION,
                () -> battingTeam.captain() != null && Captaincy.lapses(battingTeam, Captaincy.Call.DECLARATION,
                        Captaincy.collapsing(overs), Captaincy.situation(battingTeam, bowlingTeam, overs)),
                () -> Captaincy.situation(battingTeam, bowlingTeam, overs));
    }

    /**
     * Forfeits by {@link ForfeitureRule}. A captain who misses the call bats, and can still declare after an over.
     */
    @Override
    public boolean forfeits(Match match, Team side) {
        if (!ForfeitureRule.shouldForfeit(match, side)) {
            return false;
        }
        Team other = side.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        LongSupplier situation = () -> Captaincy.situation(side, other, List.of());
        return !misses(side, Captaincy.Call.DECLARATION, () -> side.captain() != null
                && Captaincy.lapses(side, Captaincy.Call.DECLARATION, false, situation.getAsLong()), situation);
    }

    @Override
    public Function<ImmutableList<Over>, Boolean> declare(MatchType type) {
        return DeclarationRule.forSingleInnings(type);
    }

    @Override
    public boolean batFirst(Match match, Team side) {
        boolean batFirst = TossChooser.batsFirst(match.type(),
                TossChooser.pitchAsRead(match.surface().type(), match.ground(), side), match.weather(), match.dayNight());
        // The toss is never a critical moment: nothing has happened yet
        boolean missed = misses(side, Captaincy.Call.TOSS,
                () -> Captaincy.lapses(side, Captaincy.Call.TOSS, false, match.id()), match::id);
        return batFirst != missed;
    }

    /**
     * Chooses by {@link RollerChooser}. A captain who misses the call sends for the other roller, or for the heavy one
     * when the pitch was best left alone.
     */
    @Override
    public Roller chooseRoller(Match match) {
        Roller chosen = RollerChooser.choose(match);
        Innings innings = match.getLatestInnings();
        if (!misses(innings.getBattingTeam(), Captaincy.Call.ROLLER, innings, null)) {
            return chosen;
        }
        return chosen == Roller.HEAVY ? Roller.LIGHT : Roller.HEAVY;
    }

    /**
     * Decides by {@link FollowOnRule}. A captain who misses the call chooses the other way, for the best reason there
     * is to.
     */
    @Override
    public FollowOnRule.Judgement followOn(Match match) {
        FollowOnRule.Judgement judgement = FollowOnRule.judge(match);
        Innings second = match.getLatestInnings();
        // The innings is over and the next hasn't begun, so nothing is critical yet, as at the toss
        Team side = second.getBowlingTeam();
        boolean missed = misses(side, Captaincy.Call.FOLLOW_ON,
                () -> Captaincy.lapses(side, Captaincy.Call.FOLLOW_ON, false, Captaincy.situation(second, null)),
                () -> Captaincy.situation(second, null));
        return missed ? judgement.missed() : judgement;
    }

    /**
     * Takes the new ball by {@link NewBallRule}, which the captain of the side bowling can miss once one is due (see
     * {@link NewBallRule.Judgement}), except where the side has made its own calls, as the user's does.
     */
    @Override
    public NewBallRule.BallInUse takeNewBall(Innings innings) {
        NewBallRule.Judgement judgement = judgingTheNewBall(innings);
        return newBall == null ? NewBallRule.ballFor(innings, judgement, wearCounts)
                : newBall.ballFor(innings, judgement, wearCounts);
    }

    /**
     * @return how the captain of the side bowling judges the new ball in the innings: the rule's own judgement for a
     * side that never misses, so that nothing is worked out for it
     */
    NewBallRule.Judgement judgingTheNewBall(Innings innings) {
        Team side = innings.getBowlingTeam();
        Difficulty level = difficulty.apply(side);
        // Only a multi-day match has a new ball to take: in any other the ball's age is fixed by the overs bowled
        // (MatchType.ballAge), and NewBallRule never asks a judgement, so there's no need to make one
        if ((side.captain() == null && level == Difficulty.NORMAL) || level == Difficulty.HARD
                || !innings.getMatchType().isMultiDay()) {
            return NewBallRule.Judgement.RULEBOOK;
        }
        return new NewBallJudgement(side, side.captain(), innings.getBattingTeam(), level, innings.getMatchType(),
                innings.getRunsToWin());
    }

    /**
     * How the captain of a side bowling judges the new ball. It's a record, so that one made afresh for each over
     * equals the last, and a {@link NewBallRule.Following} carries on rather than starting again. The captain is
     * named apart from the side, as a side is equal to itself whoever captains it, and a concussed captain hands
     * over to another who would have judged it differently.
     *
     * @param runsToWin what the side batting needs, or {@code null} if it isn't chasing. It's set as the innings is
     *                  made, before a ball is bowled, so it's the same for every over of it. The overs the innings may
     *                  last aren't kept, as only a limited-overs chase goes by them, and that has no new ball to take,
     *                  so a rain-shortened innings carries on rather than starting its calls again
     */
    record NewBallJudgement(Team side, Player captain, Team batting, Difficulty level, MatchType type,
                                    Integer runsToWin) implements NewBallRule.Judgement {
        @Override
        public boolean misses(List<Over> overs, int runs, int wickets) {
            LongSupplier situation = () -> Captaincy.situation(batting, side, overs.size(), runs, wickets);
            return RulebookCaptain.misses(level, side, Captaincy.Call.NEW_BALL,
                    () -> captain != null && Captaincy.lapses(side, Captaincy.Call.NEW_BALL,
                            // No overs limit, as a multi-day chase is judged by the wickets down before the
                            // overs left would be: only a limited-overs one goes by them, and it has no new ball
                            Captaincy.critical(type, overs, runs, wickets, runsToWin, 0),
                            situation.getAsLong()),
                    situation);
        }
    }
}
