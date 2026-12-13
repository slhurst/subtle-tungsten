package org.merrihurst.subtletungsten.model.league;

/**
 * The pyramid's divisions, from the top. The two National League regions share a tier.
 * <p>
 * This is the one place a division is named. The constants' names are saved in careers, so a division is renamed by
 * changing its label here, never its constant. They no longer match: below the County Championship ({@link #ONE})
 * the divisions are numbered from one again, so {@link #TWO} is shown as Division One.
 */
public enum Division {
    ONE("County Championship", "County Championship", true, 1),
    TWO("League Division One", "Division One", false, 2),
    THREE("League Division Two", "Division Two", false, 3),
    FOUR("League Division Three", "Division Three", false, 4),
    NATIONAL_NORTH("National League North", "National North", false, 5),
    NATIONAL_SOUTH("National League South", "National South", false, 5);

    private final String label;
    private final String shortLabel;
    private final boolean takesArticle;
    private final int tier;

    Division(String label, String shortLabel, boolean takesArticle, int tier) {
        this.label = label;
        this.shortLabel = shortLabel;
        this.takesArticle = takesArticle;
        this.tier = tier;
    }

    /**
     * @return its name on its own, as a heading or in brackets, e.g. {@code County Championship}
     */
    public String label() {
        return label;
    }

    /**
     * @return its name where space is short, e.g. {@code Division One}
     */
    public String shortLabel() {
        return shortLabel;
    }

    /**
     * @return its name in the middle of a sentence, which for a championship needs "the", as in "promoted to the
     *         County Championship" against "promoted to League Division One"
     */
    public String inSentence() {
        return takesArticle ? "the " + label : label;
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
