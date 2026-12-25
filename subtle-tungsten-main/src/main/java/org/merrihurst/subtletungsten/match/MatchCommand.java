package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.BattingAggression;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Something the user asks of the innings in progress, carried out by {@link MatchService#handle}. A new kind of
 * request is a new record here and a case in {@code MatchService}, which keeps the locking, the check that the page is
 * up to date and the saving in one place for all of them.
 */
public sealed interface MatchCommand {

    /**
     * Says where the innings has got to, without changing it. Unlike a {@link PlayOn}, it needs no position, as it's
     * how a page that has lost track catches up.
     */
    record State() implements MatchCommand {
    }

    /**
     * A request that plays on or changes the innings, so is only carried out if the page that sent it is up to date,
     * and is saved if it was.
     */
    sealed interface PlayOn extends MatchCommand {
    }

    /**
     * Bowls the next over, with the bowler the user has chosen for their side. The opposition's batters play it as the
     * situation suggests, judged afresh each over.
     */
    record Bowl(String bowlerName) implements PlayOn {
    }

    /**
     * Bowls the next over at the user's side, with the bowler chosen for the opposition. It stops when a wicket falls,
     * so the user can choose who goes in next.
     */
    record NextOver() implements PlayOn {
    }

    /**
     * Sends in the user's choice of batter after a wicket, then bowls the rest of the over.
     *
     * @param aggression how the new batter should play, or {@code null} to leave it as it was
     */
    record NextBatter(String batterName, BattingAggression aggression) implements PlayOn {
    }

    /**
     * Brings on the user's choice of reserve for their batter just concussed, then goes on: the next batter is sent in,
     * if the user needn't choose them, and the rest of the over bowled.
     *
     * @param playerName {@code null} if the page didn't say
     */
    record Replace(String playerName) implements PlayOn {
    }

    /**
     * Reviews or accepts the decision play is waiting on, then bowls the rest of the over. Play only ever waits for
     * the user's side, as the computer's captain decides for the other as the balls are bowled.
     *
     * @param review {@code null} if the page didn't say
     */
    record Review(Boolean review) implements PlayOn {
    }

    /**
     * Lets the computer's captain make the decision play is waiting on for the user's side, the next batter, a
     * concussed batter's replacement or whether to review, then bowls the rest of the over, exactly as if the user had chosen the same. It's for playing on
     * without stopping for every decision. Only that decision is the computer's: the user is asked for the next one.
     */
    record CaptainDecides() implements PlayOn {
    }

    /**
     * Tells one of the user's batters at the crease how to play, from the next ball on.
     */
    record SetAggression(String batterName, BattingAggression aggression) implements PlayOn {
    }

    /**
     * Declares the user's innings closed.
     */
    record Declare() implements PlayOn {
    }

    /**
     * Takes a new ball for the user's side, which is bowling, from the next over. It may be taken at any over once one
     * is due, as the Laws allow.
     */
    record TakeNewBall() implements PlayOn {
    }

    /**
     * Has the pitch rolled before the user's side, which is batting, starts its innings or a day's play. It may be
     * changed until the next over is bowled.
     *
     * @param roller {@code null} if the page didn't say
     */
    record UseRoller(Roller roller) implements PlayOn {
    }

    /**
     * A change to the field of the user's side, which is bowling.
     */
    sealed interface OnTheField extends PlayOn {

        /**
         * @return who is to bowl the next over, as fields can differ with the bowler; ignored during an over, whose
         * bowler is already known
         */
        String bowlerName();
    }

    /**
     * Sets the field to a preset, from the next ball on.
     */
    record SetField(FieldPreset preset, String bowlerName) implements OnTheField {
    }

    /**
     * Sets the field to one the user has placed themselves, from the next ball on.
     *
     * @param adjustedFrom the preset they started from, or {@code null} if none
     */
    record SetCustomField(List<Position> positions, FieldPreset adjustedFrom, String bowlerName)
            implements OnTheField {

        public SetCustomField {
            // Not List.copyOf, which refuses nulls: a field with a missing fielder is refused with a reason instead
            positions = positions == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(positions));
        }
    }

    /**
     * Keeps the field a bowler has now, to be set again whenever they bowl, or stops keeping it. While one is kept,
     * changing the bowler's field changes what's kept.
     */
    record KeepField(String bowlerName, boolean keep) implements OnTheField {
    }
}
