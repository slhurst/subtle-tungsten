package org.merrihurst.subtletungsten.model.players;

import java.util.function.BiFunction;

/**
 * Builds teams for tests from {@link Players}.
 */
public final class Teams {

    private Teams() {
    }

    /**
     * @param name   the team's name
     * @param id     the team's id, by which teams are equal
     * @param prefix what each player's name starts with, followed directly by their place in the order, from 1
     * @param like   given each player's place and builder, changes the builder before it's built
     * @return eleven players in batting order. The first of them able to keep wicket does, if any can
     */
    public static Team numbered(String name, long id, String prefix, BiFunction<Integer, Players.Builder, Players.Builder> like) {
        return new Team(Players.numbered(prefix, 11, like), name, id);
    }

    /**
     * @return eleven players with every default, named by {@code prefix} and their place in the order, from 1, and
     * nobody keeping wicket
     */
    public static Team numbered(String name, long id, String prefix) {
        return numbered(name, id, prefix, (_, b) -> b);
    }
}
