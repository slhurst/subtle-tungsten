package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.merrihurst.subtletungsten.engine.ball.BallOdds.NEUTRAL_EDGE;

/**
 * Like {@link ProbabilityBasedBallCalculator}, but matches the batter's specific abilities against the kind of bowler
 * they're facing rather than only comparing overall ratings:
 * <ul>
 *     <li>the batter's seam or spin ability counts, depending on whether the bowler bowls spin</li>
 *     <li>staying in depends on defensive ability, shading towards aggressive ability in shorter formats where batters
 *     take more risks</li>
 *     <li>scoring depends on aggressive ability</li>
 *     <li>a bowler quicker than is typical for their style is a little harder to face, and a slower one a little easier</li>
 *     <li>a quick bowler is harder to face for a batter weaker against the short ball than their overall rating, and
 *     easier for one stronger against it (see {@link #shortBallEdge})</li>
 *     <li>a pair who run well take more 2s and 3s and are run out less, the striker and non-striker counting alike
 *     (see {@link Running#running})</li>
 *     <li>a power hitter hits more boundaries but scores off fewer balls (see {@link Approach#power})</li>
 *     <li>a spinner is harder to face on a worn pitch that turns, and easier on a fresh one</li>
 *     <li>a seamer is harder to face on a fresh pitch with seam movement, and easier on a worn one</li>
 *     <li>any bowler is harder to face on a worn pitch with uneven bounce, and easier on a fresh one, a seamer much
 *     more so than a spinner</li>
 *     <li>a seamer is harder to face with a new ball and easier with a soft one, and a fast or fast-medium one is
 *     harder again with an old ball that reverse swings (see {@link #ballAgeRating})</li>
 *     <li>in a multi-day match, a new ball races off the bat and a soft one doesn't, and a spinner is easier to face
 *     with a new ball, which they can't grip, and harder with an old one (see {@link BallWear})</li>
 *     <li>a spinner is harder to face when they turn the ball away from the bat (see
 *     {@link BowlingAttributes#turnsAwayFrom})</li>
 *     <li>a seamer is harder to face under cloud cover, when the ball swings, and a little easier under clear skies,
 *     when it doesn't; and every bowler is easier to face with a ball wet from the dew, a spinner most (see
 *     {@link #weatherRating})</li>
 *     <li>a bowler more accurate than their overall rating is harder to score off (with a neutral landing; a
 *     pitched one lands closer to the target instead, see {@link #accuracyEdge}) and bowls fewer wides and
 *     no-balls, and one who moves the ball more than it is harder to stay in against and makes more of the conditions
 *     that help their movement: the new ball, cloud cover, reverse swing and seam movement for a seamer, a turning
 *     pitch and turning it away from the bat for a spinner (see {@link #ACCURACY_WEIGHT} and
 *     {@link #movementFactor})</li>
 *     <li>a tired bowler is easier to face (see {@code Workload})</li>
 *     <li>a batter facing a free hit swings harder still than one attacking, as only a run out can get them out (see
 *     {@link Approach#FREE_HIT})</li>
 *     <li>a batter told to attack or defend shifts the odds by an amount depending on their aggressive or defensive
 *     ability (see {@link Approach})</li>
 *     <li>a batter still getting set, just back from a break, tiring late in a long innings or nearing a hundred is
 *     more likely to get out (see {@link Temperament#whenFaced(Approach, BatterState)})</li>
 *     <li>a day-night match's pink ball helps the seamers more under the lights, and reverses and turns less (see
 *     {@link PinkBall})</li>
 *     <li>each player's {@link Player#form() form} for the match adds to all their batting abilities, or to their
 *     bowling rating</li>
 *     <li>a run of dot balls makes a wicket a little more likely, and a settled partnership a little less (see
 *     {@link Pressure}), and two or more wickets in quick succession unsettle the batters in a collapse (see
 *     {@link PressureOdds#inACollapse})</li>
 *     <li>a batter sure of themselves from a run of scores in the matches before gets set more surely, and one
 *     out of form is scratchier until they have; a bowler among the wickets finds a few more (see
 *     {@link Confidence#apply})</li>
 *     <li>a captain's management lifts or lowers the rest of their side, and the captain plays above or below
 *     themselves by how well they carry the job, as rating points added like form (see {@link Leadership})</li>
 *     <li>a batter who minds where they bat plays a little above themselves in their place in the order and below
 *     out of it, as rating points added like form (see {@link Delivery#roleFit()})</li>
 *     <li>a set batter farming the strike from a tailender turns down singles early in the over and looks for one
 *     at its end (see {@link Farming})</li>
 *     <li>in a limited-overs innings, the powerplay's field gives more boundaries and more catches, and the middle
 *     overs' field fewer runs (see {@link Approach#inPhase})</li>
 *     <li>a field other than the standard one trades wickets, runs and boundaries against it, by how well each covers
 *     where a ball of this line and length is hit (see {@link FieldOdds})</li>
 *     <li>a short boundary gives more 4s and many more 6s, and fewer catches in the deep, and a long one the reverse
 *     (see {@link GroundOdds})</li>
 *     <li>a wind carries balls hit with it over the rope and holds up those hit into it (see {@link WindOdds}), and
 *     is worth a little to a seamer with it behind them or blowing the way they swing the ball, and to a spinner
 *     bowling into it (see {@link Breeze})</li>
 *     <li>a few deliveries are extras, fast bowlers' a little more often, and byes more often past a poor keeper (see
 *     {@link ExtraOdds#extra})</li>
 *     <li>how a wicket falls depends on the format and the ball as well as the bowler, the batter's approach and the
 *     pitch (see {@link DismissalMix})</li>
 *     <li>a ball with a {@link Landing.Pitched pitched landing} is judged on the pitch where it landed, and its length,
 *     line, movement and bounce shift the edges and how a wicket falls, and it's a wide only if it passed the batter
 *     beyond the format's wide line (see {@link LandingEffect}); one from wide of the crease, or across the batter
 *     rather than in at them, traps them LBW more or less often</li>
 *     <li>a ramp, reverse sweep or switch hit goes where the batter means it to, whatever the ball's line and length,
 *     scores off fewer balls and is riskier, more so for a batter not good at it (see {@link UnorthodoxOdds})</li>
 *     <li>a ball the bowler's earlier ones set up, such as the one that comes back after two that swing away, is
 *     harder to survive for a batter who doesn't read it, and easier to score off for one who does (see
 *     {@link SetUp})</li>
 *     <li>a variation, such as a googly or a slower ball, is harder to survive and to score off for a batter who
 *     doesn't pick it, and easier for one who does (see {@link VariationOdds})</li>
 * </ul>
 * A player with no form, whose specific abilities and traits all equal their overall rating (as do a bowler's
 * accuracy and movement), bowling at their style's typical
 * speed with a {@link Landing#NEUTRAL neutral} landing on a {@link PitchAttributes#MIDWAY} pitch in
 * {@link Weather#NEUTRAL} weather with a ball {@link #NEW_BALL_OVERS} overs old whose wear does nothing more
 * ({@link BallWear#NEUTRAL}) to an average keeper, outside any
 * {@link InningsPhase phase} (so in a Test, or when no phase is given) to the standard field at the
 * {@link GroundEffect#NEUTRAL reference ground}, gets the same odds as
 * from {@link ProbabilityBasedBallCalculator}, unless they're a spinner turning the ball away from the batter. The
 * probability-based calculator ignores phases, so in a limited-overs match the two differ by the phase's field.
 */
