package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * Everything a {@link BallCalculator} is told about one ball. Keeping it in one record means a new influence on the
 * ball is a new component here, rather than another overload of {@link BallCalculator#calculateBall} that every
 * calculator has to pass on. Calculators that don't model an influence ignore its component.
 *
 * @param aggression  how the batter has been told to play
 * @param pitch       how the pitch is playing
 * @param batterState where the batter's innings has got to: how set, tired and nervous they are
 * @param ballAge     how many overs old the ball is (see {@link MatchType#ballAge})
 * @param fatigue     the bowling rating points the bowler is down on a fresh day at a ground that's neither side's:
 *                    lost to tiredness, less what they gain from knowing the ground (negative when that's more; see
 *                    {@code PlayerMind.bowlingRatingLost})
 * @param keeping     the wicketkeeper's keeping rating (see {@link FieldingAttributes#keeping()}), or
 *                    {@link FieldingAttributes#AVERAGE_RATING} if there isn't one
 * @param pressure    the dot balls in a row and the length of the partnership up to this ball, and the batter's
 *                    nerves
 * @param weather     the weather the ball is bowled in
 * @param phase       the phase of the innings the ball is bowled in, which sets the fielding
 *                    restrictions (see {@link InningsPhase#of})
 * @param nonStriker  the batter at the other end, whose running counts as much as the striker's, or {@code null} if
 *                    only the striker's is to count
 * @param landing     where the ball landed and how the pitch plays there. Only the attribute-based calculator uses it
 * @param field       the field the ball is bowled to. The attribute-based calculator judges it by where the ball
 *                    landed, and the others against the usual spread of shots
 * @param towards     the zone the batter will hit the ball into if they hit it cleanly, or {@code null} if where shots
 *                    go isn't modelled. Edges go where they go, whatever it is. Only the attribute-based calculator
 *                    uses it, to judge the field on the fielders in that zone rather than on all of them
 * @param ground      the ground the ball is played at, whose boundary changes how many shots reach it or clear it and
 *                    how many are caught in the deep (see {@link GroundOdds})
 * @param reading     what the batter makes of the field (see {@code FieldReader}): how they play it within what
 *                    they've been told. {@link FieldReading#NONE} changes nothing
 * @param category    whose game the match is. Nothing reads it yet: every ball is bowled as a men's ball
 * @param arm         how much stronger the fielding side's arms are than its speed: the mean, over its fielders
 *                    other than the keeper and the bowler, of each one's throwing less their speed (see
 *                    {@link FieldingAttributes#throwing()}). 0 for a side whose throwing all equals its speed, which
 *                    changes nothing. It's the side's as a whole, not the arm of whoever fields the ball, as who
 *                    that is isn't known until the ball has been played. Only the attribute-based calculator uses it
 * @param farming     how the batter runs to keep the strike from a tailender (see {@link Farming}).
 *                    {@link Farming#NONE} changes nothing. Only the attribute-based calculator uses it
 * @param freeHit     whether it's a free hit, the ball after a no-ball in limited-overs cricket (see
 *                    {@code FreeHit}): the batter can only be run out off it, so swings freely. Only the
 *                    attribute-based calculator models how they swing; {@code OverCalculator} sees that nobody is
 *                    out any other way, whichever calculator bowls it
 * @param setUp       the ball the bowler's earlier ones set this one up as, if any, and how likely the batter is
 *                    to read it (see {@link SetUp}). {@link SetUp#NONE} changes nothing. Only the attribute-based
 *                    calculator uses it
 * @param bouncersBowled the bouncers already bowled in the over (see {@link Bouncer}). Once they reach the format's
 *                    allowance, the umpire calls another a no-ball. Only the attribute-based calculator uses it, as
 *                    only a ball that lands can be a bouncer
 * @param confidence  how sure of themselves the batter and the bowler are from the matches before this one (see
 *                    {@link Confidence}). {@link Confidence#NONE} changes nothing. Only the attribute-based calculator
 *                    uses it
 * @param leadership  the rating points the batter and the bowler play above themselves under their captains (see
 *                    {@link Leadership}). {@link Leadership#NONE} changes nothing. Only the attribute-based calculator
 *                    uses it
 * @param wear        what the ball's wear does beyond its help to the seamers, which goes by {@code ballAge} (see
 *                    {@link BallWear}). {@link BallWear#NEUTRAL} changes nothing. Only the attribute-based calculator
 *                    uses it
 * @param roleFit     the rating points the batter plays above themselves for batting where they like to in the order,
 *                    or below if negative (see {@code BattingPreference}). 0, as for every batter outside a career,
 *                    changes nothing. Only the attribute-based calculator uses it
 * @param shot        the shot the batter means to play (see {@link UnorthodoxOdds}). {@link ShotKind#ORTHODOX} changes
 *                    nothing. Only the attribute-based calculator uses it
 */
public record Delivery(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                       PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue, int keeping,
                       Pressure pressure, Weather weather, InningsPhase phase, Player nonStriker,
                       Landing landing, FieldEffect field, Zone towards, GroundEffect ground, FieldReading reading,
                       Category category, double arm, Farming farming, boolean freeHit,
                       KeeperStance keeperStance, SetUp setUp, int bouncersBowled,
                       Confidence confidence, Leadership leadership, BallWear wear, double roleFit, ShotKind shot) {

    /**
     * How much worse a keeper standing up to a pace bowler is at stopping byes (see {@link #keepingForByes}).
     */
    static final int STANDING_UP_BYES = 15;

    public Delivery {
        Objects.requireNonNull(bowler, "bowler");
        Objects.requireNonNull(batter, "batter");
        Objects.requireNonNull(matchType, "matchType");
        Objects.requireNonNull(aggression, "aggression");
        Objects.requireNonNull(pitch, "pitch");
        Objects.requireNonNull(batterState, "batterState");
        Objects.requireNonNull(pressure, "pressure");
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(landing, "landing");
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(reading, "reading");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(farming, "farming");
        Objects.requireNonNull(keeperStance, "keeperStance");
        Objects.requireNonNull(setUp, "setUp");
        Objects.requireNonNull(confidence, "confidence");
        Objects.requireNonNull(leadership, "leadership");
        Objects.requireNonNull(wear, "wear");
        Objects.requireNonNull(shot, "shot");
        if (!Double.isFinite(roleFit)) {
            throw new IllegalArgumentException("A batter's fit for their place must be a finite number of points");
        }
        if (bouncersBowled < 0) {
            throw new IllegalArgumentException("Bouncers bowled can't be negative: " + bouncersBowled);
        }
    }

    /**
     * A ball in which nothing but the players and the format makes a difference to the attribute-based calculator: a
     * new batter playing normally on a {@link PitchAttributes#MIDWAY} pitch, a fresh bowler with a ball
     * {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs old, an average keeper, no pressure,
     * {@link Weather#NEUTRAL} weather, no {@link InningsPhase phase}, no non-striker to count, a
     * {@link Landing#NEUTRAL neutral} landing, the {@link FieldEffect#STANDARD standard} field, no modelled
     * direction for the shot, the {@link GroundEffect#NEUTRAL reference} ground, nothing read into the field, a
     * {@link Category#MEN men's} match, a side whose arms are as their speed, no farming of the strike, no free
     * hit, the keeper where they usually stand, nothing set up, no bouncers yet in the over, no confidence either
     * way, no captains, a ball whose wear does nothing more, nothing for where the batter bats and an orthodox
     * shot. The {@code with} methods change one thing from there. Unlike {@code OverCalculator.Conditions.of}, which
     * is the start of an innings and so has a new ball, the ball here is the age at which its age makes no difference,
     * so that only what a test changes counts.
     */
    public static Delivery of(Player bowler, Player batter, MatchType matchType) {
        return new Delivery(bowler, batter, matchType, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                BatterState.NEW, AttributeBasedBallCalculator.NEW_BALL_OVERS, 0, FieldingAttributes.AVERAGE_RATING,
                Pressure.NONE, Weather.NEUTRAL, InningsPhase.NONE, null, Landing.NEUTRAL,
                FieldEffect.STANDARD, null, GroundEffect.NEUTRAL, FieldReading.NONE, Category.MEN, 0, Farming.NONE,
                false, KeeperStance.USUAL, SetUp.NONE, 0, Confidence.NONE, Leadership.NONE, BallWear.NEUTRAL,
                0, ShotKind.ORTHODOX);
    }

    public Delivery withAggression(BattingAggression aggression) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withPitch(PitchAttributes pitch) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withBatterState(BatterState batterState) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    /**
     * For a batter who has faced {@code ballsFaced} balls with no break and no runs (see {@link BatterState#faced}).
     */
    public Delivery withBallsFaced(int ballsFaced) {
        return withBatterState(BatterState.faced(ballsFaced));
    }

    public Delivery withBallAge(int ballAge) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withFatigue(double fatigue) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withKeeping(int keeping) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withPressure(Pressure pressure) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withWeather(Weather weather) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withPhase(InningsPhase phase) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withNonStriker(Player nonStriker) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withLanding(Landing landing) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    /**
     * As {@link #withLanding(Landing)} and {@link #withTowards}, in one go, as every landed ball is given both.
     */
    public Delivery withLanding(Landing landing, Zone towards) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withField(FieldEffect field) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withTowards(Zone towards) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withGround(GroundEffect ground) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withReading(FieldReading reading) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withCategory(Category category) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withArm(double arm) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withFarming(Farming farming) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withFreeHit(boolean freeHit) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withKeeperStance(KeeperStance keeperStance) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withSetUp(SetUp setUp) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    /**
     * @return the keeping rating that decides how many byes get through: the keeper's own, or for one standing up to a
     * pace bowler, one {@value #STANDING_UP_BYES} points worse, as the ball comes through faster than they can always
     * gather it. That's half as many byes again for an average keeper
     */
    public int keepingForByes() {
        return keeperStance == KeeperStance.UP && !bowler.bowlingAttributes().style().isSpin()
                ? keeping - STANDING_UP_BYES : keeping;
    }

    public Delivery withBouncersBowled(int bouncersBowled) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withConfidence(Confidence confidence) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withLeadership(Leadership leadership) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withWear(BallWear wear) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withRoleFit(double roleFit) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }

    public Delivery withShot(ShotKind shot) {
        return new Delivery(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, phase, nonStriker, landing, field, towards, ground, reading, category, arm, farming,
                freeHit, keeperStance, setUp, bouncersBowled, confidence, leadership, wear, roleFit, shot);
    }
}
