package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;
import java.util.Objects;

/**
 * What a bowler knows when deciding where to bowl the next ball, and when bowling it. It holds only what they can see
 * or feel, so nothing hidden in the pitch can shape a plan. Anything more they come to see belongs here as a new
 * component, with a {@code with} method and a default in {@link #of} of there being none, so that code which doesn't
 * care about it is left alone.
 *
 * @param batter  the batter on strike, whose hand and known weaknesses the bowler aims at
 * @param phase   the phase of the innings
 * @param ballAge how many overs old the ball is
 * @param fatigue the bowling rating points the bowler is down on a fresh day at a ground that's neither side's: lost
 *                to tiredness, less what they gain from knowing the ground (negative when that's more)
 * @param weather the weather the ball is bowled in
 * @param rough   the rough at the end the ball is bowled towards
 * @param cracks  the open cracks at that end
 * @param patches the low patches and high spots at that end that have been found out about
 * @param field   the field the ball is bowled to, which the bowler bowls to
 * @param wideLines how strictly the umpires call wides in this format, which decides how wide a bowler dares aim
 * @param category  whose game it is, which says how quick the bowler is for it
 * @param aimedAt   where the bowler aimed the balls they've bowled to this batter in the over, oldest first, since
 *                  the other batter last faced: the balls that can set up the next (see {@link SetUps})
 * @param bouncersLeft the bouncers the bowler may still bowl in the over before the umpire calls one a no-ball (see
 *                  {@code Bouncer})
 * @param history   how often the bowler has got this batter out in matches before, as they remember it
 * @param variety   what decides whether the bowler bowls anything but their stock ball
 * @param breeze    the wind as the bowler feels it from their end
 */
public record BowlingSituation(Player bowler, Player batter, InningsPhase phase, int ballAge, double fatigue,
                               Weather weather, List<Footmarks.Rough> rough, List<PitchArea> cracks,
                               List<PitchArea> patches, FieldEffect field, WideLines wideLines,
                               Category category, List<PitchSpot> aimedAt, int bouncersLeft,
                               Dismissals history, Variety variety, Breeze breeze) {

    public BowlingSituation {
        Objects.requireNonNull(bowler, "bowler");
        Objects.requireNonNull(batter, "batter");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(wideLines, "wideLines");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(variety, "variety");
        Objects.requireNonNull(breeze, "breeze");
        rough = List.copyOf(rough);
        cracks = List.copyOf(cracks);
        patches = List.copyOf(patches);
        aimedAt = List.copyOf(aimedAt);
        if (bouncersLeft < 0) {
            throw new IllegalArgumentException("Bouncers left can't be negative: " + bouncersLeft);
        }
        if (ballAge < 0) {
            throw new IllegalArgumentException("Ball age can't be negative: " + ballAge);
        }
    }

    /**
     * A situation that calls for nothing special: no phase, a ball no longer new, a fresh bowler, neutral weather,
     * the standard field, a Test's wide lines, a men's match and the first ball the bowler has bowled the batter,
     * at the start of an over with a Test's bouncers to bowl, in no wind, from a bowler who sticks to
     * their stock ball.
     */
    public static BowlingSituation of(Player bowler, Player batter) {
        return new BowlingSituation(bowler, batter, InningsPhase.NONE, AttributeBasedBallCalculator.NEW_BALL_OVERS, 0,
                Weather.NEUTRAL, List.of(), List.of(), List.of(), FieldEffect.STANDARD, WideLines.TEST,
                Category.MEN, List.of(), MatchType.TEST.getBouncersPerOver(),
                Dismissals.NONE, Variety.NONE, Breeze.NONE);
    }

    public BowlingSituation withBreeze(Breeze breeze) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withVariety(Variety variety) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withHistory(Dismissals history) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withPhase(InningsPhase phase) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withBallAge(int ballAge) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withFatigue(double fatigue) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withWeather(Weather weather) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withRough(List<Footmarks.Rough> rough) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withCracks(List<PitchArea> cracks) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withPatches(List<PitchArea> patches) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withField(FieldEffect field) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withWideLines(WideLines wideLines) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withCategory(Category category) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withAimedAt(List<PitchSpot> aimedAt) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }

    public BowlingSituation withBouncersLeft(int bouncersLeft) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather, rough, cracks, patches,
                field, wideLines, category, aimedAt, bouncersLeft, history, variety, breeze);
    }
}