@Component
@Profile("!wicketOnly & !wicketLikely & !probabilityBased")
public class AttributeBasedBallCalculator implements BallCalculator {
    /**
     * Bowling rating points per mph above the bowler's typical speed. Not clamped here: {@link BowlingAttributes}
     * limits speeds to 30–105 mph, so the adjustment ranges from -30 (a fast bowler at 30 mph) to +27.5 (a wrist
     * spinner at 105 mph), and {@link BallOdds} clamps the edge's final effect on the odds.
     */
    private static final double RATING_PER_MPH = 0.5;

    /**
     * Bowling rating points a spinner gains per point of {@link PitchAttributes#spin()} above a midway pitch's, or
     * loses per point below. The pitch's spin rises steadily over a match, so the gains late on cancel out the losses
     * early on and spinners do about as well over a whole match as they did before the pitch counted. A fresh pitch
     * costs a spinner 6 points and a fully worn one gives them 6, before the rough.
     */
    static final double RATING_PER_SPIN_POINT = 0.4;

    /**
     * Bowling rating points a seamer gains per point of {@link PitchAttributes#unevenBounce()} above a midway pitch's,
     * or loses per point below. As with spin, uneven bounce rises steadily over a match, so batting is harder late on
     * and easier early on but about as hard over a whole match as before the pitch counted. A fresh pitch costs a
     * seamer 20 points and a fully worn one gives them 20. It's what makes a Test's last innings the hardest to bat
     * in, as it is in real Tests, where runs per wicket in the fourth innings are about three quarters of the
     * first's: at half this, for seamers and spinners alike, they were nearly nine tenths.
     */
    static final double RATING_PER_BOUNCE_POINT = 0.8;

