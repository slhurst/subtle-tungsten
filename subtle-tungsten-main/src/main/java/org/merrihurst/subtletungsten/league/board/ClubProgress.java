package org.merrihurst.subtletungsten.league.board;

/**
 * How a club's season is going, for its board's weekly review.
 *
 * @param position   its place in the table
 * @param played     league matches played
 * @param balance    the bank balance
 * @param wageBill   the wages a year
 * @param crowdRatio recent attendances against what the club normally draws, so 1 is as usual
 */
public record ClubProgress(int clubId, int position, int clubsInDivision, int played, long balance, long wageBill,
                           double crowdRatio) {
}
