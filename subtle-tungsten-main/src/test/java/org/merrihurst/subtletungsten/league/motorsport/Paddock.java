package org.merrihurst.subtletungsten.league.motorsport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ToDoubleFunction;

import org.merrihurst.subtletungsten.league.world.ClubDirectory;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.league.Rivalry;
import org.merrihurst.subtletungsten.model.league.Stand;

/**
 * The motorsport's teams, as the career's clubs: six in each series of the ladder, each with a factory for a home,
 * and no women's sides, towns or rivals.
 */
final class Paddock implements ClubDirectory {

    static final int TEAMS_PER_SERIES = 6;

    static final Paddock INSTANCE = new Paddock();

    private final List<Club> teams = new ArrayList<>();
    private final Map<Integer, Division> series = new HashMap<>();

    private Paddock() {
        int id = 1;
        for (Division division : Ladder.PYRAMID.divisions()) {
            for (int i = 0; i < TEAMS_PER_SERIES; i++, id++) {
                teams.add(new Club(id, "Team " + id, "T" + id, ClubKind.CITY, id % 2 == 0 ? Region.NORTH : Region.SOUTH,
                        100_000, 1950 + id, "#c00000", "#ffffff"));
                series.put(id, division);
            }
        }
    }

    @Override
    public List<Club> towns() {
        return List.of();
    }

    @Override
    public List<ClubSide> sides(Category category) {
        return List.of();
    }

    @Override
    public List<Club> clubs() {
        return List.copyOf(teams);
    }

    @Override
    public Club club(int id) {
        if (id < 1 || id > teams.size()) {
            throw new IllegalArgumentException("There's no team " + id);
        }
        return teams.get(id - 1);
    }

    @Override
    public OptionalInt countyOf(int clubId) {
        return OptionalInt.empty();
    }

    @Override
    public Map<Integer, Division> startingDivisions() {
        return Map.copyOf(series);
    }

    @Override
    public ToDoubleFunction<Club> northing() {
        return Club::id;
    }

    @Override
    public Ground ground(int clubId) {
        return Ground.venue(club(clubId).id(), "Team " + clubId + "'s factory", List.of(new Stand("Hospitality", 500)));
    }

    @Override
    public Ground headquarters() {
        return Ground.venue(HEADQUARTERS, "The circuit", List.of(new Stand("Grandstand", 50_000)));
    }

    @Override
    public List<Rivalry> rivalries() {
        return List.of();
    }

    @Override
    public Optional<Rivalry> rivalry(int clubId, int otherClubId) {
        return Optional.empty();
    }
}