    /**
     * Like {@link #RATING_PER_BOUNCE_POINT}, for a spinner. A slow ball that bounces unevenly gives the batter time to
     * adjust, so it's worth a quarter as much, and a worn pitch helps a spinner mostly by turning.
     */
    static final double SPIN_RATING_PER_BOUNCE_POINT = 0.2;

    /**
     * Bowling rating points a seamer gains per point of {@link PitchAttributes#seamMovement()} above a midway pitch's,
     * or loses per point below. Seam movement falls steadily over a match, so seamers gain early on what they lose
     * late on and do about as well over a whole match as they did before the pitch counted. A fresh pitch gives a
     * seamer 10 points and a fully worn one costs them 10. Like the other pitch rates, it's tuned independently.
     */
    static final double RATING_PER_SEAM_POINT = 0.4;

    /**
     * How many times as many balls a batter farming the strike scores off when looking for a single at the end of an
     * over (see {@link Farming#LOOK_FOR_ONE}), with as much smaller a share of them going to the rope. It makes up for
     * some of the singles turned down earlier in the over, so farming moves the strike more than it moves the score.
     */
    static final double LOOKING_FOR_ONE = 1.25;

    /**
     * Bowling rating points a seamer gains with a brand-new ball, while it's hard and shiny and swings. The bonus
     * fades evenly to nothing by the time the ball is {@link #NEW_BALL_OVERS} overs old.
     */
    static final double NEW_BALL_RATING = 10;

    /**
     * How many overs the new ball helps seamers for. The new-ball spell is commonly reckoned to be about 15 overs.
     */
    public static final int NEW_BALL_OVERS = 15;

    /**
     * Bowling rating points a seamer loses once the ball has gone soft, the easiest time to bat. The ball softens
     * evenly over the {@link #SOFT_BALL_OVERS} overs after the new ball has stopped helping. The penalty roughly
     * balances the new ball's help over a Test innings, so averages stay near where they were before the ball's age
     * counted.
     */
    static final double SOFT_BALL_RATING = 4;

    /**
     * How many overs the ball takes to go soft once it's no longer new.
     */
    static final int SOFT_BALL_OVERS = 10;

    /**
     * How many overs old the ball must be before it starts to reverse swing for fast bowlers. Only a Test ball lasts
     * that long: a 50-over innings uses a ball from each end, so neither gets old enough, and a T20 is too short.
     */
    public static final int REVERSE_SWING_FROM = 40;

    /**
     * Bowling rating points a fast or fast-medium bowler gains once the old ball reverse swings fully. The bonus builds
     * evenly from nothing at {@link #REVERSE_SWING_FROM} overs to all of it {@link #REVERSE_SWING_BUILDS_OVER} overs
     * later, as one side of the ball gets rougher.
     */
    static final double REVERSE_SWING_RATING = 6;

    /**
     * How many overs reverse swing takes to build to its full effect.
     */
    static final int REVERSE_SWING_BUILDS_OVER = 20;

    /**
     * Bowling rating points a spinner gains against a batter they turn the ball away from. It's a small edge, as
     * batters at this level are used to facing turn both ways. Turning in costs nothing: it brings bowled and LBW into
     * play, which roughly makes up for being easier to score off. So spinners do a little better overall than before
     * handedness counted.
     */
    static final double RATING_FOR_TURNING_AWAY = 5;

