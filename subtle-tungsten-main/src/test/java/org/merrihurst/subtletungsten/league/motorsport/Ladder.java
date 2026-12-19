package org.merrihurst.subtletungsten.league.motorsport;

import java.util.List;

import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Pyramid;

/**
 * The motorsport's ladder of series, as its pyramid: drivers climb it, while its teams stay in the series they race in.
 */
final class Ladder {

    static final Division FORMULA_A = new Division("FORMULA_A", "Formula A", "F-A", false, 1, Category.MEN, null,
            null, 0);
    static final Division FORMULA_B = new Division("FORMULA_B", "Formula B", "F-B", false, 2, Category.MEN, null,
            FORMULA_A, 1);
    static final Division FORMULA_C = new Division("FORMULA_C", "Formula C", "F-C", false, 3, Category.MEN, null,
            FORMULA_B, 2);

    static final Pyramid PYRAMID = new Pyramid(List.of(FORMULA_A, FORMULA_B, FORMULA_C));

    /**
     * The one format: a race, which always has a winner.
     */
    static final CompetitionFormat GRAND_PRIX = new CompetitionFormat("GRAND_PRIX", 0, false);

    private Ladder() {
    }
}
