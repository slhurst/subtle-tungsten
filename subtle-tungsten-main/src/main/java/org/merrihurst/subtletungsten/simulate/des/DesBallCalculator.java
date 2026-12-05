package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * Works out each ball by running it as a chain of events, from the bowler's run-up to the ball's result. It keeps the
 * ball being bowled in fields for the events to read, so it isn't thread-safe: each simulation uses its own.
 */
public class DesBallCalculator implements BallCalculator {

    /** Decides what happens when the batter meets the ball */
    private final BallCalculator outcomeCalculator;
    // The ball being bowled. Only set during calculateBall, the only time the events that read them run
    private Player currentBowler;
    private Player currentBatter;
    private BattingAggression currentAggression;
    private MatchType currentMatchType;
    private PitchAttributes currentPitch;
    private BatterState currentBatterState;
    private int currentBallAge;
    private double currentFatigue;
    private int currentKeeping;
    private Pressure currentPressure = Pressure.NONE;
    private Weather currentWeather = Weather.NEUTRAL;
    private InningsPhase currentPhase = InningsPhase.NONE;

    /**
     * Uses the attribute-based calculator for outcomes. Simulations build their own seeded calculators, so the Spring
     * profiles that pick the {@link BallCalculator} bean don't apply here; use the other constructor to choose.
     */
    public DesBallCalculator(int seed) {
        this(new AttributeBasedBallCalculator(seed));
    }

    public DesBallCalculator(BallCalculator outcomeCalculator) {
        this.outcomeCalculator = outcomeCalculator;
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                  PitchAttributes pitch, int ballsFaced) {
        // A ball of this age makes no difference to the attribute-based calculator, as when it's called this way
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced,
                AttributeBasedBallCalculator.NEW_BALL_OVERS, 0);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced, ballAge, fatigue,
                FieldingAttributes.AVERAGE_RATING);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue, int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, BatterState.faced(ballsFaced), ballAge,
                fatigue, keeping);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                Pressure.NONE);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, Weather.NEUTRAL);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure, Weather weather) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather, InningsPhase.NONE);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure, Weather weather, InningsPhase phase) {
        this.currentPhase = Objects.requireNonNull(phase);
        this.currentWeather = Objects.requireNonNull(weather);
        this.currentPressure = Objects.requireNonNull(pressure);
        this.currentKeeping = keeping;
        this.currentFatigue = fatigue;
        this.currentBowler = bowler;
        this.currentBatter = batter;
        this.currentAggression = Objects.requireNonNull(aggression);
        this.currentMatchType = matchType;
        this.currentPitch = Objects.requireNonNull(pitch);
        this.currentBatterState = Objects.requireNonNull(batterState);
        this.currentBallAge = ballAge;
        Event nextEvent = new BowlerStartsRunUpEvent(0, this);
        while (!(nextEvent instanceof BallResultEvent ballResultEvent)) {
            nextEvent = nextEvent.execute();
        }
        return ballResultEvent.getBallResult();
    }

    public Player getCurrentBowler() {
        return currentBowler;
    }

    public Player getCurrentBatter() {
        return currentBatter;
    }

    /**
     * @return how the batter facing the current ball has been told to play
     */
    public BattingAggression getCurrentAggression() {
        return currentAggression;
    }

    /**
     * @return the type of match the current ball is being bowled in
     */
    public MatchType getMatchType() {
        return currentMatchType;
    }

    /**
     * @return how the pitch is playing for the current ball
     */
    public PitchAttributes getPitch() {
        return currentPitch;
    }

    /**
     * @return where the innings of the batter facing the current ball has got to
     */
    public BatterState getBatterState() {
        return currentBatterState;
    }

    /**
     * @return how many overs old the ball being bowled is
     */
    public int getBallAge() {
        return currentBallAge;
    }

    /**
     * @return the bowling rating points the bowler of the current ball has lost to tiredness
     */
    public double getFatigue() {
        return currentFatigue;
    }

    /**
     * @return the keeping rating of the wicketkeeper standing up to the current ball
     */
    public int getKeeping() {
        return currentKeeping;
    }

    /**
     * @return the pressure the batting side is under for the current ball
     */
    public Pressure getPressure() {
        return currentPressure;
    }

    /**
     * @return the weather the current ball is bowled in
     */
    public Weather getWeather() {
        return currentWeather;
    }

    /**
     * @return the phase of the innings the current ball is bowled in
     */
    public InningsPhase getPhase() {
        return currentPhase;
    }

    public BallCalculator getOutcomeCalculator() {
        return outcomeCalculator;
    }
}
