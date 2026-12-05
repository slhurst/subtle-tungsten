package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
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
 *     <li>a spinner is harder to face on a worn pitch that turns, and easier on a fresh one</li>
 *     <li>a seamer is harder to face on a fresh pitch with seam movement, and easier on a worn one</li>
 *     <li>any bowler is harder to face on a worn pitch with uneven bounce, and easier on a fresh one</li>
 *     <li>a seamer is harder to face with a new ball and easier with a soft one, and a fast or fast-medium one is
 *     harder again with an old ball that reverse swings (see {@link #ballAgeRating})</li>
 *     <li>a spinner is harder to face when they turn the ball away from the bat (see
 *     {@link BowlingAttributes#turnsAwayFrom})</li>
 *     <li>a seamer is harder to face under cloud cover, when the ball swings, and a little easier under clear skies,
 *     when it doesn't; and every bowler is easier to face with a ball wet from the dew, a spinner most (see
 *     {@link #weatherRating})</li>
 *     <li>a tired bowler is easier to face (see {@code Workload})</li>
 *     <li>a batter told to attack or defend shifts the odds by an amount depending on their aggressive or defensive
 *     ability (see {@link BallOdds.Approach})</li>
 *     <li>a batter still getting set, just back from a break, tiring late in a long innings or nearing a hundred is
 *     more likely to get out (see {@link BallOdds#whenFaced(BallOdds.Approach, BatterState)})</li>
 *     <li>each player's {@link Player#form() form} for the match adds to all their batting abilities, or to their
 *     bowling rating</li>
 *     <li>a run of dot balls makes a wicket a little more likely, and a settled partnership a little less (see
 *     {@link Pressure})</li>
 *     <li>in a limited-overs innings, the powerplay's field gives more boundaries and more catches, and the middle
 *     overs' field fewer runs (see {@link BallOdds#inPhase})</li>
 *     <li>a few deliveries are extras, fast bowlers' a little more often, and byes more often past a poor keeper (see
 *     {@link BallOdds#extra})</li>
 *     <li>how a wicket falls depends on the format and the ball as well as the bowler, the batter's approach and the
 *     pitch (see {@link DismissalMix})</li>
 * </ul>
 * A player with no form, whose specific abilities all equal their overall rating, bowling at their style's typical
 * speed on a {@link PitchAttributes#MIDWAY} pitch in {@link Weather#NEUTRAL} weather with a ball
 * {@link #NEW_BALL_OVERS} overs old to an average keeper, outside any {@link InningsPhase phase} (so in a Test, or
 * when no phase is given), gets the same odds as from {@link ProbabilityBasedBallCalculator}, unless they're a spinner
 * turning the ball away from the batter. The probability-based calculator ignores phases, so in a limited-overs match
 * the two differ by the phase's field.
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
     * costs a spinner 12 points and a fully worn one gives them 12.
     */
    static final double RATING_PER_SPIN_POINT = 0.4;

    /**
     * Bowling rating points every bowler gains per point of {@link PitchAttributes#unevenBounce()} above a midway
     * pitch's, or loses per point below. As with spin, uneven bounce rises steadily over a match, so batting is harder
     * late on and easier early on but about as hard over a whole match as before the pitch counted. A fresh pitch
     * costs a bowler 10 points and a fully worn one gives them 10. It shares its value with
     * {@link #RATING_PER_SPIN_POINT} only by coincidence; the two are tuned independently.
     */
    static final double RATING_PER_BOUNCE_POINT = 0.4;

    /**
     * Bowling rating points a seamer gains per point of {@link PitchAttributes#seamMovement()} above a midway pitch's,
     * or loses per point below. Seam movement falls steadily over a match, so seamers gain early on what they lose
     * late on and do about as well over a whole match as they did before the pitch counted. A fresh pitch gives a
     * seamer 10 points and a fully worn one costs them 10. Like the other pitch rates, it's tuned independently.
     */
    static final double RATING_PER_SEAM_POINT = 0.4;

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
    static final int REVERSE_SWING_FROM = 40;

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
        return switch (matchType) {
            case TEST -> 0.2;
            case FIFTY_OVER -> 0.5;
            case TWENTY_OVER -> 0.8;
        };
    }

    /**
     * Bowls with a fresh bowler and a ball {@link #NEW_BALL_OVERS} overs old, so neither the ball nor tiredness
     * makes a difference.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                  PitchAttributes pitch, int ballsFaced) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced, NEW_BALL_OVERS, 0);
    }

    /**
     * Bowls with an average wicketkeeper, who lets through the format's usual byes.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced, ballAge, fatigue,
                FieldingAttributes.AVERAGE_RATING);
    }

    /**
     * Bowls to a batter who has scored nothing and been through no break, so only getting set and tiring count.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue, int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, BatterState.faced(ballsFaced), ballAge,
                fatigue, keeping);
    }

    /**
     * Bowls with no pressure on the batting side: no dot balls in a row and a partnership just begun.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                Pressure.NONE);
    }

    /**
     * Bowls in {@link Weather#NEUTRAL} weather, which makes no difference.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, Weather.NEUTRAL);
    }

    /**
     * Bowls outside any phase of the innings, so with the field set as in a Test.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure, Weather weather) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, InningsPhase.NONE);
    }

    /**
     * @param fatigue     taken straight off the bowler's rating, so a tired bowler is easier to face in every way
     * @param keeping     how many byes get through (see {@link BallOdds#byeFactor})
     * @param batterState how set, tired and nervous the batter is (see
     *                    {@link BallOdds#whenFaced(BallOdds.Approach, BatterState)})
     * @param pressure    shifts the chance of a wicket (see {@link BallOdds#underPressure})
     * @param weather     shifts the bowler's rating (see {@link #weatherRating})
     * @param phase       how the field is set (see {@link BallOdds#inPhase})
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure, Weather weather, InningsPhase phase) {
        BallOdds odds = BallOdds.of(matchType);

        BattingAttributes batting = batter.battingAttributes();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        double bowlingRating = bowlingRating(bowling, pitch, batting.hand(), ballAge)
                + weatherRating(bowling.style(), weather) + bowler.form() - fatigue;
        double againstStyle = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
        double approach = batting.defensiveAbility()
                + (batting.aggressiveAbility() - batting.defensiveAbility()) * aggression(matchType);

        // Positive when the batter is better than the bowler, relative to an average match-up. Technique against
        // this kind of bowling and the batter's approach are weighted equally: neither obviously dominates, and an
        // equal split keeps a flat-ability player's edge equal to their overall rating's. Form lifts every ability
        // alike, so it adds to both edges in full.
        double survivalEdge = (againstStyle + approach) / 2 + batter.form() - bowlingRating - NEUTRAL_EDGE;
        double scoringEdge = (againstStyle + batting.aggressiveAbility()) / 2 + batter.form() - bowlingRating - NEUTRAL_EDGE;

        BallOdds.Approach chosen = odds.underPressure(
                odds.whenFaced(BallOdds.Approach.of(aggression, batting), batterState), pressure);
        BallOdds.Approach scoring = chosen.withField(BallOdds.inPhase(phase));

        Extra extra = odds.extra(random, bowling.style(), keeping);
        if (extra != null) {
            return odds.extraBall(random, extra, batter, scoringEdge, scoring);
        }
        return switch (odds.wicket(random, survivalEdge, chosen, phase)) {
            case OUT -> wicket(random, bowler, batter, aggression, pitch, matchType, ballAge);
            case CAUGHT_IN_THE_RING -> new BallResult(0, true, batter, WicketType.CAUGHT);
            case NOT_OUT -> new BallResult(odds.runs(random, scoringEdge, scoring), false, batter, null);
        };
    }

    private static double bowlingRating(BowlingAttributes bowling, PitchAttributes pitch, BattingHand hand,
                                        int ballAge) {
        // The pitch adjustments add nothing on a midway pitch, leaving the rating exactly as it was, so seeded
        // simulations don't change
        double rating = bowling.overallRating()
                + (bowling.speedInMph() - bowling.style().typicalSpeedInMph()) * RATING_PER_MPH
                + (pitch.unevenBounce() - PitchAttributes.MIDWAY.unevenBounce()) * RATING_PER_BOUNCE_POINT;
        if (bowling.style().isSpin()) {
            return rating + (pitch.spin() - PitchAttributes.MIDWAY.spin()) * RATING_PER_SPIN_POINT
                    + (bowling.turnsAwayFrom(hand) ? RATING_FOR_TURNING_AWAY : 0);
        }
        return rating + (pitch.seamMovement() - PitchAttributes.MIDWAY.seamMovement()) * RATING_PER_SEAM_POINT
                + ballAgeRating(bowling.style(), ballAge);
    }

    /**
     * What the weather is worth to a bowler of this style: cloud cover helps the seamers swing it and clear skies don't,
     * and dew takes away everyone's grip, a spinner's most. {@link Weather#NEUTRAL} is worth nothing, which leaves the
     * rating as it was before the weather counted, so seeded simulations don't change.
     */
    static double weatherRating(BowlingStyle style, Weather weather) {
        if (style.isSpin()) {
            return weather.dew() ? DEW_SPIN_RATING : 0;
        }
        double sky = switch (weather.sky()) {
            case CLEAR -> CLEAR_SKY_RATING;
            case CLOUDY -> 0;
            case OVERCAST -> OVERCAST_RATING;
        };
        return sky + (weather.dew() ? DEW_SEAM_RATING : 0);
    }

    /**
     * What the ball's age is worth to a seamer: the new ball swings and seams, a soft one does neither, and an old one
     * reverse swings for the quicker bowlers. A ball just {@link #NEW_BALL_OVERS} overs old gives nothing, which leaves
     * the rating as it was before the ball's age counted. Spinners don't care how old the ball is, so it's only applied
     * to seamers, and {@code style} only decides whether they reverse it.
     */
    static double ballAgeRating(BowlingStyle style, int ballAge) {
        double newBall = NEW_BALL_RATING * Math.clamp(1 - ballAge / (double) NEW_BALL_OVERS, 0, 1);
        double soft = SOFT_BALL_RATING * Math.clamp((ballAge - NEW_BALL_OVERS) / (double) SOFT_BALL_OVERS, 0, 1);
        if (style != BowlingStyle.FAST && style != BowlingStyle.FAST_MEDIUM) {
            return newBall - soft;
        }
        return newBall - soft + REVERSE_SWING_RATING
                * Math.clamp((ballAge - REVERSE_SWING_FROM) / (double) REVERSE_SWING_BUILDS_OVER, 0, 1);
    }
}
