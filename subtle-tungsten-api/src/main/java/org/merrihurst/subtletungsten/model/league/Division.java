package org.merrihurst.subtletungsten.model.league;

/**
 * The pyramid's divisions, from the top. The two National League regions share a tier.
 */
public enum Division {
    ONE("League Division One", 1),
    TWO("League Division Two", 2),
    THREE("League Division Three", 3),
    FOUR("League Division Four", 4),
    NATIONAL_NORTH("National League North", 5),
    NATIONAL_SOUTH("National League South", 5);

    private final String label;
    private final int tier;

    Division(String label, int tier) {
        this.label = label;
        this.tier = tier;
    }

    public String label() {
        return label;
    }

    public int tier() {
        return tier;
    }

    /**
     * @return whether its clubs give their players full-time contracts
     */
    public boolean professional() {
        return tier < 5;
    }
}
