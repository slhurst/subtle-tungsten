package org.merrihurst.subtletungsten.model.scorekeeping;

import java.util.List;
import java.util.Objects;

/**
 * The new-ball calls a side has made for itself in an innings, as the user's side does: the computer's are worked out
 * again from the overs by the engine's rule, so nothing of theirs is kept. The user's side keeps the old ball until
 * the user takes a new one, so only the overs it took one after need keeping.
 *
 * @param takenAfter the overs of the innings, counting from 1, after which the side took a new ball, in order
 * @param through    how many of the innings' overs the side made its own calls for: after these, the engine's rule
 *                   decides, as it does in a copy of the innings that the computer plays on (see
 *                   {@link Innings#copyAt})
 */
public record NewBallCalls(List<Integer> takenAfter, int through) {
    public NewBallCalls {
        takenAfter = List.copyOf(Objects.requireNonNull(takenAfter, "takenAfter"));
        for (int i = 0; i < takenAfter.size(); i++) {
            if (takenAfter.get(i) < 1 || (i > 0 && takenAfter.get(i) <= takenAfter.get(i - 1))) {
                throw new IllegalArgumentException("A new ball is taken after an over, once each: " + takenAfter);
            }
        }
        if (through < 0) {
            throw new IllegalArgumentException("Calls can't be made for fewer than no overs: " + through);
        }
    }

    /**
     * @param over the over of the innings, counting from 1, which must be one of those the calls are for
     * @return whether the side took a new ball after it
     */
    public boolean takenAfter(int over) {
        return takenAfter.contains(over);
    }
}
