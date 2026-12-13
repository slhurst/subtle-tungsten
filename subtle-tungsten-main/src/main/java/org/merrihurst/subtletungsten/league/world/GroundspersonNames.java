package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Region;

import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Names for head groundspeople, from the players' lists and kept off the same list of famous cricketers.
 */
public final class GroundspersonNames {

    /** How often a groundsperson is Welsh; the rest are English. */
    private static final double WELSH = 0.1;

    private GroundspersonNames() {
    }

    // The lists are read once, the first time a name is wanted
    private static final class Lists {
        static final Names NAMES = Names.load();
    }

    /**
     * @param taken the names already in use, which the new one is added to
     */
    public static String next(Set<String> taken, RandomGenerator random) {
        Nationality nationality = random.nextDouble() < WELSH ? Nationality.WELSH : Nationality.ENGLISH;
        Region region = random.nextBoolean() ? Region.NORTH : Region.SOUTH;
        return Lists.NAMES.next(nationality, region, taken, random);
    }
}
