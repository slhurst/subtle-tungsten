package org.merrihurst.subtletungsten.league.board;

import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Makes up managers' names. Surnames are put together from parts of place names, so they belong to nobody famous.
 */
final class ManagerNames {
    private static final List<String> FIRST = List.of("Alan", "Alice", "Arun", "Beth", "Colin", "Dafydd", "Donna",
            "Eleri", "Frank", "Gareth", "Hamza", "Helen", "Imogen", "Ivor", "Jean", "Kofi", "Lloyd", "Martin", "Meera",
            "Neil", "Olwen", "Owen", "Priya", "Ralph", "Rhian", "Samuel", "Tessa", "Victor", "Wendy", "Yusuf");
    private static final List<String> STARTS = List.of("Ash", "Black", "Brack", "Cold", "Elm", "Fair", "Fen", "Gold",
            "Hazel", "Holm", "Lang", "Marl", "Nether", "Oak", "Raven", "Red", "Stan", "Thorn", "Whin", "Wolf");
    private static final List<String> ENDS = List.of("by", "combe", "croft", "dale", "den", "field", "ford", "gate",
            "ham", "hurst", "mere", "stead", "thorpe", "wick", "worth");

    private ManagerNames() {
    }

    static String next(Set<String> taken, RandomGenerator random) {
        String name;
        do {
            name = pick(FIRST, random) + " " + pick(STARTS, random) + pick(ENDS, random);
        } while (taken.contains(name));
        return name;
    }

    private static String pick(List<String> from, RandomGenerator random) {
        return from.get(random.nextInt(from.size()));
    }
}
