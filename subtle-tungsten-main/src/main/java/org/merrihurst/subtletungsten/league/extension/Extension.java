package org.merrihurst.subtletungsten.league.extension;

import java.util.Objects;

/**
 * A feature only one sport has, as cricket's groundspeople or a racing team's car development, named by the slot its
 * state takes on a career ({@link Extensions}). The rest of a feature is the sport's to wire in: the weekly and
 * pre-season steps that move its state on, what the user decides of it, the money it posts and how it bears on an
 * event all read and write the slot, so the career's own aggregate never names the feature.
 *
 * @param key     the slot's name in a save, which must never change while saves of that name are read
 * @param type    what the state is, which a save is read back as
 * @param initial the state of a career that has never had any, as a new one hasn't
 * @param <S>     the state, immutable like the rest of the career, and equal to another with the same values, as a
 *                record is, since a slot given its initial state back holds nothing
 */
public record Extension<S>(String key, Class<S> type, S initial) {

    public Extension {
        Objects.requireNonNull(key);
        Objects.requireNonNull(type);
        if (!type.isInstance(initial)) {
            throw new IllegalArgumentException("The initial state of " + key + " isn't a " + type.getSimpleName());
        }
    }
}
