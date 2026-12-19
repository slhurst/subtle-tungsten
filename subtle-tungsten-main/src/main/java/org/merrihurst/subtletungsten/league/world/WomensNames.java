package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Names for women players outside a career, from the players' lists and kept off the same list of famous cricketers.
 */
public final class WomensNames {

    private WomensNames() {
    }

    // The lists are read once, the first time a name is wanted
    private static final class Lists {
        static final Names NAMES = Names.load();
    }

    /**
     * @param taken the names already in use, which the new one is added to
     */
    public static String next(Nationality nationality, Set<String> taken, RandomGenerator random) {
        Region region = random.nextBoolean() ? Region.NORTH : Region.SOUTH;
        return Lists.NAMES.next(nationality, region, Category.WOMEN, taken, random);
    }
}
