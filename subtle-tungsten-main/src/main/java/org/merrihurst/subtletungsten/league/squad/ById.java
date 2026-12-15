package org.merrihurst.subtletungsten.league.squad;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Copies of maps keyed by player id, which a career keeps for every player and copies after every fixture.
 * <p>
 * {@link Map#copyOf} isn't used for them: its maps probe linearly from the key's hash, and an {@code Integer}'s hash is
 * itself, so the men's ids from 1 and the women's from 5,000,000 are two long runs of neighbouring slots. Whenever the
 * table's size happens to fold one run onto the other, every lookup walks the length of both, and a week of fixtures
 * took four times as long. A {@link HashMap} spreads the hash, and is as quick whatever the ids.
 */
public final class ById {

    private ById() {
    }

    /**
     * @return an unmodifiable copy of the map
     */
    public static <V> Map<Integer, V> copyOf(Map<Integer, V> map) {
        return Collections.unmodifiableMap(new HashMap<>(map));
    }
}
