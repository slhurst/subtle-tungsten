package org.merrihurst.subtletungsten.league.world;

/**
 * Where a generated player comes from. Only England and Wales are home: everyone else counts towards the limit of
 * overseas players.
 */
public enum Nationality {
    ENGLISH("English", false, 0),
    WELSH("Welsh", false, 0),
    AUSTRALIAN("Australian", true, 22),
    SOUTH_AFRICAN("South African", true, 18),
    NEW_ZEALANDER("New Zealander", true, 10),
    WEST_INDIAN("West Indian", true, 12),
    INDIAN("Indian", true, 8),
    PAKISTANI("Pakistani", true, 10),
    SRI_LANKAN("Sri Lankan", true, 6),
    BANGLADESHI("Bangladeshi", true, 3),
    ZIMBABWEAN("Zimbabwean", true, 3),
    AFGHAN("Afghan", true, 3),
    IRISH("Irish", true, 3),
    SCOTTISH("Scottish", true, 2);

    private final String label;
    private final boolean overseas;
    private final int weight;

    Nationality(String label, boolean overseas, int weight) {
        this.label = label;
        this.overseas = overseas;
        this.weight = weight;
    }

    /**
     * @return the nationality of a home-grown player
     */
    static Nationality home(boolean welsh) {
        return welsh ? WELSH : ENGLISH;
    }

    /**
     * @return the name used in {@code LeaguePlayer.nationality}
     */
    public String label() {
        return label;
    }

    public boolean overseas() {
        return overseas;
    }

    /**
     * @return how often an overseas player is of this nationality, relative to the others; 0 for a home one
     */
    int weight() {
        return weight;
    }
}
