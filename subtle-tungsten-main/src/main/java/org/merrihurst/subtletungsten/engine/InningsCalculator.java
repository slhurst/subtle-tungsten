package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.BallWear;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.Captaincy;
import org.merrihurst.subtletungsten.engine.mind.Decision;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Plays an innings on over by over. An {@link Innings} is mutable and this doesn't lock it, so a caller that might
 * share one between threads must hold the innings' lock (as {@code MatchService} does).
 */
@Component
public class InningsCalculator {

    private static final String DECIDE_REVIEW_FIRST = "Please decide whether to review first";
    private static final String NO_DECISION_WAITING = "There's no decision waiting";
    private static final String REPLACE_FIRST = "Please choose who replaces the concussed batter first";

    private final OverCalculator overCalculator;

    private final PitchInPlay landingOn;

    private final MatchStage fieldsFor;

    private final OptionalLong homeTeamId;

    private final GroundEffect ground;

    /**
     * By player name, how much the occasion weighs on each player (see {@link MatchMinds#of}).
     */
    private final Map<String, Double> nerves;

    /**
     * By player name, how sure of themselves each player is from the matches before (see {@link MatchMinds#of}).
     */
    private final Map<String, Double> confidence;
    /**
     * Who has got whom out in matches before, which the bowlers remember.
     */
    private final HeadToHead history;

    /**
     * What has followed the innings being played so far, for a caller playing a whole one, or {@code null}.
     */
    private final MatchMinds.Following following;

    /**
     * Whose game the match is, which every ball is told.
     */
    private final Category category;

    /**
     * Whether free hits are given, balls changed, slow over rates penalised and everything {@link InTheField} brings
     * played, which the simulator's neutral mode plays without.
     */
    private final boolean everyLaw;

    /**
     * The chance of a knock at the reference speed (see {@link Knocks}).
     */
    private final double knockRisk;

    /**
     * Who each side can still bring on for a concussed batter.
     */
    private final Reserves reserves;

    @Autowired
    public InningsCalculator(OverCalculator overCalculator) {
        this(overCalculator, null, null, OptionalLong.empty(), GroundEffect.NEUTRAL, Map.of(), Map.of(),
                HeadToHead.NONE, null,
                Category.MEN, true, 0, Reserves.NONE);
    }

    private InningsCalculator(OverCalculator overCalculator, PitchInPlay landingOn, MatchStage fieldsFor,
                              OptionalLong homeTeamId, GroundEffect ground, Map<String, Double> nerves,
                              Map<String, Double> confidence, HeadToHead history,
                              MatchMinds.Following following, Category category, boolean everyLaw,
                              double knockRisk, Reserves reserves) {
        this.overCalculator = overCalculator;
        this.everyLaw = everyLaw;
        this.knockRisk = knockRisk;
        this.reserves = reserves;
        this.category = category;
        this.following = following;
        this.landingOn = landingOn;
        this.fieldsFor = fieldsFor;
        this.homeTeamId = homeTeamId;
        this.ground = ground;
        this.nerves = nerves;
        this.confidence = confidence;
        this.history = history;
    }

    /**
     * @return a calculator that has bowlers aim their balls and lands them on this pitch. Without it, where balls land
     * isn't modelled
     */
    public InningsCalculator on(PitchInPlay pitch) {
        return new InningsCalculator(overCalculator, Objects.requireNonNull(pitch, "pitch"), fieldsFor, homeTeamId,
                ground, nerves, confidence, history, following, category, everyLaw, knockRisk, reserves);
    }

    /**
     * @param stage what the bowling side's captain can see of the match
     * @return a calculator that has the bowling side's captain set the field before each over and after each wicket.
     * Without it, no field is set, so the sides have the standard field throughout
     */
    public InningsCalculator settingFields(MatchStage stage) {
        return new InningsCalculator(overCalculator, landingOn, Objects.requireNonNull(stage, "stage"), homeTeamId,
                ground, nerves, confidence, history, following, category, everyLaw, knockRisk, reserves);
    }

