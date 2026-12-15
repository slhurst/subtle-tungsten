package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.finance.FinanceDecision;

import java.util.ArrayList;
import java.util.List;

/**
 * The points a round of settling the clubs' books takes off them, in season or over the winter. A town club has no
 * men's side, so its deduction is its women's side's, in the women's competition; every other club's is its men's.
 */
final class Administrations {
    private final List<SeasonDeduction> mens;
    private final List<SeasonDeduction> womens;

    Administrations(Career career) {
        mens = new ArrayList<>(career.competition().deductions());
        womens = new ArrayList<>(career.women().competition().deductions());
    }

    /**
     * @param town the club's women's side if it's a town club, or {@code null}
     * @return how the news says who loses the points: "their side" for a town club, which is a side's club, and
     * otherwise nothing, as the club and its side are one
     */
    String deduct(FinanceDecision.PointsDeduction deduction, Integer town) {
        if (town == null) {
            mens.add(new SeasonDeduction(deduction.season(), PointsDeduction.administration(deduction.clubId())));
            return "";
        }
        womens.add(new SeasonDeduction(deduction.season(), PointsDeduction.administration(town)));
        return " their side";
    }

    /**
     * @return the career with the deductions in its competitions
     */
    Career applied(Career career) {
        Career updated = career.withCompetition(career.competition().withDeductions(mens));
        if (womens.equals(career.women().competition().deductions())) {
            return updated;
        }
        Women women = updated.women();
        return updated.withWomen(new Women(women.competition().withDeductions(womens), women.market(),
                women.outside()));
    }
}
