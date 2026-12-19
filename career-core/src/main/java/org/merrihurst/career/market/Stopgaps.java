package org.merrihurst.career.market;

import org.merrihurst.career.model.LeaguePlayer;

import java.util.Optional;

/**
 * Where a club that must make up its numbers finds a player of its own, before the market, or one made for it when the
 * free agents are too weak for it. Without stopgaps a club short of players would sign whoever was left, however far
 * below its level, so a county side that let its contracts run out would fill its roster with club cricketers. The
 * market can't make players itself, as a career's names and ids are the career's, so whoever runs the market supplies
 * them.
 */
@FunctionalInterface
public interface Stopgaps {
    /** Nobody: a club makes do with the free agents. */
    Stopgaps NONE = (_, _, _) -> Optional.empty();

    /**
     * @param keeper whether the club needs the specialist its sport's line-up marks out, as cricket's wicketkeeper
     * @param floor  the ability below which the club would rather not sign a free agent, from its division
     * @return a home player for the club to sign, not yet in the market, or empty if there is none
     */
    Optional<LeaguePlayer> find(int clubId, boolean keeper, double floor);

    /**
     * A club makes up its numbers from its own academy before it looks to the market.
     *
     * @param keeper whether the club needs the specialist its sport's line-up marks out, as cricket's wicketkeeper
     * @return a youngster of the club's academy to promote, who is no longer in it, or empty if there is none suitable
     */
    default Optional<LeaguePlayer> academy(int clubId, boolean keeper) {
        return Optional.empty();
    }
}
