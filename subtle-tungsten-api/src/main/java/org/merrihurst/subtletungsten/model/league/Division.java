package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.Category;

import java.util.Objects;

/**
 * A division of a sport's pyramid ({@link Pyramid}): data, as a match format is, so that a sport lists its own and the
 * career names none. Cricket's are {@code league.cricket.CountyPyramid}'s.
 * <p>
 * A division is known by its {@link #name()}, which is saved in careers, so a division is renamed by changing its
 * label, never its name. Two divisions are equal when their names are, and they sort by {@link #rank()}, their place in
 * the pyramid's listing, which is the order every table of divisions is shown and played in. The two agree within a
 * pyramid, which refuses two divisions of one name or rank, so a sorted map of divisions holds one pyramid's alone.
 * <p>
 * A division's {@link #level()} is what the career's tables of money and standards go by: its own tier in a men's
 * division, and in a women's one the tier of the men's division it stands with ({@link #standing()}). In this world the
 * women's game is the men's equal in money ({@code docs/womens-cricket.md}).
 *
 * @param name         what it's saved as, e.g. {@code ONE}
 * @param label        its name on its own, as a heading or in brackets, e.g. {@code County Championship}
 * @param shortLabel   its name where space is short, e.g. {@code Division One}
 * @param takesArticle whether its name needs "the" in a sentence
 * @param tier         how far down its own pyramid it is, from 1 at the top
 * @param category     whose pyramid it's in
 * @param standing     the men's division whose money, wages and standard of player it has, or {@code null} for a men's
 *                     division, which stands for itself
 * @param above        the division its champions go up to, or {@code null} at the top
 * @param rank         its place in its pyramid's listing, from 0
 */
public record Division(String name, String label, String shortLabel, boolean takesArticle, int tier, Category category,
                       Division standing, Division above, int rank) implements Comparable<Division> {

    /**
     * The level of a pyramid's semi-professional regional leagues, at which no club gives its players full-time
     * contracts. Every sport's divisions are measured on the same levels, so that the career's tables of money and
     * standards serve each; a sport with fewer tiers leaves some unused.
     */
    public static final int REGIONAL_LEVEL = 5;

    public Division {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(category, "category");
        if (tier < 1) {
            throw new IllegalArgumentException(name + "'s tier must be 1 or more");
        }
        // Every rule over divisions answers for a women's one with its standing's answer, so a standing must be a
        // men's division, or that answer would never come
        if (standing != null && standing.standing != null) {
            throw new IllegalArgumentException(name + " must stand with a men's division");
        }
        if (above != null && (above.category != category || above.tier >= tier)) {
            throw new IllegalArgumentException(name + " must go up to a higher division of its own pyramid");
        }
    }

    /**
     * @return the men's division whose money, wages and standard of player it has: itself for a men's division. The
     * women's pyramid is smaller, so its regional leagues stand with the men's National League, as semi-professional
     */
    @Override
    public Division standing() {
        return standing == null ? this : standing;
    }

    /**
     * @return the level its money and standards go by, from 1 at the top: its standing's tier
     */
    public int level() {
        return standing().tier;
    }

    /**
     * @return whether it's at the top of its pyramid, with nowhere to go up to
     */
    public boolean top() {
        return above == null;
    }

    /**
     * @return the division its clubs aim at: the one above, or itself at the top
     */
    public Division aimedAt() {
        return above == null ? this : above;
    }

    /**
     * @return its name in the middle of a sentence, which for a championship needs "the", as in "promoted to the
     *         County Championship" against "promoted to League Division One"
     */
    public String inSentence() {
        return takesArticle ? "the " + label : label;
    }

    /**
     * @return whether its clubs give their players full-time contracts
     */
    public boolean professional() {
        return level() < REGIONAL_LEVEL;
    }

    @Override
    public int compareTo(Division other) {
        return Integer.compare(rank, other.rank);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Division division && name.equals(division.name);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    /**
     * @return its name, as an enum's was, which pages, links and saved keys go by
     */
    @Override
    public String toString() {
        return name;
    }
}
