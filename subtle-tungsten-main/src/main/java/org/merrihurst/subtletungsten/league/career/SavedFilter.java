package org.merrihurst.subtletungsten.league.career;

/**
 * A search of the transfer market that the user has named, to run again.
 */
public record SavedFilter(String name, UserMarket.Search search) {

    /**
     * The longest name a filter can have.
     */
    public static final int LONGEST_NAME = 40;
}
