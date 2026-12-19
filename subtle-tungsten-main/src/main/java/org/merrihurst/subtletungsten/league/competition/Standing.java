package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.league.sport.StatBook;

import java.util.List;

/**
 * One club's row in a league table.
 *
 * @param position from 1 at the top
 * @param noResult matches with no result, including those abandoned without a ball bowled
 * @param points   after any deduction
 * @param deducted the points taken off
 * @param detail   what the sport's table shows of the club beyond these, which the core keeps without opening
 */
public record Standing(int position, int clubId, int played, int won, int lost, int tied, int drawn, int noResult,
                       int points, int deducted, Detail detail) {

    /**
     * A sport's own columns of a row, such as cricket's four-day wins and net run rate. Tables are worked out, never
     * saved; anything that does write one must map this to the sport's type, as a save maps a result's detail.
     */
    public interface Detail {

        /**
         * @return the row's entry in each of its rules' {@link TableRules#columns()}, in the same order
         */
        default List<StatBook.Cell> cells() {
            return List.of();
        }
    }
}
