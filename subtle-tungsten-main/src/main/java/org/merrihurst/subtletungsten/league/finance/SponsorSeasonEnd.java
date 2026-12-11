package org.merrihurst.subtletungsten.league.finance;

import java.util.List;

/**
 * A club's deals after a season.
 *
 * @param deals   those that carry on
 * @param bonuses what sponsors owe for the season just gone
 */
public record SponsorSeasonEnd(List<Sponsorship> deals, List<Cash> bonuses) {
}