    /**
     * Bowling rating points a seamer gains under an overcast sky, when the ball swings more. It's worth a little more
     * than a new ball half way through its spell.
     */
    static final double OVERCAST_RATING = 6;

    /**
     * Bowling rating points a seamer loses under clear skies, when the ball does little in the air. Clear skies come
     * about twice as often as overcast ones (see {@code WeatherForecast}), so this is half {@link #OVERCAST_RATING} and
     * seamers do about as well over many matches as before the weather counted.
     */
    static final double CLEAR_SKY_RATING = -3;

    /**
     * Bowling rating points a spinner loses with a ball wet from the dew. A wet ball is hard to grip and won't turn,
     * which is why sides that expect dew choose to chase.
     */
    static final double DEW_SPIN_RATING = -8;

    /**
     * Bowling rating points a seamer loses with a ball wet from the dew. Their grip on the seam matters less than a
     * spinner's on the ball, so it's half as much.
     */
    static final double DEW_SEAM_RATING = -4;

    /**
     * How much of the gap between a bowler's accuracy and their overall rating counts towards how hard they are to
     * score off. It's half, as for a batter's specific abilities, which share the edge equally with another.
     */
    public static final double ACCURACY_WEIGHT = 0.5;

    /**
     * How much of the gap between a bowler's movement and their overall rating counts towards how hard they are to
     * stay in against, for the same reason as {@link #ACCURACY_WEIGHT}.
     */
    public static final double MOVEMENT_WEIGHT = 0.5;

    /**
     * How far a bowler's movement must be above their overall rating to double what the conditions that help movement
     * are worth to them, or below it to take them away entirely (see {@link #movementFactor}).
     */
    static final double MOVEMENT_POINTS_PER_CONDITIONS = 50;

    /**
     * The speed above which a seamer starts to trouble batters with the short ball: a bouncer much slower than this
     * gives them time to get out of the way or hit it.
     */
    static final int SHORT_BALL_FROM_MPH = 75;

    /**
     * The speed from which the short ball is as much of a threat as it gets.
     */
    static final int SHORT_BALL_FULL_MPH = 90;

    /**
     * How much of the gap between a batter's short-ball ability and their overall rating counts against the quickest
     * bowlers. It's half, as for a batter's specific abilities, which share the edge equally with another.
     */
    static final double SHORT_BALL_WEIGHT = 0.5;

    /**
     * How much of the gap between a bowler's death bowling and their overall rating is added to their rating in the
     * death overs. It's half, as for a bowler's accuracy and movement.
     */
    public static final double DEATH_WEIGHT = 0.5;

    private final RandomGenerator random;

    public AttributeBasedBallCalculator() {
        this.random = RandomGenerator.getDefault();
    }

    public AttributeBasedBallCalculator(long seed) {
        this.random = RandomGeneratorFactory.getDefault().create(seed);
    }

    /**
     * How far staying in depends on aggressive rather than defensive ability: 0 is all defence, 1 all aggression.
     */
    static double aggression(MatchType matchType) {
        return switch (matchType.tempo()) {
            case LONG -> 0.2;
            case ONE_DAY -> 0.5;
            case TWENTY20 -> 0.8;
        };
    }