    /**
     * @return a calculator for a match played at this ground. A side at its own ground knows it: its bowlers know
     * where the pitch's hidden patches are, and bowl a little better than at a ground that's neither side's, while
     * the visitors' bowl a little worse (see {@link MatchMinds#homeEdge}). Its rope changes the odds (see
     * {@link GroundEffect}). Without it, the ground is neither side's, and the reference ground
     */
    public InningsCalculator at(MatchGround ground) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor,
                Objects.requireNonNull(ground, "ground").homeTeamId(), GroundEffect.of(ground), nerves, confidence,
                history, following, category, everyLaw, knockRisk, reserves);
    }

    /**
     * @return a calculator that plays at a ground with this rope, which is neither side's. Without it, the innings is
     * played at the reference ground, as every innings was before grounds differed
     */
    public InningsCalculator at(GroundEffect ground) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId,
                Objects.requireNonNull(ground, "ground"), nerves, confidence, history, following, category, everyLaw, knockRisk,
                reserves);
    }

    /**
     * @param nerves by player name, how much the occasion weighs on each, as the match has it
     *               ({@code MatchFitness.nerves}): a derby makes a batter likelier to get out and a bowler a little
     *               worse. Without it, nobody feels the occasion
     * @return a calculator for a match whose players feel the occasion
     */
    public InningsCalculator feeling(Map<String, Double> nerves) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground,
                Map.copyOf(Objects.requireNonNull(nerves, "nerves")), confidence, history, following, category, everyLaw,
                knockRisk, reserves);
    }

    /**
     * @param confidence by player name, how sure of themselves each is from the matches before, as the match has it
     *                   ({@code MatchFitness.confidence}): a batter in form gets set more surely and one out of it
     *                   less, and a bowler among the wickets finds a few more. Without it, nobody brings any
     * @return a calculator for a match whose players bring their form from the matches before
     */
    public InningsCalculator confident(Map<String, Double> confidence) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves,
                Map.copyOf(Objects.requireNonNull(confidence, "confidence")), history, following, category, everyLaw,
                knockRisk, reserves);
    }

    /**
     * @param history who has got whom out in matches before, as the match has it ({@code MatchFitness.history}).
     *                Without it, nobody remembers any
     * @return a calculator for a match whose bowlers remember whom they've got out
     */
    public InningsCalculator remembering(HeadToHead history) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves, confidence,
                Objects.requireNonNull(history, "history"), following, category, everyLaw, knockRisk, reserves);
    }

    /**
     * For a caller playing a whole innings over by over: the minds are caught up from what has followed the innings so
     * far, rather than from every ball of it before each over.
     *
     * <p>
     * What follows an innings changes as it's played and isn't safe to share, so neither is the calculator this gives:
     * it's for the one innings, on the one thread, and never for a calculator kept for every match, as the app's is.
     *
     * @param following what follows the innings to be bowled, kept by the caller from one over to the next
     */
    public InningsCalculator following(MatchMinds.Following following) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves, confidence, history,
                Objects.requireNonNull(following, "following"), category, everyLaw, knockRisk, reserves);
    }

    /**
     * @return a calculator for a match of this category, whose every ball says whose game it is, and whose rope is
     * judged against the category's reference ground (see {@link GroundEffect#judgedAs}). Without it, the match is
     * men's, as every match was before women's cricket was played
     */
    public InningsCalculator playing(Category category) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves, confidence,
                history, following, Objects.requireNonNull(category, "category"), everyLaw, knockRisk, reserves);
    }

    /**
     * @return a calculator that plays as the engine was calibrated, without the laws and the fielding that came later:
     * no free hits after a no-ball (see {@code FreeHit}), no ball ever changed (see {@link BallChanges}), nothing of
     * the ball's wear but its help to the seamers (see {@link BallWear}), no fielder
     * brought in for a slow over rate (see {@link OverRate}), and the fielders, keeper and umpire
     * {@linkplain InTheField#AS_CALIBRATED as they were}. It's for the
     * simulator's neutral mode, whose seeded results are pinned, whose captains take the new ball
     * {@linkplain org.merrihurst.subtletungsten.engine.mind.RulebookCaptain#asCalibrated as calibrated} too. Without
     * it, every law is played
     */
    public InningsCalculator asCalibrated() {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves, confidence,
                history, following, category, false, knockRisk, reserves);
    }

    /**
     * @param knockRisk the match's chance of a knock (see {@code MatchFitness.knockRisk})
     * @return a calculator under which a ball may hurt the batter, who retires hurt. Without it, nobody does, and
     * nothing is drawn for it
     */
    public InningsCalculator knocking(double knockRisk) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves, confidence,
                history, following, category, everyLaw, knockRisk, reserves);
    }

    /**
     * @param reserves who each side can still bring on for a concussed batter, as {@code Match.reservesLeft} has them
     * @return a calculator that lets the batting side's captain replace a concussed batter from its reserves. Without
     * it, nobody is replaced
     */
    public InningsCalculator replacingFrom(Reserves reserves) {
        return new InningsCalculator(overCalculator, landingOn, fieldsFor, homeTeamId, ground, nerves, confidence,
                history, following, category, everyLaw, knockRisk, Objects.requireNonNull(reserves, "reserves"));
    }

    /**
     * The captains of the two sides in an innings, who make the decisions play may stop for. The user's side has a
     * {@link UserCaptain}, whose decisions stop the over until the user makes them; the computer's has a
     * {@link RulebookCaptain}. They're passed in with each request rather than kept, as which side is the user's
     * depends on the match, and auto-mode hands the user's side to the computer for a decision.
     *
     * @param batting the captain of the side batting, who chooses who goes in next and decides the batters' reviews
     * @param bowling the captain of the side bowling, who decides its reviews and when to take a new ball
     */
    public record Captains(Captain batting, Captain bowling) {
        public Captains {
            Objects.requireNonNull(batting, "batting");
            Objects.requireNonNull(bowling, "bowling");
        }

        /**
         * @return both sides captained by the same captain, as the batch simulator's are
         */
        public static Captains both(Captain captain) {
            return new Captains(captain, captain);
        }
    }

    /**
     * Bowls the next over.
     *
     * @param captains decide for each side whenever a wicket falls or an appeal could be reviewed. When the batting
     *                 side's captain asks the user who goes in next, the over stops with
     *                 {@link OverOutcome.NeedsBatter} for {@link #sendInBatter}; when a side's captain asks the user
     *                 whether to review, it stops with {@link OverOutcome.NeedsReview} for {@link #decideReview}; and
     *                 when the batting side's captain asks who replaces a concussed batter, it stops with
     *                 {@link OverOutcome.NeedsReplacement} for {@link #replaceConcussed}. The
     *                 captain isn't asked who goes in when there's only one batter left to choose from, or the
     *                 innings has no ball left for them: the next in the order goes in
     * @param pitch    how the pitch is playing. It's taken as the same for the whole over, as the match's pitch only
     *                 changes between overs
     * @param workload how much the bowling side has bowled, so how tired the bowler is
     * @param weather  the weather the over is bowled in (see {@code Match#weatherNow})
     */
    public OverOutcome calculateNextOver(Innings innings, Player bowler, Captains captains, PitchAttributes pitch,
                                         Workload workload, Weather weather) {
        return innings.getStatus() == InningsStatus.COMPLETE ? OverOutcome.COMPLETE
                : doOverCalculation(innings, bowler, captains, pitch, workload, weather);
    }

    /**
     * Sends in a batter after a wicket, then bowls the rest of the over, stopping again if the captains ask the user
     * for another decision.
     *
     * @param aggression how the new batter should play, or {@code null} to leave it as it was
     * @param captains   as for {@link #calculateNextOver}
     * @param pitch      how the pitch is playing for the rest of the over
     * @param workload   how much the bowling side has bowled, so how tired the bowler of the over is
     * @param weather    the weather the rest of the over is bowled in
     */
    public OverOutcome sendInBatter(Innings innings, Player batter, BattingAggression aggression, Captains captains,
                                    PitchAttributes pitch, Workload workload, Weather weather) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null && partOver.awaitingReview()) {
            return rejected(DECIDE_REVIEW_FIRST);
        }
        if (partOver == null || !partOver.needsBatter()) {
            return rejected("No batter is needed at the moment");
        }
        if (!bench(innings, partOver).isEmpty()) {
            return rejected(REPLACE_FIRST);
        }
        if (!innings.yetToBat().contains(batter)) {
            return rejected(batter.name() + " can't come in! Please choose someone still to bat");
        }
        if (aggression != null) {
            innings.setAggression(batter, aggression);
        }
        return bowl(innings, partOver.withNewBatter(batter), captains, pitch, workload, weather);
    }

    /**
     * Settles the review the over is waiting on, then bowls the rest of the over, unless the batting side's captain
     * asks the user who goes in next.
     *
     * @param review   whether the side that could review asks for one
     * @param captains as for {@link #calculateNextOver}
     * @param pitch    how the pitch is playing for the rest of the over
     */
    public OverOutcome decideReview(Innings innings, boolean review, Captains captains, PitchAttributes pitch,
                                    Workload workload, Weather weather) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        if (partOver == null || !partOver.awaitingReview()) {
            return rejected("There's nothing to review at the moment");
        }
        PartOver decided = partOver.decideReview(review);
        if (!decided.needsBatter()) {
            return bowl(innings, decided, captains, pitch, workload, weather);
        }
        return bowlOnAfterStop(innings, decided, captains, pitch, workload, weather);
    }

    /**
     * Brings on a replacement for the batter concussed by the over's last ball, then goes on as after any batter leaves:
     * the next batter is sent in, unless the batting side's captain asks the user who, and the rest of the over bowled.
     *
     * @param replacement one of the batting side's reserves still on the bench
     * @param captains    as for {@link #calculateNextOver}
     */
    public OverOutcome replaceConcussed(Innings innings, Player replacement, Captains captains, PitchAttributes pitch,
                                        Workload workload, Weather weather) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        List<Player> bench = partOver == null ? List.of() : bench(innings, partOver);
        if (bench.isEmpty()) {
            return rejected("Nobody needs replacing at the moment");
        }
        if (!bench.contains(replacement)) {
            return rejected(replacement.name() + " can't come on! Please choose one of your reserves");
        }
        PartOver replaced = partOver.withReplacement(replacement);
        innings.setPartOver(replaced);
        return bowlOnAfterStop(innings, replaced, captains, pitch, workload, weather);
    }

    /**
     * Goes on from an over stopped for a batter, as {@link #bowl} does, unless play waits for the user.
     */
    private OverOutcome bowlOnAfterStop(Innings innings, PartOver stopped, Captains captains, PitchAttributes pitch,
                                        Workload workload, Weather weather) {
        return switch (afterStop(innings, stopped, captains.batting(), workload)) {
            case AfterStop.BowlOn(PartOver from) -> bowl(innings, from, captains, pitch, workload, weather);
            case AfterStop.Wait(OverOutcome outcome) -> outcome;
        };
    }

    /**
     * What comes of an over stopped for a batter: play goes on with one in, or waits.
     */
    private sealed interface AfterStop {
        /** The next batter is in, and the over goes on from here. */
        record BowlOn(PartOver from) implements AfterStop {
        }

        /** Play waits, for the user or for good, as the innings is over. */
        record Wait(OverOutcome outcome) implements AfterStop {
        }
    }

    /**
     * Has the batting side's captain replace a batter the last ball concussed, if the side has reserves to bring on,
     * and then send in the next batter. A replacement is kept on the innings as soon as it's made, as it changes who
     * the side's players are. With nobody left to come in, the innings ends there.
     */
    private AfterStop afterStop(Innings innings, PartOver stopped, Captain batting, Workload workload) {
        PartOver from = stopped;
        List<Player> bench = bench(innings, from);
        if (!bench.isEmpty()) {
            Decision<Player> replacement = bench.size() == 1 ? Decision.made(bench.getFirst())
                    : batting.replaceConcussed(innings, from, bench);
            switch (replacement) {
                case Decision.Made(Player chosen) -> {
                    from = from.withReplacement(chosen);
                    innings.setPartOver(from);
                }
                case Decision.AskUser() -> {
                    innings.setPartOver(from);
                    return new AfterStop.Wait(new OverOutcome.NeedsReplacement(from));
                }
            }
        }
        List<Player> choices = innings.yetToBat(from);
        if (choices.isEmpty()) {
            innings.addOver(new Over(from.bowler(), from.balls(), from.striker(), from.nonStriker()));
            return new AfterStop.Wait(OverOutcome.COMPLETE);
        }
        return switch (nextBatter(innings, from, choices, batting, workload)) {
            case Decision.Made(Player batter) -> new AfterStop.BowlOn(from.withNewBatter(batter));
            case Decision.AskUser() -> {
                innings.setPartOver(from);
                yield new AfterStop.Wait(new OverOutcome.NeedsBatter(from));
            }
        };
    }

    /**
     * @return who the batting side could bring on for the batter the over's last ball concussed, or nobody if no
     * batter is waiting to be replaced
     */
    private List<Player> bench(Innings innings, PartOver stopped) {
        if (stopped.awaitingReplacement() == null) {
            return List.of();
        }
        return innings.bench(reserves.of(innings.battingSide(stopped)), stopped);
    }

    /**
     * Lets a stand-in make the decision the over is waiting on for the user's side, then goes on exactly as if the
     * user had made it: as {@link #decideReview} for a review, as {@link #replaceConcussed} for a concussed batter's
     * replacement, or as {@link #sendInBatter} for the next batter, whose aggression is left as it was. Only that
     * decision is the stand-in's: the {@code captains} make any the rest of
     * the over brings, so play stops for the user again as it would have. A {@link RulebookCaptain} works from the
     * scorecard alone, so its decision draws no random numbers and the balls after it are drawn as they would have
     * been had the user chosen the same.
     *
     * @param standIn decides in the user's place. If it asks the user too, play goes on waiting
     */
    public OverOutcome captainDecides(Innings innings, Captains captains, Captain standIn, PitchAttributes pitch,
                                      Workload workload, Weather weather) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null && partOver.awaitingReview()) {
            BallResult appealed = partOver.balls().getLast();
            Appeal appeal = appealed.appeal();
            // As OverCalculator judges it while bowling: the appeal's ball hasn't cost a review yet, and with nobody
            // left to come in, a wicket would end the innings
            boolean lastWicket = appealed.wicket() && innings.yetToBat(partOver).isEmpty();
            // The side as MatchMinds gives it to OverCalculator for the same appeal: the innings holds the over, so
            // the side batting is as it now stands, with anyone concussed replaced, and the side bowling never changes
            Team side = appeal.reviewer() == Appeal.Side.BATTING ? innings.getBattingTeam()
                    : innings.getBowlingTeam();
            return switch (standIn.review(side, appeal, innings.reviewsLeft(appeal.reviewer(), partOver), lastWicket,
                    Captaincy.juncture(innings, partOver))) {
                case Decision.Made(Boolean review) -> decideReview(innings, review, captains, pitch, workload,
                        weather);
                case Decision.AskUser() -> new OverOutcome.NeedsReview(partOver);
            };
        }
        List<Player> bench = partOver == null ? List.of() : bench(innings, partOver);
        if (!bench.isEmpty()) {
            return switch (standIn.replaceConcussed(innings, partOver, bench)) {
                case Decision.Made(Player replacement) -> replaceConcussed(innings, replacement, captains, pitch,
                        workload, weather);
                case Decision.AskUser() -> new OverOutcome.NeedsReplacement(partOver);
            };
        }
        if (partOver != null && partOver.needsBatter()) {
            return switch (standIn.nextBatter(innings, partOver, workload)) {
                case Decision.Made(Player batter) -> sendInBatter(innings, batter, null, captains, pitch, workload,
                        weather);
                case Decision.AskUser() -> new OverOutcome.NeedsBatter(partOver);
            };
        }
        return rejected(NO_DECISION_WAITING);
    }

    /**
     * Asks the captain who goes in next if there's a choice to make. Otherwise the next in the order goes in without
     * the captain being asked, so one who would ask the user doesn't stop the over for nothing.
     */
    private static Decision<Player> nextBatter(Innings innings, PartOver stopped, List<Player> choices,
                                               Captain captain, Workload workload) {
        return canChooseBatter(innings, stopped, choices) ? captain.nextBatter(innings, stopped, workload)
                : Decision.made(choices.getFirst());
    }

    /**
     * @return whether it's worth stopping for the next batter to be chosen: there's more than one to choose from, and
     * the innings has a ball left for them to come in for
     */
    private static boolean canChooseBatter(Innings innings, PartOver stopped, List<Player> choices) {
        boolean lastBallOfInnings = stopped.legalBalls() == innings.getMatchType().ballsPerOver() && innings.getOvers().size() + 1 >= innings.getMaxOvers();
        return choices.size() > 1 && !lastBallOfInnings;
    }

    /**
     * Bowls the rest of an over stopped part way through, whatever it's waiting for, with {@code standIn} making any
     * decision it needs first. It's for playing on from a position in the middle of an over.
     */
    public OverOutcome playOn(Innings innings, Captain standIn, PitchAttributes pitch, Workload workload,
                              Weather weather) {
        PartOver partOver = innings.getPartOver();
        if (partOver == null) {
            throw new IllegalStateException("No over is part way through");
        }
        Captains both = Captains.both(standIn);
        return partOver.awaitingReview() || partOver.needsBatter() || !bench(innings, partOver).isEmpty()
                ? captainDecides(innings, both, standIn, pitch, workload, weather)
                : bowl(innings, partOver, both, pitch, workload, weather);
    }

    /**
     * Ends the innings by declaring.
     */
    public OverOutcome declare(Innings innings) {
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return OverOutcome.COMPLETE;
        }
        if (!innings.canDeclare()) {
            return rejected("You can't declare now");
        }
        innings.declare();
        return OverOutcome.COMPLETE;
    }

    private OverOutcome doOverCalculation(Innings innings, Player bowler, Captains captains, PitchAttributes pitch,
                                          Workload workload, Weather weather) {
        if (innings.getPartOver() != null) {
            PartOver waiting = innings.getPartOver();
            return rejected(waiting.awaitingReview() ? DECIDE_REVIEW_FIRST
                    : !bench(innings, waiting).isEmpty() ? REPLACE_FIRST : "Please choose the next batter first");
        }
        ImmutableList<Over> previousOvers = innings.getOvers();
        Over previousOver = previousOvers.isEmpty() ? null : previousOvers.getLast();
        Player previousBowler = previousOver == null ? null : previousOver.bowler();
        if (bowler.equals(previousBowler)) {
            return rejected(previousBowler.name() + " bowled the last over! Please choose someone else");
        }
        if (!innings.getBowlingTeam().players().contains(bowler)) {
            return rejected(bowler.name() + " isn't in the " + innings.getBowlingTeam().name() + " XI! Please choose someone else");
        }
        if (bowler.equals(innings.getBowlingTeam().wicketkeeper())) {
            return rejected(bowler.name() + " is the wicketkeeper and can't bowl! Please choose someone else");
        }
        if (innings.hasBowledOutAllowance(bowler)) {
            int allowance = innings.getMaxOversPerBowler();
            return rejected(bowler.name() + " has bowled their " + allowance + (allowance == 1 ? " over" : " overs")
                    + "! Please choose someone else");
        }
        return bowl(innings, PartOver.start(bowler, innings.nextStriker(), innings.nextNonStriker()), captains, pitch,
                workload, weather);
    }

    /**
     * Bowls on from {@code start}. The innings is only changed once the over has finished or stopped again, or a
     * concussed batter has been replaced, so if anything goes wrong on the way, the part-over it had is kept.
     */
    private OverOutcome bowl(Innings innings, PartOver start, Captains captains, PitchAttributes pitch,
                             Workload workload, Weather weather) {
        // Built from the over being bowled rather than the innings' part-over, as it may have a new batter in or a
        // review decided. The innings' overs don't include it, so the bowler is as tired as when it started. The
        // minds follow the over from here, including after a wicket that stops it, so they're built only once
        MatchMinds minds = MatchMinds.of(innings, start, workload, captains.batting(),
                captains.bowling(), homeTeamId, nerves, confidence, history, following);
        boolean homeBowling = homeTeamId.isPresent() && innings.getBowlingTeam().id() == homeTeamId.getAsLong();
        PitchInPlay landing = landingOn != null && homeBowling ? landingOn.knowingEveryPatch() : landingOn;
        int runsInFinishedOvers = innings.getRunsInFinishedOvers();
        // Only a finished over can change the ball, so it's the same for the whole of this one
        int age = captains.bowling().takeNewBall(innings).age();
        int ballAge = !everyLaw ? age : following != null
                ? following.ballChanges().ageInPlay(innings.getMatchType(), innings.getOvers(), age)
                : BallChanges.ageInPlay(innings.getMatchType(), innings.getOvers(), age);
        // The engine was calibrated with nothing of the ball's wear but its help to the seamers
        BallWear wear = everyLaw ? BallWear.of(innings.getMatchType(), ballAge) : BallWear.NEUTRAL;
        boolean behindTheRate = everyLaw && OverRate.behind(innings);
        // Breaks only come between overs, so the fielders are as tired for the whole of this one
        InTheField inTheField = !everyLaw ? InTheField.AS_CALIBRATED : InTheField.of(
                innings.getOvers().size() - workload.oversBeforeLatestBreak(innings.getOvers().size()),
                innings.getMatchType().isMultiDay() ? InTheField.SESSION_OVERS : innings.getMaxOvers(),
                homeTeamId.isPresent() && innings.getBattingTeam().id() == homeTeamId.getAsLong())
                .withYetToBat(innings.areFieldersYetToBat());
        PartOver state = start;
        while (true) {
            PartOver current = state;
            // Not when an over resumes after a review that kept the batter in, so that a review can't change the field
            boolean fieldSet = current.balls().isEmpty() || current.balls().getLast().wicket();
            if (fieldsFor != null && fieldSet) {
                captains.bowling().setField(innings, current, fieldsFor);
            }
            if (behindTheRate && fieldSet) {
                bringOneIn(innings, current);
            }
            int runsSoFar = runsInFinishedOvers;
            for (BallResult ball : state.balls()) {
                runsSoFar += ball.runs();
            }
            OptionalInt runsNeeded = innings.getRunsToWin() == null ? OptionalInt.empty()
                    : OptionalInt.of(innings.getRunsToWin() - runsSoFar);
            OverCalculator.Result result = overCalculator.bowl(state, new OverCalculator.Conditions(innings.getMatchType(),
                    innings.yetToBat(state), innings.getFieldingTeam(), runsNeeded,
                    OverCalculator.OnWicket.STOP, pitch, minds, ballAge, weather,
                    innings.phase(),
                    new OverCalculator.Reviews(innings.reviewsLeft(Appeal.Side.BATTING, current),
                            innings.reviewsLeft(Appeal.Side.BOWLING, current),
                            Captaincy.juncture(innings, current)),
                    // Overs alternate ends, and balls land at the end they're bowled towards
                    landing, End.of(innings.getOvers().size()).opposite(),
                    fieldOf(innings, current), ground.judgedAs(category), category, everyLaw, knockRisk,
                    inTheField, wear));
            switch (result) {
                case OverCalculator.Result.Finished(Over over) -> {
                    innings.addOver(over);
                    return innings.getStatus() == InningsStatus.COMPLETE ? OverOutcome.COMPLETE : new OverOutcome.Bowled(over);
                }
                case OverCalculator.Result.UnderReview(PartOver underReview) -> {
                    innings.setPartOver(underReview);
                    return new OverOutcome.NeedsReview(underReview);
                }
                case OverCalculator.Result.Stopped(PartOver stopped) -> {
                    switch (afterStop(innings, stopped, captains.batting(), workload)) {
                        case AfterStop.BowlOn(PartOver from) -> state = from;
                        case AfterStop.Wait(OverOutcome outcome) -> {
                            return outcome;
                        }
                    }
                    if (!minds.batting().team().players().equals(innings.battingSide(state).players())) {
                        // A replacement has joined the side, and needs a mind of their own. Players are equal by
                        // name, so this finds a new name in the side
                        minds = MatchMinds.of(innings, state, workload, captains.batting(), captains.bowling(),
                                homeTeamId, nerves, confidence, history, following);
                    }
                }
            }
        }
    }

    /**
     * @return the field the next ball is bowled to. Until one is set, a side has the standard one for the phase and
     * bowler, which changes nothing, unless it's short of the fielders for it
     */
    private static FieldEffect fieldOf(Innings innings, PartOver current) {
        if (innings.getBowlingTeam().fielders() < Field.SIZE) {
            return FieldEffect.of(innings.fieldFor(current));
        }
        return innings.fieldAt(innings.ballsBowled(current)).map(set -> FieldEffect.of(set.field()))
                .orElse(FieldEffect.STANDARD);
    }

    /**
     * Brings a fielder in from the deep if the field the over is to be bowled to has more out there than a side behind
     * the over rate may have, whoever set it. It's set as the field, so that it's the one shown and the one
     * commentated on.
     */
    private static void bringOneIn(Innings innings, PartOver current) {
        Field field = innings.fieldFor(current);
        if (field.count(Position::isOutsideCircle)
                <= FieldRestrictions.maxOutsideCircle(innings.getMatchType(), innings.phase(), true)) {
            return;
        }
        FieldPreset preset = innings.fieldAt(innings.ballsBowled(current)).map(FieldSetting::preset)
                .orElse(FieldPreset.STANDARD);
        innings.setField(new FieldSetting(OverRate.broughtIn(field), preset, true), current);
    }

    private static OverOutcome rejected(String reason) {
        return new OverOutcome.Rejected(reason);
    }
}
