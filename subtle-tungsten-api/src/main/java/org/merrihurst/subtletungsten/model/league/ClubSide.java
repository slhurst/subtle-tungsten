package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.Category;

import java.util.Objects;

/**
 * One of a club's sides, as the static data has it ({@code docs/womens-cricket.md}).
 *
 * @param founded          the year the side first played
 * @param startingDivision where the side plays in a career with no pre-history to say otherwise, or {@code null} for a
 *                         women's side that starts outside the pyramid
 */
public record ClubSide(int clubId, Category category, int founded, Division startingDivision) {

    public ClubSide {
        Objects.requireNonNull(category, "category");
        if (startingDivision != null && startingDivision.category() != category) {
            throw new IllegalArgumentException("A " + category + " side can't start in " + startingDivision.label());
        }
    }
}