    /**
     * The delivery's fatigue is taken straight off the bowler's rating, so a tired bowler is easier to face in every
     * way; the keeping decides how many byes get through (see {@link ExtraOdds#byeFactor}); the batter's state how set,
     * tired and nervous they are (see {@link Temperament#whenFaced(Approach, BatterState)}); the pressure shifts
     * the chance of a wicket (see {@link PressureOdds#underPressure}); the weather shifts the bowler's rating (see
     * {@link #weatherRating}); how the batter reads the field scales their approach (see
     * {@link Approach#of(org.merrihurst.subtletungsten.model.field.FieldReading, BattingAttributes)});
     * the phase and the field scale the odds, the field by where the landing sends shots (see
     * {@link FieldOdds}); the landing says how the pitch played and what else the ball did (see
     * {@link LandingEffect}); and a ball the bowler has set the batter up for is harder to survive unless the batter
     * reads it (see {@link SetUp}).
     */
    @Override
    public BallResult calculateBall(Delivery delivery) {
        Player bowler = delivery.bowler();
        Player batter = delivery.batter();
        MatchType matchType = delivery.matchType();
        BattingAggression aggression = delivery.aggression();
        LandingEffect landing = LandingEffect.of(delivery);
        PitchAttributes pitch = landing.surface();
        int ballAge = delivery.ballAge();
        Category category = delivery.category();
        BallOdds odds = BallOdds.of(matchType, category);

        BattingAttributes batting = batter.battingAttributes();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        double bowlingRating = bowlingRating(bowling, pitch, batting.hand(), ballAge, category)
                + weatherRating(bowling, delivery.weather()) + bowler.form() - delivery.fatigue()
                + deathRating(bowling, delivery.phase());
        // Nor does a calm, which every match was played in then
        Wind wind = delivery.weather().wind();
        if (!wind.calm()) {
            bowlingRating += Breeze.of(wind, delivery.ground().towards()).rating(bowling, ballAge,
                    delivery.weather().light());
        }
        // The wear adds nothing as the engine was calibrated, so it's left out of the sums rather than adding 0
        BallWear wear = delivery.wear();
        if (!wear.none() && bowling.style().isSpin()) {
            bowlingRating += movementFactor(bowling) * wear.spinRating();
        }
        // Nor is anything added for a match that isn't a day-night one
        PlayingLight light = delivery.weather().light();
        if (light.pinkBall()) {
            bowlingRating += PinkBall.rating(bowling, ballAge, light);
        }
        // Captains lift or lower their players as form does, but only where there are any, so that a match without
        // them adds nothing to the sums
        Leadership leadership = delivery.leadership();
        double batterLift = 0;
        if (!leadership.none()) {
            bowlingRating += leadership.bowler();
            batterLift = leadership.batter();
        }
        // So does batting in or out of their place in the order, but only for a batter who minds where they bat
        if (delivery.roleFit() != 0) {
            batterLift += delivery.roleFit();
        }
        double againstStyle = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
        double approach = batting.defensiveAbility()
                + (batting.aggressiveAbility() - batting.defensiveAbility()) * aggression(matchType);

        // Positive when the batter is better than the bowler, relative to an average match-up. Technique against
        // this kind of bowling and the batter's approach are weighted equally: neither obviously dominates, and an
        // equal split keeps a flat-ability player's edge equal to their overall rating's. Form lifts every ability
        // alike, so it adds to both edges in full.
        // A bowler's movement takes wickets and their accuracy stops runs, so each counts on its own side
        double shortBall = shortBallEdge(batting, bowling, category);
        // A seamer's bounce and a spinner's flight are only gaps, and add nothing to either edge when there are none
        double flight = BowlerCraft.flightEdge(bowling);
        double survivalEdge = (againstStyle + approach) / 2 + batter.form() + batterLift - bowlingRating
                - (bowling.movement() - bowling.overallRating()) * MOVEMENT_WEIGHT - NEUTRAL_EDGE + shortBall
                + landing.survivalEdge() + delivery.setUp().survivalEdge()
                - BowlerCraft.bounceEdge(bowling, category) - flight;
        double scoringEdge = (againstStyle + batting.aggressiveAbility()) / 2 + batter.form() + batterLift
                - bowlingRating - accuracyEdge(bowling, delivery.landing()) - NEUTRAL_EDGE + shortBall
                + landing.scoringEdge() + delivery.setUp().scoringEdge() + flight * BowlerCraft.FLIGHT_SCORING_SHARE;

        // Only a ball that isn't the bowler's stock ball changes either edge
        VariationOdds variation = VariationOdds.of(delivery);
        survivalEdge += variation.survival();
        scoringEdge += variation.scoring();

        double calm = Temperament.calm(batting);
        Approach told = Approach.of(aggression, batting).times(Approach.of(delivery.reading(), batting));
        if (delivery.freeHit()) {
            told = told.times(Approach.FREE_HIT);
        }
        // Each of these only multiplies the factors, so the order they're applied in makes no difference
        Approach settled = odds.temperament().whenFaced(told, delivery.batterState(), calm);
        Approach pressed = odds.pressureOdds().underPressure(settled, delivery.pressure(), calm,
                BowlerCraft.squeeze(bowling));
        Approach collapsing = PressureOdds.inACollapse(pressed, delivery.pressure(), batting);
        Approach chosen = delivery.confidence().apply(collapsing, delivery.batterState());
        Approach field = FieldOdds.of(delivery);
        GroundOdds ground = GroundOdds.of(delivery);
        Approach scoring = chosen.withField(field).withField(Approach.power(batting))
                .withField(new Approach(1, 1, landing.boundaryFactor())).withField(ground.scoring());
        if (!wear.none()) {
            scoring = scoring.withField(new Approach(1, 1, wear.boundaryFactor()));
        }
        // Without a non-striker to go by, the striker is taken to have a partner who runs just as they do
        BattingAttributes partner = delivery.nonStriker() == null ? batting : delivery.nonStriker().battingAttributes();
        double running = Running.running(batting, partner, delivery.arm());
        double runOutRisk = Running.runOutRisk(batting, partner, delivery.arm());
        DismissalMix mix = landing.applyTo(odds.dismissals(
                DismissalMix.of(bowling.style(), aggression, pitch, matchType, ballAge, delivery.keeperStance())));
        // A poorly running pair gets out more often, and a good one less, by as much as their run outs change
        Approach survival = chosen.withWickets(mix.wicketsWithRunOuts(runOutRisk));
        if (delivery.shot() != ShotKind.ORTHODOX) {
            UnorthodoxOdds unorthodox = UnorthodoxOdds.of(delivery);
            mix = unorthodox.applyTo(mix);
            survival = survival.withWickets(unorthodox.wickets());
            scoring = scoring.withField(unorthodox.scoring());
        }
        // The ground's catches in the deep come and go as the field's catches do, so it's applied with the field's
        double catches = field.wicketFactor() * groundWickets(ground, mix, delivery);

        Extra extra = odds.extraOdds().extra(random, bowling, delivery.keepingForByes(), landing.wide(),
                landing.noBall());
        if (extra != null) {
            return odds.extraBall(random, extra, batter, scoringEdge, scoring, running);
        }
        return switch (odds.wicket(random, survivalEdge, survival, catches)) {
            case OUT -> wicket(random, batter, mix.withRunOuts(runOutRisk).withFewerCatches(catches));
            case CAUGHT_BY_THE_FIELD -> new BallResult(0, true, batter, WicketType.CAUGHT);
            case NOT_OUT -> new BallResult(farmed(odds.runOdds().runs(random, scoringEdge,
                    lookingForOne(scoring, delivery.farming()), running), delivery.farming()), false, batter, null);
        };
    }

