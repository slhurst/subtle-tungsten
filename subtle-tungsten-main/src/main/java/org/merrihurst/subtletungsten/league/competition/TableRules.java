package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;

/**
 * What a sport counts in a division's table beyond each entrant's results and points: how entrants level on points are
 * separated before lots are drawn, and the columns of its own that its table shows. Cricket's goes by wins, four-day
 * wins, head to head and net run rate, and shows the last two; a race series would count back through places.
 */
public interface TableRules {

    /**
     * @param clubIds the division's entrants
     * @param events  its events with a result, every entrant of each being one of {@code clubIds}
     * @param points  how the division gives points, which a head-to-head tie-break needs
     */
    Counting count(List<Integer> clubIds, List<Counted> events, PointsRule points);

    /**
     * @return the columns of its own a table shows, between the results every sport has and the points, each row's
     * entries being its {@link Standing.Detail#cells()}. None, unless a sport says otherwise
     */
    default List<StatBook.Column> columns() {
        return List.of();
    }

    /**
     * @return how a table under these rules separates entrants level on points, as a sentence for the page that
     * explains it, naming the lots drawn last
     */
    default String tieBreaks() {
        return "Entrants level on points are separated by drawing lots.";
    }

    /** An event the table counts, with its result. */
    record Counted(Fixture fixture, FixtureResult result) {
    }

    /** What the rules made of one division's events. */
    interface Counting {

        /** The tie-breaks to try in turn among entrants level on points, before lots. */
        List<TieBreak> tieBreaks();

        /** What the table shows of the entrant beyond the columns every sport has. */
        Standing.Detail detail(int clubId);
    }
}
