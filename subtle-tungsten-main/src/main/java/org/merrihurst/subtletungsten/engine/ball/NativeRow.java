package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.List;

/**
 * A row of numbers for the Rust port, which reads them in the order they're put, so whatever is put here in a new order
 * is read in it by {@code ffi.rs} too.
 */
public final class NativeRow {

    /**
     * The dismissals and extras in the port's order.
     */
    static final List<WicketType> WICKETS = List.of(WicketType.BOWLED, WicketType.CAUGHT, WicketType.LBW,
            WicketType.RUN_OUT, WicketType.STUMPED, WicketType.RETIRED_OUT, WicketType.HIT_THE_BALL_TWICE,
            WicketType.HIT_WICKET, WicketType.OBSTRUCTING_THE_FIELD, WicketType.TIMED_OUT);
    static final List<Extra> EXTRAS = List.of(Extra.WIDE, Extra.NO_BALL, Extra.BYE, Extra.LEG_BYE);

    private final MemorySegment fields;
    private int next;

    public NativeRow(MemorySegment fields) {
        this.fields = fields;
    }

    /**
     * @return how many numbers have been put
     */
    public int size() {
        return next;
    }

    /**
     * @return a copy of the numbers put, for a row given more room than it needed
     */
    public double[] written() {
        return fields.asSlice(0, next * ValueLayout.JAVA_DOUBLE.byteSize()).toArray(ValueLayout.JAVA_DOUBLE);
    }

    public void put(double value) {
        fields.setAtIndex(ValueLayout.JAVA_DOUBLE, next++, value);
    }

    public void put(boolean flag) {
        put(flag ? 1 : 0);
    }

    public void put(Category category) {
        put(switch (category) {
            case MEN -> 0;
            case WOMEN -> 1;
        });
    }

    public void put(BattingAttributes batting) {
        put(batting.overallRating());
        put(batting.seamAbility());
        put(batting.spinAbility());
        put(batting.aggressiveAbility());
        put(batting.defensiveAbility());
        put(batting.hand() == BattingHand.LEFT);
        put(batting.runningAbility());
        put(batting.powerAbility());
        put(batting.shortBallAbility());
        put(batting.composure());
    }

    public void put(BowlingAttributes bowling) {
        put(bowling.overallRating());
        put(switch (bowling.arm()) {
            case RIGHT -> 0;
            case LEFT -> 1;
        });
        put(switch (bowling.style()) {
            case FAST -> 0;
            case FAST_MEDIUM -> 1;
            case MEDIUM_FAST -> 2;
            case MEDIUM -> 3;
            case FINGER_SPIN -> 4;
            case WRIST_SPIN -> 5;
        });
        put(bowling.speedInMph());
        put(bowling.accuracy());
        put(bowling.movement());
        put(bowling.stamina());
        put(bowling.death());
        put(bowling.swing());
        put(bowling.seam());
        put(bowling.bounce());
        put(bowling.flight());
        put(bowling.composure());
    }

    public void put(PitchAttributes pitch) {
        put(pitch.seamMovement());
        put(pitch.unevenBounce());
        put(pitch.spin());
    }

    /**
     * What a ground makes of boundaries, sixes and catches in the deep, whichever way a ball is hit.
     */
    public void put(MatchGround ground, Category category) {
        GroundOdds odds = GroundOdds.at(ground.boundary().meanM(), GroundEffect.of(ground).judgedAs(category).referenceM());
        put(odds.boundaryFactor());
        put(odds.sixFactor());
        put(odds.deepCatchFactor());
    }

    /**
     * @return the dismissal's place in the port's order, counting from 1, or 0 for none
     */
    public static int place(WicketType wicket) {
        return wicket == null ? 0 : WICKETS.indexOf(wicket) + 1;
    }

    /**
     * @return the extra's place in the port's order, counting from 1, or 0 for none
     */
    public static int place(Extra extra) {
        return extra == null ? 0 : EXTRAS.indexOf(extra) + 1;
    }
}