    /**
     * @return the approach of a batter farming the strike: at the end of the over, one looking for a single scores off
     * {@link #LOOKING_FOR_ONE} times as many balls and sends fewer to the rope, pushing into the gaps rather than
     * swinging. Otherwise the approach is left as it was, so it draws as before
     */
    private static Approach lookingForOne(Approach scoring, Farming farming) {
        return farming == Farming.LOOK_FOR_ONE
                ? scoring.withField(new Approach(1, LOOKING_FOR_ONE, 1 / LOOKING_FOR_ONE)) : scoring;
    }

    /**
     * @return the runs taken off a ball that would have gone for {@code runs}: early in the over, a batter farming the
     * strike turns down a single, so it's a dot ball. It's decided after the draw, so it draws the same numbers. Only
     * runs off the bat come through here, as byes, leg byes and the rest are drawn as extras
     */
    private static int farmed(int runs, Farming farming) {
        return farming == Farming.REFUSE_SINGLES && runs == 1 ? 0 : runs;
    }

    /**
     * What the ground multiplies the chance of a wicket by, through the catches in the deep: the caught share of this
     * mix, times the share of those the field would take in the deep where the shot goes (see
     * {@link FieldOdds#caughtInTheDeep}). The reference ground's is exactly 1, without working out the rest.
     */
    private static double groundWickets(GroundOdds ground, DismissalMix mix, Delivery delivery) {
        if (ground.deepCatchFactor() == 1) {
            return 1;
        }
        return ground.wickets(mix.caught() / DismissalMix.COMMON_ROLLS * FieldOdds.caughtInTheDeep(delivery));
    }

