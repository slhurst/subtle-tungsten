package org.merrihurst.subtletungsten.league.extension;

import java.util.HashMap;
import java.util.Map;

/**
 * The state of a career's {@link Extension}s, by key. An extension that has never been given a state reads as its
 * initial one, and one given its initial state again holds nothing, so that two careers alike in every extension are
 * equal however they came to be.
 *
 * @param states each extension's state, by its key, holding none that is its extension's initial state
 */
public record Extensions(Map<String, Object> states) {

    /**
     * Every extension as it starts.
     */
    public static final Extensions NONE = new Extensions(Map.of());

    public Extensions {
        states = states == null ? Map.of() : Map.copyOf(states);
    }

    /**
     * @return the extension's state, or its initial one if it has none
     * @throws ClassCastException if what's held under its key isn't its type, as when two extensions share a key
     */
    public <S> S get(Extension<S> extension) {
        Object state = states.get(extension.key());
        return state == null ? extension.initial() : extension.type().cast(state);
    }

    /**
     * @param state the new state, or {@code null} to give it its initial state back
     * @return these with the extension's state replaced
     */
    public <S> Extensions with(Extension<S> extension, S state) {
        Map<String, Object> changed = new HashMap<>(states);
        if (state == null || state.equals(extension.initial())) {
            changed.remove(extension.key());
        } else {
            changed.put(extension.key(), extension.type().cast(state));
        }
        return new Extensions(changed);
    }
}
