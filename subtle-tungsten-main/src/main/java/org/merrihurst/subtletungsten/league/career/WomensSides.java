package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.league.world.GeneratedWorld;
import org.merrihurst.subtletungsten.league.world.WorldGenerator;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gives a career its women's sides: every one the static data has, with a squad, placed in the women's pyramid by its
 * starting division (or outside it), and the women out of contract.
 * <p>
 * It draws only from {@link Purpose#WOMEN}'s generator, and its players' ids start at {@link Women#FIRST_PLAYER_ID},
 * so the men's world is what it would have been without it. The men's names are taken first, as players are equal by
 * name.
 */
final class WomensSides {

    private WomensSides() {
    }

    /**
     * Founds the career's women's sides if it has none: a new career's when it's founded, and one saved before there
     * were any at the end of its season, ready for the next.
     */
    static Career found(Career career, ClubRepository repository, WorldGenerator worlds) {
        // A career is founded with women's sides whenever the static data has any, so one without is one saved before
        if (career.women().founded()) {
            return career;
        }
        Map<ClubSide, Club> sides = new HashMap<>();
        for (ClubSide side : repository.sides(Category.WOMEN)) {
            sides.put(side, repository.club(side.clubId()));
        }
        Set<String> taken = new HashSet<>();
        career.market().players().forEach(p -> taken.add(p.player().name()));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> taken.add(p.player().name())));
        career.squads().academy().players().forEach(p -> taken.add(p.player().name()));
        // And the staff's, so that nobody is mistaken for anybody
        career.groundstaff().people().forEach(p -> taken.add(p.name()));
        career.coaches().people().forEach(p -> taken.add(p.name()));
        GeneratedWorld made = worlds.generateWomen(sides, career.season(), Women.FIRST_PLAYER_ID, taken,
                Streams.of(career.seed(), Purpose.WOMEN, career.season(), 0));

        Map<Integer, Division> divisions = new HashMap<>();
        for (ClubSide side : sides.keySet()) {
            if (side.startingDivision() != null) {
                divisions.put(ClubIds.sideOf(side.clubId(), Category.WOMEN), side.startingDivision());
            }
        }
        List<ClubRoster> pyramid = made.rosters().stream().filter(r -> divisions.containsKey(r.clubId())).toList();
        List<ClubRoster> outside = made.rosters().stream().filter(r -> !divisions.containsKey(r.clubId())).toList();
        List<LeaguePlayer> players = new ArrayList<>(pyramid.stream()
                .flatMap(r -> r.players().stream()).toList());
        players.addAll(made.freeAgents());
        MarketState market = new MarketState(career.season(), players, List.of(),
                pyramid.stream().flatMap(r -> r.contracts().stream()).toList(), List.of());
        return career.withWomen(new Women(Women.competition(divisions), market, outside));
    }
}