    /**
     * What a bowler's accuracy takes off the batter's scoring edge: {@link #ACCURACY_WEIGHT} of the gap between it and
     * their overall rating with a {@link Landing#NEUTRAL neutral} landing, which has no spread to carry it, and nothing
     * with a {@link Landing.Pitched pitched} one. There accuracy has already decided how close to the target the ball
     * landed, and the line and length it landed on are worth what they are (see {@link LandingEffect}), so counting it
     * again here would reward an accurate bowler twice.
     */
    static double accuracyEdge(BowlingAttributes bowling, Landing landing) {
        return switch (landing) {
            case Landing.Neutral _ -> (bowling.accuracy() - bowling.overallRating()) * ACCURACY_WEIGHT;
            case Landing.Pitched _ -> 0;
        };
    }

    /**
     * What a bowler's skill at the death adds to their rating: {@link #DEATH_WEIGHT} of the gap between it and their
     * overall rating in the {@link InningsPhase#DEATH_OVERS death overs}, and nothing in any other phase. Adding
     * nothing leaves the rating exactly as it was, so a bowler whose death bowling equals their rating is unchanged.
     * It's public so that the computer's captain credits a death bowler by the same measure.
     */
    public static double deathRating(BowlingAttributes bowling, InningsPhase phase) {
        return phase == InningsPhase.DEATH_OVERS ? (bowling.death() - bowling.overallRating()) * DEATH_WEIGHT : 0;
    }

    /**
     * What a batter's play against the short ball adds to their edge: nothing against a spinner or a seamer no quicker
     * than {@link #SHORT_BALL_FROM_MPH}, rising evenly to {@link #SHORT_BALL_WEIGHT} of the gap between their
     * short-ball ability and their overall rating at {@link #SHORT_BALL_FULL_MPH}. Negative for a batter weaker against
     * it. Like the gaps for a batter's other abilities it isn't clamped here, as {@link BallOdds} clamps the edge's
     * final effect on the odds. It's public so that the computer's captain judges a weakness against the short ball by
     * the same measure, whichever calculator is in use.
     */
    public static double shortBallEdge(BattingAttributes batting, BowlingAttributes bowling) {
        return shortBallEdge(batting, bowling, Category.MEN);
    }

    /**
     * Like {@link #shortBallEdge(BattingAttributes, BowlingAttributes)}, with the bowler's speed judged against their
     * own category's (see {@link BowlingAttributes#speedAsMensInMph}): a quick woman's bouncer troubles a woman as a
     * quick man's troubles a man.
     */
    public static double shortBallEdge(BattingAttributes batting, BowlingAttributes bowling, Category category) {
        if (bowling.style().isSpin()) {
            return 0;
        }
        return (batting.shortBallAbility() - batting.overallRating()) * SHORT_BALL_WEIGHT
                * shortBallThreat(bowling, category);
    }

    /**
     * @return how much of a threat a seamer's short ball is, by their speed for their category: none below
     * {@link #SHORT_BALL_FROM_MPH}, rising evenly to all of it at {@link #SHORT_BALL_FULL_MPH}
     */
    static double shortBallThreat(BowlingAttributes bowling, Category category) {
        return Math.clamp((bowling.speedAsMensInMph(category) - SHORT_BALL_FROM_MPH)
                / (double) (SHORT_BALL_FULL_MPH - SHORT_BALL_FROM_MPH), 0, 1);
    }

    private static double bowlingRating(BowlingAttributes bowling, PitchAttributes pitch, BattingHand hand,
                                        int ballAge, Category category) {
        // The pitch adjustments add nothing on a midway pitch, leaving the rating exactly as it was, so seeded
        // simulations don't change. Uneven bounce is the pitch's doing, not the bowler's, so movement doesn't scale it
        double rating = bowling.overallRating()
                + (bowling.speedInMph() - bowling.style().typicalSpeedInMph(category)) * RATING_PER_MPH
                + (pitch.unevenBounce() - PitchAttributes.MIDWAY.unevenBounce())
                * (bowling.style().isSpin() ? SPIN_RATING_PER_BOUNCE_POINT : RATING_PER_BOUNCE_POINT);
        // Each term is scaled on its own, rather than their sum, so that with a factor of 1 they're added in the same
        // order as before movement counted, and the floating-point sums, and so seeded simulations, don't change
        if (bowling.style().isSpin()) {
            double movement = movementFactor(bowling);
            return rating + movement * (pitch.spin() - PitchAttributes.MIDWAY.spin()) * RATING_PER_SPIN_POINT
                    + movement * (bowling.turnsAwayFrom(hand) ? RATING_FOR_TURNING_AWAY : 0);
        }
        // A seamer's movement is their seam off the pitch and their swing with the new ball, which are each their
        // movement unless they have detail of their own
        return rating + BowlerCraft.seamFactor(bowling) * (pitch.seamMovement() - PitchAttributes.MIDWAY.seamMovement())
                * RATING_PER_SEAM_POINT + BowlerCraft.swingFactor(bowling) * ballAgeRating(bowling.style(), ballAge);
    }

