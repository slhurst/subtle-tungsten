package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallWear;
import org.merrihurst.subtletungsten.engine.ball.Bouncer;
import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.ball.KeeperStance;
import org.merrihurst.subtletungsten.engine.ball.Landing;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.engine.mind.Captaincy;
import org.merrihurst.subtletungsten.engine.mind.Decision;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.PlayerMind;
import org.merrihurst.subtletungsten.engine.mind.RecentBalls;
import org.merrihurst.subtletungsten.engine.mind.SideMinds;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.FreeHit;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.stream.Stream;

@Component
public class OverCalculator {

    private final BallCalculator ballCalculator;
    private final Fielding fielding;
    private final Umpiring umpiring;
    private final TrajectoryModel trajectoryModel;
    private final Strokeplay strokeplay;
    private final Knocks knocks;
    private final Fumbling fumbling;
    private final Variations variations;
    private final Improvising improvising;
    private final RareLaws rareLaws;

    /**
     * Fields with {@link Fielding#unseeded()}, under a {@linkplain Umpiring#perfect() perfect} umpire.
     */
    public OverCalculator(BallCalculator ballCalculator) {
        this(ballCalculator, Fielding.unseeded());
    }

    /**
     * Plays under a {@linkplain Umpiring#perfect() perfect} umpire.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding) {
        this(ballCalculator, fielding, Umpiring.perfect());
    }

    /**
     * Bowls with {@link Delivering#unseeded()}, which is only drawn from when the {@link Conditions} say what balls
     * land on.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring) {
        this(ballCalculator, fielding, umpiring, Delivering.unseeded());
    }

    /**
     * Places shots with {@link Strokeplay#unseeded()}, which is only drawn from when balls are landed.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel) {
        this(ballCalculator, fielding, umpiring, trajectoryModel, Strokeplay.unseeded());
    }

    /**
     * Hurts batters with {@link Knocks#unseeded()}, which is only drawn from when the {@link Conditions} give a chance
     * of a knock.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel, Strokeplay strokeplay) {
        this(ballCalculator, fielding, umpiring, trajectoryModel, strokeplay, Knocks.unseeded());
    }

    /**
     * Has fielders {@linkplain Fumbling#never() who never fumble}, whatever the {@link Conditions} say, so that a
     * caller who counts every run gets only the ball calculator's.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel, Strokeplay strokeplay, Knocks knocks) {
        this(ballCalculator, fielding, umpiring, trajectoryModel, strokeplay, knocks, Fumbling.never());
    }

    /**
     * Has bowlers {@linkplain Variations#never() who bowl nothing but their stock ball}.
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel, Strokeplay strokeplay, Knocks knocks, Fumbling fumbling) {
        this(ballCalculator, fielding, umpiring, trajectoryModel, strokeplay, knocks, fumbling, Variations.never());
    }

    /**
     * Has batters {@linkplain Improvising#never() who never improvise}, so that a caller who counts where shots go gets
     * only those the balls' lines and lengths send them to.
     *
     * @param variations only drawn from when the {@link Conditions} say what balls land on, as only a ball that lands
     *                   somewhere can be anything but a stock ball
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel, Strokeplay strokeplay, Knocks knocks, Fumbling fumbling,
                          Variations variations) {
        this(ballCalculator, fielding, umpiring, trajectoryModel, strokeplay, knocks, fumbling, variations,
                Improvising.never());
    }

    /**
     * Has umpires with {@linkplain RareLaws#never() nothing rare to call}.
     *
     * @param improvising like the variations, only drawn from for a ball that lands somewhere
     */
    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel, Strokeplay strokeplay, Knocks knocks, Fumbling fumbling,
                          Variations variations, Improvising improvising) {
        this(ballCalculator, fielding, umpiring, trajectoryModel, strokeplay, knocks, fumbling, variations, improvising,
                RareLaws.never());
    }

    public OverCalculator(BallCalculator ballCalculator, Fielding fielding, Umpiring umpiring,
                          TrajectoryModel trajectoryModel, Strokeplay strokeplay, Knocks knocks, Fumbling fumbling,
                          Variations variations, Improvising improvising, RareLaws rareLaws) {
        this.rareLaws = rareLaws;
        this.variations = variations;
        this.improvising = improvising;
        this.knocks = knocks;
        this.fumbling = fumbling;
        this.trajectoryModel = trajectoryModel;
        this.strokeplay = strokeplay;
        this.ballCalculator = ballCalculator;
        this.fielding = fielding;
        this.umpiring = umpiring;
    }

    /**
     * The app's: unseeded fielding, fumbling and improvising, and an umpire who makes mistakes unless that's
     * switched off, as it is for tests that play the whole app, so that chance doesn't stop them for a review.
     */
    @Autowired
    public OverCalculator(BallCalculator ballCalculator,
                          @Value("${subtletungsten.umpiring-errors:true}") boolean umpiringErrors) {
        this(ballCalculator, Fielding.unseeded(), umpiringErrors ? Umpiring.unseeded() : Umpiring.perfect(),
                Delivering.unseeded(), Strokeplay.unseeded(), Knocks.unseeded(), Fumbling.unseeded(),
                Variations.unseeded(), Improvising.unseeded(), RareLaws.unseeded());
    }

    /**
     * Bowls the rest of an over: until six legal balls have been bowled, so a wide or no-ball is bowled again.
     * <p>
     * Every player's mind in the {@code conditions} is shown each ball once it's settled, so when the over finishes
     * or stops for a batter, the minds are where the innings has got to and can bowl on from there. A ball left
     * waiting for a review isn't shown, as it isn't settled yet.
     *
     * @param start the over so far, with a batter on strike
     * @return the finished over, or the part-over waiting for a batter or a review
     */
    public Result bowl(PartOver start, Conditions conditions) {
        if (start.awaitingReview()) {
            throw new IllegalArgumentException("A review is waiting to be decided");
        }
        if (start.needsBatter()) {
            throw new IllegalArgumentException("A batter is needed on strike");
        }
        Player bowler = start.bowler();
        List<BallResult> balls = new ArrayList<>(start.balls());
        Deque<Player> waiting = new ArrayDeque<>(conditions.yetToBat());
        Player striker = start.striker();
        Player nonStriker = start.nonStriker();
        int runsInOver = 0;
        OptionalInt runsNeeded = conditions.runsNeeded();
        int legalBalls = Over.legalBalls(balls);
        int keeping = keeping(conditions.bowlingTeam());
        double arm = arm(conditions.bowlingTeam(), bowler);
        InTheField inTheField = conditions.inTheField();
        KeeperStance stance = stance(conditions, bowler);
        // Who stands where is the same all over, as the field and the bowler are, so it's worked out for the first
        // ball that needs it and kept
        FieldPlacement placement = null;
        Breeze breeze = Breeze.of(conditions.weather().wind(), conditions.end());
        EndInView endInView = conditions.landingOn() == null ? null : EndInView.of(conditions);
        // Only a ball that lands can be a bouncer, so without landings none is ever counted. The allowance is the
        // over's, as the playing conditions have it, so a bowler finishing an injured one's over inherits their
        // bouncers. Whether each ball was one is judged by the bowler finishing it, as the length a ball pitched on
        // depends on the pace it was bowled at, and a part-over is almost always one bowler's
        int bouncers = Bouncer.in(balls, bowler.bowlingAttributes());
        while (legalBalls < conditions.matchType().ballsPerOver()) {
            OptionalInt stillNeeded = runsNeeded.isPresent()
                    ? OptionalInt.of(runsNeeded.getAsInt() - runsInOver) : OptionalInt.empty();
            Delivery delivery = conditions.delivery(bowler, striker, nonStriker, keeping, stance, arm, legalBalls,
                    stillNeeded, bouncers);
            boolean freeHit = conditions.freeHits() && FreeHit.isNext(conditions.matchType(), balls);
            if (freeHit) {
                // Only a run out can get them out, so whatever they've been told, the batter has a swing
                delivery = delivery.withAggression(BattingAggression.ATTACK).withFreeHit(true);
            }
            Trajectory trajectory = null;
            Zone towards = null;
            ShotKind shot = ShotKind.ORTHODOX;
            if (conditions.landingOn() != null) {
                // Planning, reading a set-up and picking a variation draw nothing themselves, so only Delivering's
                // generator and the variations' own are drawn from here
                PlayerMind bowlersMind = conditions.minds().bowling().mind(bowler);
                PlayerMind strikersMind = conditions.minds().batting().mind(striker);
                BowlingSituation situation = situation(delivery, endInView, breeze, balls, variations.whim(bowler));
                BowlingPlan plan = bowlersMind.plan(situation);
                LandedOn surface = new LandedOn(conditions.landingOn(), conditions.end());
                trajectory = trajectoryModel.bowl(situation, plan, surface);
                if (plan.variation() != Variation.Kind.STOCK) {
                    trajectory = trajectory.withVariation(variations.faced(plan.variation(),
                            strikersMind.chanceOfPicking(plan.variation(), bowlersMind)));
                }
                if (plan.setUp() != SetUp.Kind.NONE) {
                    delivery = delivery.withSetUp(strikersMind.readSetUp(plan.setUp(), bowler.bowlingAttributes()));
                }
                // Where a shot goes is only modelled for a ball that lands somewhere, which decides where it's hit
                towards = strokeplay.aim(trajectory, conditions.fieldFor(bowler), delivery);
                UnorthodoxShots.Option unorthodox = improvising.improvises() ? improvising.choose(
                        strikersMind.improvise(new UnorthodoxShots.Ball(trajectory,
                                bowler.bowlingAttributes(), conditions.category(), conditions.fieldFor(bowler),
                                conditions.matchType(), conditions.phase(), freeHit))) : null;
                if (unorthodox != null) {
                    // Aimed all the same, so that the shots after it are aimed as they would have been. Where this one
                    // goes is the batter's choice of shot, so the wind changes how far it carries but not its zone
                    towards = unorthodox.towards();
                    shot = unorthodox.shot();
                    delivery = delivery.withShot(shot);
                }
                delivery = delivery.withLanding(new Landing.Pitched(trajectory, surface.at(trajectory.landed())),
                        towards);
                if (Bouncer.is(trajectory, bowler.bowlingAttributes())) {
                    bouncers++;
                }
            }
            BallResult ballResult = ballCalculator.calculateBall(delivery);
            if (freeHit) {
                ballResult = offAFreeHit(ballResult);
            }
            ballResult = fielding.field(ballResult, conditions.bowlingTeam(), bowler, conditions.field(),
                    trajectory, towards, shot, conditions.ground(), inTheField.errors(), conditions.weather().wind());
            // The umpire is only asked about LBWs and catches behind, neither of which is out off a free hit
            ballResult = (freeHit ? ballResult : umpiring.umpire(ballResult, conditions.bowlingTeam(),
                    conditions.matchType(), homeCaptain(inTheField, conditions.minds().batting().team(), ballResult)))
                    .withNonStriker(nonStriker)
                    .withTrajectory(trajectory);
            if (towards != null && conditions.bowlingTeam() != null) {
                Team side = conditions.bowlingTeam();
                if (placement == null) {
                    placement = FieldPlacement.of(conditions.fieldFor(bowler), side, bowler);
                }
                ballResult = ballResult.withShot(strokeplay.place(ballResult, towards, shot, placement, bowler,
                        side.wicketkeeper()));
            }
            if (inTheField.fumbles()) {
                // Once the ball has been placed, so it's whoever it went to who fumbles it
                ballResult = fumbling.fumble(ballResult, conditions.bowlingTeam(), bowler, placement,
                        inTheField.errors());
                ballResult = rareLaws.call(ballResult, bowler, inTheField.yetToBat());
            }
            // Once everything has been drawn for it, so that a seeded match draws as it always has
            if (runsNeeded.isPresent()) {
                ballResult = noRunOutOnceWon(ballResult, runsNeeded.getAsInt() - runsInOver);
            }
            if (ballResult.awaitingReview()) {
                ballResult = review(ballResult, conditions, balls.subList(start.balls().size(), balls.size()),
                        waiting.isEmpty());
            }
            if (!ballResult.awaitingReview()) {
                boolean wins = runsNeeded.isPresent() && runsInOver + ballResult.runs() >= runsNeeded.getAsInt();
                ballResult = knocks.strike(ballResult, conditions.knockRisk(), bowler, wins);
            }
            balls.add(ballResult);
            if (ballResult.awaitingReview()) {
                // Nobody comes in until it's decided, even if the wicket would end the innings
                return new Result.UnderReview(new PartOver(bowler, ImmutableList.copyOf(balls),
                        ballResult.wicket() ? null : striker, nonStriker));
            }
            // After fielding, so a dropped catch counts as the dot ball it is, and only once any review is decided
            conditions.minds().observe(ballResult);
            conditions.minds().bowling().mind(bowler).observeBowled(ballResult);
            if (ballResult.isLegal()) {
                legalBalls++;
            }
            runsInOver += ballResult.runs();
            boolean won = runsNeeded.isPresent() && runsInOver >= runsNeeded.getAsInt();
            // The batters end up where the runs they completed leave them, even if one is then run out, and the new
            // batter takes the end of whoever is out. Other dismissals score no runs, so the new batter takes strike,
            // as the Laws have said they must after a catch since 2022.
            Player out = !ballResult.wicket() ? null : ballResult.nonStrikerOut() ? nonStriker : striker;
            RetiredHurt retired = ballResult.retired();
            if (ballResult.runsRun() % 2 != 0) {
                Player crossed = striker;
                striker = nonStriker;
                nonStriker = crossed;
            }
            if (retired != null) {
                // Not out, but off the field all the same, from whichever end the runs left them at
                out = ballResult.batter();
            }
            if (out != null) {
                // A concussed batter's side may have someone to bring on, who could bat in their place, so the over
                // always stops for that to be decided, even with nobody else left to come in
                boolean concussed = retired != null && retired.awaitingReplacement();
                boolean stop = concussed || waiting.isEmpty() || (conditions.onWicket() == OnWicket.STOP && !won);
                Player newBatter = stop ? null : waiting.poll();
                if (out.equals(striker)) {
                    striker = newBatter;
                } else {
                    nonStriker = newBatter;
                }
                if (waiting.isEmpty() && newBatter == null && !concussed) {
                    // All out, so there's nobody left to change ends at the end of the over
                    return new Result.Finished(new Over(bowler, ImmutableList.copyOf(balls), striker, nonStriker));
                }
                if (newBatter == null) {
                    return new Result.Stopped(new PartOver(bowler, ImmutableList.copyOf(balls), striker, nonStriker));
                }
            }
            if (won) {
                break;
            }
        }
        return new Result.Finished(new Over(bowler, ImmutableList.copyOf(balls), nonStriker, striker));
    }

    /**
     * @return the ball as it stands off a free hit, from which the batter can't be out in any way the bowler is
     * credited with: such a wicket is a dot ball, the swing and a miss or the skier it was. Run outs, and the rarer
     * ways that have nothing to do with the bowler, stand
     */
    static BallResult offAFreeHit(BallResult ball) {
        if (!ball.wicket() || (ball.wicketType() != null && !ball.wicketType().bowlerCredit)) {
            return ball;
        }
        return new BallResult(0, false, ball.batter(), null);
    }

    /**
     * The match is won as soon as the winning run is completed, which leaves the ball dead, so a run out after that
     * doesn't count.
     *
     * @param needed the runs still needed to win as the ball is bowled, which is at least 1
     * @return the ball as it stands in a chase
     */
    static BallResult noRunOutOnceWon(BallResult ball, int needed) {
        // A run out's runs are those completed before it, and any penalty or extras among them
        if (ball.wicketType() != WicketType.RUN_OUT || ball.runs() < needed) {
            return ball;
        }
        // Penalty runs can pass a tiny target before a ball is bowled, and then what was run on the first still counts
        return ball.notRunOut(needed > 0 ? needed : ball.runs());
    }

    /**
     * What a bowler can see and has learnt of the end they bowl to, and the wide lines they bowl within, none of which
     * changes during an over.
     */
    private record EndInView(List<Footmarks.Rough> rough, List<PitchArea> cracks, List<PitchArea> patches,
                             WideLines wideLines) {
        static EndInView of(Conditions conditions) {
            PitchInPlay pitch = conditions.landingOn();
            End end = conditions.end();
            return new EndInView(pitch.roughAt(end), pitch.cracksAt(end), pitch.patchesAt(end),
                    WideLines.of(conditions.matchType()));
        }
    }

    /**
     * @param overSoFar the balls of the over bowled so far, from whose aims the bowler may be setting the batter up
     * @param whim      how much the bowler feels like mixing it up (see {@link Variety})
     * @return what the bowler knows when deciding where to aim the next ball
     */
    private static BowlingSituation situation(Delivery delivery, EndInView endInView, Breeze breeze,
                                              List<BallResult> overSoFar, double whim) {
        // Made in one go, where a with-method for each component made and checked nine situations a ball
        return new BowlingSituation(delivery.bowler(), delivery.batter(), delivery.phase(),
                delivery.ballAge(), delivery.fatigue(), delivery.weather(), endInView.rough(), endInView.cracks(),
                endInView.patches(), delivery.field(), endInView.wideLines(), delivery.category(),
                aimedAt(overSoFar, delivery.batter()),
                Math.max(0, delivery.matchType().getBouncersPerOver() - delivery.bouncersBowled()),
                // The bowler's own memory, which their mind adds, as it does what they've bowled lately
                Dismissals.NONE, new Variety(delivery.matchType().tempo(), RecentBalls.NONE, whim), breeze);
    }

    /**
     * @return where the balls of the over to this batter since the other last faced were aimed, oldest first. A ball
     * saved before balls were landed has nowhere it was aimed, so it ends the run as a ball to the other batter does
     */
    static List<PitchSpot> aimedAt(List<BallResult> overSoFar, Player batter) {
        int from = overSoFar.size();
        while (from > 0 && overSoFar.get(from - 1).trajectory() != null
                && batter.equals(overSoFar.get(from - 1).batter())) {
            from--;
        }
        if (from == overSoFar.size()) {
            return List.of();
        }
        PitchSpot[] aimed = new PitchSpot[overSoFar.size() - from];
        for (int i = from; i < overSoFar.size(); i++) {
            aimed[i - from] = overSoFar.get(i).trajectory().target();
        }
        // Immutable already, so the situation keeps it rather than copying it again
        return List.of(aimed);
    }

    /**
     * The end of the pitch one ball is bowled towards. It remembers how the pitch plays at the spot it was last asked
     * about, as the ball is bowled onto the spot it lands on and the calculator is then told how that spot plays, and
     * finding the features and rough under a spot twice was one of the larger costs of a simulated ball. It lasts one
     * ball, so it's never shared between threads.
     */
    private static final class LandedOn implements TrajectoryModel.Surface {
        private final PitchInPlay pitch;
        private final End end;
        private PitchSpot asked;
        private PitchAttributes found;

        LandedOn(PitchInPlay pitch, End end) {
            this.pitch = pitch;
            this.end = end;
        }

        @Override
        public PitchAttributes at(PitchSpot spot) {
            if (!spot.equals(asked)) {
                found = pitch.at(end, spot);
                asked = spot;
            }
            return found;
        }

        @Override
        public Bounce bounceBias(PitchSpot spot) {
            return pitch.bounceBiasAt(end, spot);
        }
    }

    /**
     * Asks the captain of the side that could review an appeal whether to. If they ask the user, the ball is left
     * waiting for them.
     *
     * @param bowledSinceStart the balls bowled since {@link #bowl} was called, whose lost reviews
     *                         {@link Conditions#reviews()} doesn't count yet
     * @param nobodyWaiting    whether a wicket would end the innings
     */
    private static BallResult review(BallResult ball, Conditions conditions, List<BallResult> bowledSinceStart,
                                     boolean nobodyWaiting) {
        Appeal appeal = ball.appeal();
        Appeal.Side side = appeal.reviewer();
        int left = conditions.reviews().left(side) - Appeal.reviewsLost(bowledSinceStart, side);
        if (left <= 0) {
            return ball.decideReview(false);
        }
        SideMinds reviewing = conditions.minds().sideOf(side);
        // Where the innings stands with the appeal's ball bowled, as it would if it were read from the innings
        Captaincy.Juncture juncture = conditions.reviews().juncture().after(
                Stream.concat(bowledSinceStart.stream(), Stream.of(ball)).toList());
        return switch (reviewing.captain().review(reviewing.team(), appeal, left, ball.wicket() && nobodyWaiting,
                juncture)) {
            case Decision.Made(Boolean review) -> ball.decideReview(review);
            case Decision.AskUser() -> ball;
        };
    }

    /**
     * @return whether the ball's batter is the captain of a side batting at its own ground, whom the umpire is a little
     * slower to give out (see {@code FallibleUmpiring}). Never in a side with no captain, so outside a career the
     * umpire leans towards nobody
     */
    static boolean homeCaptain(InTheField inTheField, Team batting, BallResult ball) {
        return inTheField.homeBatting() && batting.captain() != null && batting.captain().equals(ball.batter());
    }

    /**
     * What an over is bowled under, apart from how far it has got.
     *
     * @param matchType   sets the odds of each ball
     * @param yetToBat    who comes in next when a wicket falls, in order
     * @param bowlingTeam where fielders for dismissals are picked from, and whose keeper decides how many byes get
     *                    through; if {@code null} no fielders are assigned, no chances are missed and the keeping is
     *                    average
     * @param runsNeeded  the runs the batting side still needs to win, not counting those already scored in the over
     *                    so far, or empty if it isn't chasing. The over stops on the ball that gets them there
     * @param onWicket    what happens when a wicket falls
     * @param pitch       how the pitch is playing
     * @param minds       every player's mind, as the (part-)over being bowled starts: the striker's says how they
     *                    mean to play, how set, tired and nervous they are and the pressure they feel, and the
     *                    bowler's how tired they are. They're shown each ball as it's settled, so they follow the
     *                    over, and they must include both batters, the bowler and everyone in {@code yetToBat}
     * @param ballAge     how many overs old the ball is; the same for the whole over, as a new one is only taken
     *                    between overs
     * @param weather     the weather the over is bowled in. It's the same for the whole over, as the day and the
     *                    innings, which decide it, only change between overs
     * @param phase       the phase of the innings the over is bowled in, which sets the fielding restrictions
     * @param reviews     the reviews each side had left at the start of the (part-)over being bowled. Each side's
     *                    captain, in the {@code minds}, decides whether to use one
     * @param landingOn   the pitch the balls are landed on, or {@code null} not to model where they land
     * @param end         the end the over is bowled towards, so the one its balls land at
     * @param field       the field the (part-)over is bowled to
     * @param ground      the ground the match is played at
     * @param knockRisk   the chance of a knock at the reference speed (see {@link Knocks}), or none, as outside a
     *                    career, for no batter to retire hurt
     * @param inTheField  how tired the fielders are, whether they fumble, whether the keeper chooses where to stand
     *                    and whether the umpire leans towards the batting side's captain. It's the same for the whole
     *                    over, as the breaks that rest the fielders only come between overs
     * @param wear        what the ball's wear does beyond its help to the seamers (see {@link BallWear}); the same for
     *                    the whole over, as the ball is
     */
    public record Conditions(MatchType matchType, List<Player> yetToBat, Team bowlingTeam, OptionalInt runsNeeded,
                             OnWicket onWicket, PitchAttributes pitch, MatchMinds minds, int ballAge,
                             Weather weather, InningsPhase phase, Reviews reviews, PitchInPlay landingOn,
                             End end, FieldEffect field, GroundEffect ground, Category category,
                             boolean freeHits, double knockRisk, InTheField inTheField, BallWear wear) {
        /**
         * Conditions for a new ball, in {@link Weather#NEUTRAL} weather and outside any phase of the innings, so
         * with the odds as in a Test, to the standard field at the reference ground, and with no reviews or modelled
         * landings, in a men's match without free hits, and with the fielders, keeper and umpire
         * {@linkplain InTheField#AS_CALIBRATED as the engine was calibrated}, and a ball whose wear does nothing more. The
         * {@code with} methods change one thing from there. How the batters play, how they feel and how tired the
         * bowler is are up to the {@code minds}.
         */
        public static Conditions of(MatchType matchType, List<Player> yetToBat, Team bowlingTeam,
                                    OptionalInt runsNeeded, OnWicket onWicket, PitchAttributes pitch,
                                    MatchMinds minds) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, 0,
                    Weather.NEUTRAL, InningsPhase.NONE, Reviews.NONE, null, End.B,
                    FieldEffect.STANDARD, GroundEffect.NEUTRAL, Category.MEN, false, 0, InTheField.AS_CALIBRATED,
                    BallWear.NEUTRAL);
        }

        public Conditions withBallAge(int ballAge) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withWeather(Weather weather) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withPhase(InningsPhase phase) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withReviews(Reviews reviews) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withLandingOn(PitchInPlay landingOn, End end) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        /**
         * To change the field between balls, bowl on from the part-over with the conditions this gives. An over only
         * stops part way for a batter (see {@link OnWicket#STOP}) or a review.
         */
        public Conditions withField(FieldEffect field) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withGround(GroundEffect ground) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withFreeHits(boolean freeHits) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withKnockRisk(double knockRisk) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withInTheField(InTheField inTheField) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withWear(BallWear wear) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        public Conditions withCategory(Category category) {
            return new Conditions(matchType, yetToBat, bowlingTeam, runsNeeded, onWicket, pitch, minds, ballAge,
                    weather, phase, reviews, landingOn, end, field, ground, category, freeHits, knockRisk,
                    inTheField, wear);
        }

        /**
         * @return the field the bowler bowls to: the one set, or the standard one for the phase and their style
         */
        Field fieldFor(Player bowler) {
            return switch (field) {
                case FieldEffect.Placed(Field placed) -> placed;
                case FieldEffect.Standard _ -> FieldPreset.STANDARD.field(phase, bowler.bowlingAttributes().style());
            };
        }

        /**
         * The ball the {@code striker} faces next, which differs from the others of the over only in who is at which
         * end, in how far through the over it is and in what the striker's mind makes of the innings so far.
         *
         * @param legalBalls  the legal balls already bowled in the over
         * @param stillNeeded the runs the batting side still needs to win, if it's chasing
         * @param bouncersBowled the bouncers already bowled in the over
         */
        Delivery delivery(Player bowler, Player striker, Player nonStriker, int keeping, KeeperStance stance,
                          double arm, int legalBalls, OptionalInt stillNeeded, int bouncersBowled) {
            PlayerMind batter = minds.batting().mind(striker);
            PlayerMind bowling = minds.bowling().mind(bowler);
            return new Delivery(bowler, striker, matchType, batter.intent(), pitch, batter.batterState(), ballAge,
                    bowling.bowlingRatingLost(), keeping, batter.pressure(), weather, phase, nonStriker,
                    Landing.NEUTRAL, field, null, ground, reading(batter, bowler), category, arm,
                    batter.farm(nonStriker, legalBalls, stillNeeded), false, stance, SetUp.NONE,
                    bouncersBowled, batter.facing(bowling), batter.facingUnder(bowling), wear,
                    batter.roleFit(), ShotKind.ORTHODOX);
        }

        /**
         * @return what the batter makes of the field. The standard field is the usual one, so there's nothing in it
         * to read
         */
        private FieldReading reading(PlayerMind batter, Player bowler) {
            return switch (field) {
                case FieldEffect.Standard _ -> FieldReading.NONE;
                case FieldEffect.Placed(Field placed) -> batter.read(placed,
                        FieldPreset.STANDARD.field(phase, bowler.bowlingAttributes().style()), matchType,
                        bowler.bowlingAttributes().speedInMph());
            };
        }

        public Conditions {
            Objects.requireNonNull(matchType, "matchType");
            yetToBat = List.copyOf(Objects.requireNonNull(yetToBat, "yetToBat"));
            Objects.requireNonNull(runsNeeded, "runsNeeded");
            Objects.requireNonNull(onWicket, "onWicket");
            Objects.requireNonNull(pitch, "pitch");
            Objects.requireNonNull(minds, "minds");
            Objects.requireNonNull(weather, "weather");
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(reviews, "reviews");
            Objects.requireNonNull(end, "end");
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(inTheField, "inTheField");
            Objects.requireNonNull(wear, "wear");
            // Turned to the end the over is bowled towards, so that the leg side is the side of the ground it is
            ground = Objects.requireNonNull(ground, "ground").bowledTowards(end);
        }
    }

    /**
     * The reviews to be had.
     *
     * @param batting  how many the batting side has left
     * @param bowling  how many the bowling side has left
     * @param juncture where the innings stood when the over, or the rest of it, began, for whether a captain misses
     *                 the call on a review (see {@link Captaincy}). It comes with the reviews, rather than being
     *                 worked out when an appeal is made, as an over is bowled without the innings to hand
     */
    public record Reviews(int batting, int bowling, Captaincy.Juncture juncture) {
        public static final Reviews NONE = new Reviews(0, 0);

        /**
         * The reviews to be had, for a test of an over bowled with no innings to say where it stands, so with no
         * captain to miss a call, and no easy game whose lapses need seeding. {@code InningsCalculator} always gives
         * the juncture.
         */
        public Reviews(int batting, int bowling) {
            this(batting, bowling, Captaincy.Juncture.NONE);
        }

        public Reviews {
            Objects.requireNonNull(juncture, "juncture");
        }

        int left(Appeal.Side side) {
            return side == Appeal.Side.BATTING ? batting : bowling;
        }
    }

    /**
     * What happens when a wicket falls part way through an over.
     */
    public enum OnWicket {
        /**
         * The first of {@link Conditions#yetToBat()} comes in and the over carries on, unless the batter out of it
         * is a concussed one whose replacement has to be chosen, when it stops as for {@link #STOP}
         */
        SEND_IN_NEXT,
        /**
         * The over stops so the next batter can be chosen. It doesn't stop if nobody is left to come in, or the
         * wicket fell on the ball that won the match
         */
        STOP
    }

    /**
     * Either a finished over, or one stopped part way through, for a batter or a review.
     */
    public sealed interface Result {
        /**
         * The over has stopped for the user to decide whether to review its last ball.
         */
        record UnderReview(PartOver partOver) implements Result {
        }

        /**
         * The over was bowled to its end, or until the match was won or the batting side was all out.
         */
        record Finished(Over over) implements Result {
        }

        /**
         * A wicket, or a batter retiring hurt, has stopped the over, which waits for the next batter, and for a
         * concussed batter's replacement to be chosen first. A concussion stops it even with nobody else to come in.
         */
        record Stopped(PartOver partOver) implements Result {
        }
    }

    /**
     * @return where the keeper stands to the bowler, if they choose, or where they usually stand if they don't or
     * there's no keeper to say
     */
    private static KeeperStance stance(Conditions conditions, Player bowler) {
        Team side = conditions.bowlingTeam();
        Player keeper = side == null ? null : side.wicketkeeper();
        return keeper == null || !conditions.inTheField().keeperChooses() ? KeeperStance.USUAL
                : StandingUp.stance(keeper, bowler, conditions.matchType());
    }

    /**
     * @return the keeping rating of the bowling side's wicketkeeper, or an average one's if there's no side or no
     * keeper to say
     */
    private static int keeping(Team bowlingTeam) {
        Player keeper = bowlingTeam == null ? null : bowlingTeam.wicketkeeper();
        return keeper == null ? FieldingAttributes.AVERAGE_RATING : keeper.fielding().keeping();
    }

    /**
     * @return how much stronger the bowling side's arms are than its speed (see {@link Delivery#arm()}): the mean of
     * each fielder's throwing less their speed, leaving out the keeper and the bowler, who throw nobody out from the
     * field. Nothing if there's no side to say, or nobody whose arm differs from their speed
     */
    static double arm(Team bowlingTeam, Player bowler) {
        if (bowlingTeam == null) {
            return 0;
        }
        Player keeper = bowlingTeam.wicketkeeper();
        int gap = 0;
        int fielders = 0;
        List<Player> side = bowlingTeam.players();
        for (int i = 0; i < side.size(); i++) {
            Player player = side.get(i);
            if (player.equals(keeper) || player.equals(bowler)) {
                continue;
            }
            gap += player.fielding().throwing() - player.fielding().speed();
            fielders++;
        }
        return fielders == 0 ? 0 : (double) gap / fielders;
    }
}
