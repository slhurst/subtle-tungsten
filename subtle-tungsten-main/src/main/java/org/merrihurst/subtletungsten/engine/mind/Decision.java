package org.merrihurst.subtletungsten.engine.mind;

import java.util.Objects;

/**
 * A captain's answer to a decision that play may have to wait for. The computer's captain always makes it there and
 * then; the user's says to ask the user, which the engine turns into an over that stops, as
 * {@code OverOutcome.NeedsBatter} or {@code OverOutcome.NeedsReview}, until they answer.
 *
 * @param <T> what is being decided
 */
public sealed interface Decision<T> {

    /**
     * @return the captain's choice
     */
    static <T> Decision<T> made(T choice) {
        return new Made<>(choice);
    }

    /**
     * @return that the user must be asked
     */
    static <T> Decision<T> askUser() {
        return new AskUser<>();
    }

    /**
     * The captain has decided.
     */
    record Made<T>(T choice) implements Decision<T> {
        public Made {
            Objects.requireNonNull(choice, "choice");
        }
    }

    /**
     * Play must stop until the user decides.
     */
    record AskUser<T>() implements Decision<T> {
    }
}