    /**
     * How many times their usual worth the conditions that help a bowler move the ball are to this one: 1 when their
     * movement equals their overall rating, rising to 2 when it's {@link #MOVEMENT_POINTS_PER_CONDITIONS} above it and
     * falling to none as far below. A big swinger gets more out of a new ball or a cloudy day, and loses more when
     * the ball goes soft or the sky clears, than a bowler who relies on line and length.
     */
    public static double movementFactor(BowlingAttributes bowling) {
        return Math.clamp(1 + (bowling.movement() - bowling.overallRating()) / MOVEMENT_POINTS_PER_CONDITIONS, 0, 2);
    }

    /**
     * What the weather is worth to a bowler of this style: cloud cover helps the seamers swing it and clear skies don't,
     * and dew takes away everyone's grip, a spinner's most. {@link Weather#NEUTRAL} is worth nothing, which leaves the
     * rating as it was before the weather counted, so seeded simulations don't change.
     */
    static double weatherRating(BowlingStyle style, Weather weather) {
        return weatherRating(style, weather, 1);
    }

    /**
     * Like {@link #weatherRating(BowlingStyle, Weather)}, but the sky's effect on a seamer's swing is scaled by how much
     * they swing the ball (see {@link BowlerCraft#swingFactor}, which is {@link #movementFactor} for a bowler with no
     * detail of their own). Dew takes away everyone's grip alike.
     */
    public static double weatherRating(BowlingAttributes bowling, Weather weather) {
        return weatherRating(bowling.style(), weather, BowlerCraft.swingFactor(bowling));
    }

    private static double weatherRating(BowlingStyle style, Weather weather, double movement) {
        if (style.isSpin()) {
            return weather.dew() ? DEW_SPIN_RATING : 0;
        }
        double sky = switch (weather.sky()) {
            case CLEAR -> CLEAR_SKY_RATING;
            case CLOUDY -> 0;
            case OVERCAST -> OVERCAST_RATING;
        };
        return sky * movement + (weather.dew() ? DEW_SEAM_RATING : 0);
    }

    /**
     * What the ball's age is worth to a seamer: the new ball swings and seams, a soft one does neither, and an old one
     * reverse swings for the quicker bowlers. A ball just {@link #NEW_BALL_OVERS} overs old gives nothing, which leaves
     * the rating as it was before the ball's age counted. Spinners don't care how old the ball is, so it's only applied
     * to seamers, and {@code style} only decides whether they reverse it.
     */
    public static double ballAgeRating(BowlingStyle style, int ballAge) {
        double newBall = NEW_BALL_RATING * Math.clamp(1 - ballAge / (double) NEW_BALL_OVERS, 0, 1);
        double soft = SOFT_BALL_RATING * Math.clamp((ballAge - NEW_BALL_OVERS) / (double) SOFT_BALL_OVERS, 0, 1);
        if (style != BowlingStyle.FAST && style != BowlingStyle.FAST_MEDIUM) {
            return newBall - soft;
        }
        return newBall - soft + reverseSwingRating(style, ballAge);
    }

    /**
     * @return the part of {@link #ballAgeRating} that's reverse swing, which only the quicker bowlers find
     */
    static double reverseSwingRating(BowlingStyle style, int ballAge) {
        if (style != BowlingStyle.FAST && style != BowlingStyle.FAST_MEDIUM) {
            return 0;
        }
        return REVERSE_SWING_RATING
                * Math.clamp((ballAge - REVERSE_SWING_FROM) / (double) REVERSE_SWING_BUILDS_OVER, 0, 1);
    }
}
