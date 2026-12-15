package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.Category;

import java.util.Arrays;
import java.util.List;

/**
 * The pyramids' divisions, the men's and then the women's, each from the top. The two regions at the bottom of each
 * share a tier.
 * <p>
 * This is the one place a division is named. The constants' names are saved in careers, so a division is renamed by
 * changing its label here, never its constant. They no longer match: below the County Championship ({@link #ONE})
 * the divisions are numbered from one again, so {@link #TWO} is shown as Division One.
 * <p>
 * A women's division is worth what the men's division of the same standing is ({@link #standing()}): in this world
 * the women's game is the men's equal in money ({@code docs/womens-cricket.md}).
 */
public enum Division {
    ONE("County Championship", "County Championship", true, 1, Category.MEN, null),
    TWO("League Division One", "Division One", false, 2, Category.MEN, null),
    THREE("League Division Two", "Division Two", false, 3, Category.MEN, null),
    FOUR("League Division Three", "Division Three", false, 4, Category.MEN, null),
    NATIONAL_NORTH("National League North", "National North", false, 5, Category.MEN, null),
    NATIONAL_SOUTH("National League South", "National South", false, 5, Category.MEN, null),
    WOMEN_PREMIER("Women's Premier Division", "Women's Premier", true, 1, Category.WOMEN, ONE),
    WOMEN_CHAMPIONSHIP("Women's Championship", "Women's Championship", true, 2, Category.WOMEN, TWO),
    WOMEN_NORTH("Women's National League North", "Women's North", false, 3, Category.WOMEN, NATIONAL_NORTH),
    WOMEN_SOUTH("Women's National League South", "Women's South", false, 3, Category.WOMEN, NATIONAL_SOUTH);

    private final String label;
    private final String shortLabel;
    private final boolean takesArticle;
    private final int tier;
    private final Category category;
    private final Division standing;

    Division(String label, String shortLabel, boolean takesArticle, int tier, Category category, Division standing) {
        this.label = label;
        this.shortLabel = shortLabel;
        this.takesArticle = takesArticle;
        this.tier = tier;
        this.category = category;
        // Every switch over divisions answers for a women's one with its standing's answer, so a standing must be a
        // men's division, or that answer would never come
        if (standing != null && standing.standing != null) {
            throw new IllegalArgumentException(name() + " must stand with a men's division");
        }
        this.standing = standing;
    }

    /**
     * @return the category's divisions, from the top
     */
    public static List<Division> of(Category category) {
        return Arrays.stream(values()).filter(division -> division.category == category).toList();
    }

    /**
     * @return whose pyramid it's in
     */
    public Category category() {
        return category;
    }

    /**
     * @return the men's division whose money, wages and standard of player it has: itself for a men's division. The
     * women's pyramid is smaller, so its regional leagues stand with the men's National League, as semi-professional
     */
    public Division standing() {
        return standing == null ? this : standing;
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

    /**
     * @return how far down its own pyramid it is, from 1 at the top
     */
    public int tier() {
        return tier;
    }

    /**
     * @return whether its clubs give their players full-time contracts
     */
    public boolean professional() {
        return standing().tier < 5;
    }
}
