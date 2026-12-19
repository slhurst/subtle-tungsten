package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.league.Stand;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Makes up the part of a career's world that isn't in the static data. The same clubs, divisions, season and generator
 * seed give the same world.
 */
@Component
public final class WorldGenerator {
    public static final int AMATEUR_CLUBS = 60;
    private static final int WELSH_AMATEUR_CLUBS = 10;
    private static final int MAX_PLACE_ATTEMPTS = 200;
    /**
     * The levels ({@link Division#level()}) of the squads' worth of players a career starts with out of contract.
     * Every club's players are under contract, so without them the user's first pre-season would have no free agents
     * to look at.
     */
    private static final List<Integer> FREE_AGENT_LEVELS = List.of(2, 4);
    /** The women's, at the levels their divisions stand with. */
    private static final List<Integer> WOMEN_FREE_AGENT_LEVELS = List.of(2, Division.REGIONAL_LEVEL);
    private static final List<PitchType> PITCHES = List.of(PitchType.values());
    private static final List<String> COLOURS = List.of("#7a0019", "#00563f", "#0b1f66", "#111111", "#c8102e",
            "#4b0082", "#005a8d", "#6e1e3a");
    private static final List<String> TRIMS = List.of("#ffffff", "#ffd100", "#9dc3e6", "#e0a526", "#d9d9d9");

    private final RosterGenerator rosters;
    private final Map<String, List<String>> places = Names.pools();

    public WorldGenerator(PlayerGenerator players) {
        this.rosters = new RosterGenerator(players);
    }

    /**
     * @param clubs     the county and city clubs
     * @param divisions the division each of them starts in
     * @param season    the career's first year, which contracts are dated from
     * @throws IllegalArgumentException if a club has no division
     */
    public GeneratedWorld generate(List<Club> clubs, Map<Integer, Division> divisions, int season,
                                   RandomGenerator random) {
        Set<String> taken = new HashSet<>();
        List<ClubRoster> squads = new ArrayList<>();
        int nextId = 1;
        for (Club club : clubs.stream().sorted(Comparator.comparingInt(Club::id)).toList()) {
            Division division = divisions.get(club.id());
            if (division == null) {
                throw new IllegalArgumentException(club.name() + " has no division");
            }
            ClubRoster roster = rosters.generate(club.id(), club.region(), ClubIds.isWelsh(club.id()), division,
                    season, nextId, taken, random);
            squads.add(roster);
            nextId += roster.players().size();
        }

        Set<String> clubNames = new HashSet<>(clubs.stream().map(Club::name).toList());
        List<Club> amateurs = new ArrayList<>();
        List<Ground> grounds = new ArrayList<>();
        for (int i = 0; i < AMATEUR_CLUBS; i++) {
            int id = ClubIds.FIRST_AMATEUR + i;
            boolean welsh = i < WELSH_AMATEUR_CLUBS;
            String place = place(welsh, clubNames, random);
            boolean town = random.nextDouble() < 0.4;
            Region region = random.nextBoolean() ? Region.NORTH : Region.SOUTH;
            Club club = new Club(id, place + (town ? " Town" : " Village"), place, ClubKind.AMATEUR, region,
                    town ? Draws.between(5_000, 30_000, random) : Draws.between(600, 4_999, random),
                    Draws.between(1860, 1990, random), Draws.pick(COLOURS, random), Draws.pick(TRIMS, random));
            amateurs.add(club);
            grounds.add(ground(id, place, town, random));
            ClubRoster roster = rosters.generate(id, region, welsh, null, season, nextId, taken, random);
            squads.add(roster);
            nextId += roster.players().size();
        }
        // After everything else, so that the clubs and their players are drawn as they were before there were any
        List<LeaguePlayer> freeAgents = new ArrayList<>();
        for (int level : FREE_AGENT_LEVELS) {
            Region region = random.nextBoolean() ? Region.NORTH : Region.SOUTH;
            // Club id 0 stands for no club: only the players are kept, not the contracts made out to it
            ClubRoster unattached = rosters.generate(0, region, false, Standard.ofLevel(level),
                    level < Division.REGIONAL_LEVEL, Category.MEN, season, nextId, taken, random);
            freeAgents.addAll(unattached.players());
            nextId += unattached.players().size();
        }
        return new GeneratedWorld(amateurs, grounds, squads, freeAgents);
    }

    /**
     * Makes up the women's sides' rosters and the women out of contract, as {@link #generate} does the men's. Each
     * side's roster has the standard of its starting division; one outside the pyramid has an amateur club's.
     *
     * @param sides   the women's sides, each with the club it belongs to, for where its players come from
     * @param firstId the id of the first player, the others following on
     * @param taken   the names of the career's players, which the new ones are added to
     * @return the sides' rosters, by side id, and the free agents; no amateur clubs
     */
    public GeneratedWorld generateWomen(Map<ClubSide, Club> sides, int season, int firstId, Set<String> taken,
                                        RandomGenerator random) {
        List<ClubRoster> made = womensRosters(sides, season, firstId, taken, random);
        int nextId = firstId + made.stream().mapToInt(r -> r.players().size()).sum();
        List<LeaguePlayer> freeAgents = new ArrayList<>();
        for (int level : WOMEN_FREE_AGENT_LEVELS) {
            Region region = random.nextBoolean() ? Region.NORTH : Region.SOUTH;
            ClubRoster unattached = rosters.generate(0, region, false, Standard.ofLevel(level),
                    level < Division.REGIONAL_LEVEL, Category.WOMEN, season, nextId, taken, random);
            freeAgents.addAll(unattached.players());
            nextId += unattached.players().size();
        }
        return new GeneratedWorld(List.of(), List.of(), made, freeAgents);
    }

    /**
     * The women's sides' rosters alone, as {@link #generateWomen} makes them, in club id order with ids following on.
     */
    public List<ClubRoster> womensRosters(Map<ClubSide, Club> sides, int season, int firstId, Set<String> taken,
                                          RandomGenerator random) {
        List<ClubRoster> made = new ArrayList<>();
        int nextId = firstId;
        for (var entry : sides.entrySet().stream()
                .sorted(Comparator.comparingInt(e -> e.getKey().clubId())).toList()) {
            ClubSide side = entry.getKey();
            Club club = entry.getValue();
            ClubRoster roster = rosters.generate(ClubIds.sideOf(club.id(), Category.WOMEN), club.region(),
                    ClubIds.isWelsh(club.id()), side.startingDivision(), Category.WOMEN, season, nextId, taken,
                    random);
            made.add(roster);
            nextId += roster.players().size();
        }
        return made;
    }

    /**
     * @param taken the places already used, which the new one is added to
     */
    private String place(boolean welsh, Set<String> taken, RandomGenerator random) {
        String pool = welsh ? "place.welsh" : "place";
        for (int attempt = 0; ; attempt++) {
            String start = Draws.pick(places.get(pool + ".start"), random);
            String end = Draws.pick(places.get(pool + ".end"), random);
            // Past the pool's combinations, a number tells two places apart
            String place = attempt >= MAX_PLACE_ATTEMPTS ? start + end + " " + attempt : start + end;
            if (taken.add(place)) {
                return place;
            }
        }
    }

    private static Ground ground(int clubId, String place, boolean town, RandomGenerator random) {
        int capacity = town ? Draws.between(8, 20, random) * 50 : Draws.between(2, 8, random) * 50;
        return new Ground(clubId, place + (town ? " Recreation Ground" : " Green"),
                List.of(new Stand("The Bank", capacity)), false, 1, 0, Draws.pick(PITCHES, random),
                Draws.between(55, 65, random));
    }
}
