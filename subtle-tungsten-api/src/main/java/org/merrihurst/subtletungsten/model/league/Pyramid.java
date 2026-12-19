package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.Category;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A sport's divisions, each category's from the top: what the career plays a season in. It's data, so cricket's
 * county pyramid is one value ({@code league.cricket.CountyPyramid}) and a motorsport's ladder of series would be
 * another, each series a division of one tier whose champions (drivers, not teams) go up to the series above.
 */
public final class Pyramid {

    private final List<Division> divisions;
    private final Map<String, Division> byName;

    /**
     * @param divisions every division, each category's from the top, in the order of their {@link Division#rank()}
     */
    public Pyramid(List<Division> divisions) {
        this.divisions = List.copyOf(divisions);
        Map<String, Division> named = new HashMap<>();
        for (int i = 0; i < this.divisions.size(); i++) {
            Division division = this.divisions.get(i);
            if (division.rank() != i) {
                throw new IllegalArgumentException(division.name() + " is listed at " + i + " but ranked "
                        + division.rank());
            }
            if (named.put(division.name(), division) != null) {
                throw new IllegalArgumentException("Two divisions are both called " + division.name());
            }
        }
        this.byName = Map.copyOf(named);
    }

    /**
     * @return every division, each category's from the top
     */
    public List<Division> divisions() {
        return divisions;
    }

    /**
     * @return the category's divisions, from the top
     */
    public List<Division> of(Category category) {
        return divisions.stream().filter(division -> division.category() == category).toList();
    }

    /**
     * @return the category's top division
     */
    public Division top(Category category) {
        List<Division> ofCategory = of(category);
        if (ofCategory.isEmpty()) {
            throw new IllegalArgumentException("The pyramid has no " + category + " divisions");
        }
        return ofCategory.getFirst();
    }

    /**
     * @return the division of that name, as saved
     * @throws IllegalArgumentException if the pyramid has no such division, as an enum's {@code valueOf} would
     */
    public Division named(String name) {
        Division division = byName.get(name);
        if (division == null) {
            throw new IllegalArgumentException("No division is called " + name);
        }
        return division;
    }
}
