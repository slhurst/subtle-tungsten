package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The season's tables, worked out from the fixtures and results as they stand.
 */
public final class Tables {

    /**
     * What each result is worth in a career's tables, which the tables page shows too.
     */
    public static final PointsSystem POINTS = PointsSystem.STANDARD;

    private Tables() {
    }

    public static LeagueTable of(Career career, Division division) {
        Competition competition = career.competition();
        List<PointsDeduction> deductions = competition.deductions().stream()
                .filter(d -> d.season() == career.season())
                .map(SeasonDeduction::deduction)
                .toList();
        // Lots are drawn from the same generator each time, so a table never reorders between looks
        return LeagueTable.of(division, competition.members().get(division), competition.fixtures(),
                competition.results(), deductions, POINTS,
                Streams.of(career.seed(), Purpose.LOTS, career.season(), 0));
    }

    public static Map<Division, LeagueTable> all(Career career) {
        return all(career, Category.MEN);
    }

    /**
     * @param career the career, or for the women's, the women's game seen as one ({@link WomensSeason#view})
     */
    public static Map<Division, LeagueTable> all(Career career, Category category) {
        Map<Division, LeagueTable> tables = new EnumMap<>(Division.class);
        for (Division division : Division.of(category)) {
            tables.put(division, of(career, division));
        }
        return tables;
    }
}
