package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.WomensNames;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;

/**
 * The women's squads a match outside a career can be played between, until there are women's teams in the static data
 * ({@code docs/womens-cricket.md}). Each is a national squad's women's counterpart: the same ratings, measured against
 * her own game, bowling at women's speeds, with a made-up name from the country's women's list, so that no real
 * player's name is given to anyone else.
 * <p>
 * A squad's names are drawn from its name, not its id, which can change when the app restarts, so a form posted again
 * after a restart picks the same players.
 */
@Component
public class WomensSquads {

    /** Whose names a national squad's women have, by how its name starts. */
    private static final Map<String, Nationality> COUNTRIES = Map.ofEntries(
            Map.entry("England", Nationality.ENGLISH), Map.entry("Wales", Nationality.WELSH),
            Map.entry("Australia", Nationality.AUSTRALIAN), Map.entry("South Africa", Nationality.SOUTH_AFRICAN),
            Map.entry("New Zealand", Nationality.NEW_ZEALANDER), Map.entry("West Indies", Nationality.WEST_INDIAN),
            Map.entry("India", Nationality.INDIAN), Map.entry("Pakistan", Nationality.PAKISTANI),
            Map.entry("Sri Lanka", Nationality.SRI_LANKAN), Map.entry("Bangladesh", Nationality.BANGLADESHI),
            Map.entry("Zimbabwe", Nationality.ZIMBABWEAN), Map.entry("Afghanistan", Nationality.AFGHAN),
            Map.entry("Ireland", Nationality.IRISH), Map.entry("Scotland", Nationality.SCOTTISH));

    private final TeamRepository teams;

    public WomensSquads(TeamRepository teams) {
        this.teams = teams;
    }

    /**
     * Made afresh each time, as squads can be added while the app runs. There are only a few, and the names come out
     * the same every time.
     *
     * @return the women's counterpart of the national squad with this id, or {@code null} if there's no such squad
     */
    public Squad squad(long id) {
        return of(teams.getAllSquads()).get(id);
    }

    static Map<Long, Squad> of(List<Squad> mens) {
        // One set of names for all of them, as two players of a match mustn't share one
        Set<String> taken = new HashSet<>();
        Map<Long, Squad> squads = new HashMap<>();
        mens.stream().sorted(Comparator.comparing(Squad::name))
                .forEach(squad -> squads.put(squad.id(), of(squad, taken)));
        return squads;
    }

    /**
     * @return whose names a squad's women get: the country its name starts with, or English if it names none
     */
    static Nationality nationality(String squadName) {
        return COUNTRIES.entrySet().stream().filter(e -> squadName.startsWith(e.getKey())).map(Map.Entry::getValue)
                .findFirst().orElse(Nationality.ENGLISH);
    }

    private static Squad of(Squad mens, Set<String> taken) {
        Nationality nationality = nationality(mens.name());
        SplittableRandom random = new SplittableRandom(mens.name().hashCode());
        Map<String, String> names = new HashMap<>();
        List<Player> players = mens.players().stream().map(man -> {
            String name = WomensNames.next(nationality, taken, random);
            names.put(man.name(), name);
            return new Player(name, man.battingAttributes(), man.bowlingAttributes().atWomensSpeed(),
                    man.wicketkeeper(), man.form(), man.fielding());
        }).toList();
        return new Squad(players, mens.name() + " Women", mens.id(),
                mens.defaultXi().stream().map(names::get).collect(Collectors.toSet()));
    }
}
