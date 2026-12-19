package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Pyramid;

import java.util.List;

/**
 * Cricket's pyramids, the men's and then the women's, each from the top: the one place a division is named. The two
 * regions at the bottom of each share a tier.
 * <p>
 * The names are saved in careers, so a division is renamed by changing its label here, never its name. They no longer
 * match: below the County Championship ({@link #ONE}) the divisions are numbered from one again, so {@link #TWO} is
 * shown as Division One.
 * <p>
 * A women's division is worth what the men's division of the same standing is ({@link Division#standing()}): in this
 * world the women's game is the men's equal in money ({@code docs/womens-cricket.md}).
 */
public final class CountyPyramid {

    public static final Division ONE = new Division("ONE", "County Championship", "County Championship", true, 1,
            Category.MEN, null, null, 0);
    public static final Division TWO = new Division("TWO", "League Division One", "Division One", false, 2,
            Category.MEN, null, ONE, 1);
    public static final Division THREE = new Division("THREE", "League Division Two", "Division Two", false, 3,
            Category.MEN, null, TWO, 2);
    public static final Division FOUR = new Division("FOUR", "League Division Three", "Division Three", false, 4,
            Category.MEN, null, THREE, 3);
    public static final Division NATIONAL_NORTH = new Division("NATIONAL_NORTH", "National League North",
            "National North", false, 5, Category.MEN, null, FOUR, 4);
    public static final Division NATIONAL_SOUTH = new Division("NATIONAL_SOUTH", "National League South",
            "National South", false, 5, Category.MEN, null, FOUR, 5);
    public static final Division WOMEN_PREMIER = new Division("WOMEN_PREMIER", "Women's Premier Division",
            "Women's Premier", true, 1, Category.WOMEN, ONE, null, 6);
    public static final Division WOMEN_CHAMPIONSHIP = new Division("WOMEN_CHAMPIONSHIP", "Women's Championship",
            "Women's Championship", true, 2, Category.WOMEN, TWO, WOMEN_PREMIER, 7);
    public static final Division WOMEN_NORTH = new Division("WOMEN_NORTH", "Women's National League North",
            "Women's North", false, 3, Category.WOMEN, NATIONAL_NORTH, WOMEN_CHAMPIONSHIP, 8);
    public static final Division WOMEN_SOUTH = new Division("WOMEN_SOUTH", "Women's National League South",
            "Women's South", false, 3, Category.WOMEN, NATIONAL_SOUTH, WOMEN_CHAMPIONSHIP, 9);

    /**
     * Both of cricket's pyramids.
     */
    public static final Pyramid PYRAMID = new Pyramid(List.of(ONE, TWO, THREE, FOUR, NATIONAL_NORTH, NATIONAL_SOUTH,
            WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH));

    private CountyPyramid() {
    }
}
