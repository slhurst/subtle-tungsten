package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.SponsorshipMarket;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The sponsors the clubs sign for the season.
 */
final class PreSeasonSponsors implements PreSeasonStep {

    private final ClubRepository repository;
    private final Matchmaking.ClubChoicesFor choices;

    PreSeasonSponsors(ClubRepository repository, Matchmaking.ClubChoicesFor choices) {
        this.repository = repository;
        this.choices = choices;
    }

    /**
     * Fills each club's vacant sponsorship slots from the offers that come in.
     */
    @Override
    public Career apply(Career career, List<NewsItem> news) {
        int season = career.season();
        RandomGenerator random = Streams.of(career.seed(), Purpose.SPONSORS, season, 0);
        Map<Integer, List<Sponsorship>> all = new HashMap<>(career.money().sponsorships());
        Set<String> taken = new HashSet<>();
        all.values().forEach(deals -> deals.forEach(d -> taken.add(d.sponsor())));
        Clubs clubs = new Clubs(repository, career);
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            List<Sponsorship> deals = new ArrayList<>(all.getOrDefault(clubId, List.of()));
            Division division = career.competition().divisions().get(clubId);
            Popularity popularity = career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY);
            for (SponsorSlot slot : SponsorshipMarket.vacant(clubs.ground(clubId), deals, season)) {
                List<SponsorOffer> offers = SponsorshipMarket.offers(slot, division, popularity, 0, taken, random);
                choices.of(clubId).sponsor(career, clubId, slot, offers).ifPresent(offer -> {
                    deals.add(Sponsorship.of(offer, season, division));
                    taken.add(offer.sponsor());
                });
            }
            all.put(clubId, deals);
        }
        return career.withMoney(career.money().withSponsorships(all));
    }
}
