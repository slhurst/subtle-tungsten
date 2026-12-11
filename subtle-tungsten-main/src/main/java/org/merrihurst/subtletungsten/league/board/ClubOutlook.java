package org.merrihurst.subtletungsten.league.board;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * What a board looks at before a season.
 *
 * @param wageBill       the squad's wages a year
 * @param expectedIncome what the club expects to take in the year, or 0 if there's nothing to go on
 * @param balance        the bank balance, negative when in debt
 */
public record ClubOutlook(int clubId, Division division, long wageBill, long expectedIncome, long balance) {
}
