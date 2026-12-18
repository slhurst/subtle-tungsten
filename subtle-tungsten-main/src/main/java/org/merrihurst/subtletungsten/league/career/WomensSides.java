package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.history.WomensPreHistory;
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
 * Gives a career its women's sides: every one the static data has, with a squad, placed in the women's pyramid where
 * the Women's League's history ({@link WomensPreHistory}) leaves it (or outside it, if the static data has it start
 * nowhere), and the women out of contract.
 * <p>
 * It draws only from {@link Purpose#WOMEN}'s generator, and its players' ids start at {@link Women#FIRST_PLAYER_ID},
 * so the men's world is what it would have been without it. The men's names are taken first, as players are equal by
 * name.
 */
final class WomensSides {

    /** How many amateur women's sides enter the Women's Cup, with the sides outside the pyramid. */
    static final int CUP_AMATEURS = 40;
    /** The women's generator's second argument after the season, for the cup's amateur sides. */
    private static final int AMATEURS = 3;
    /** The women's generator's second argument after the season, for the sides' first managers. */
    private static final int MANAGERS = 9;
    /** The women's generator's second argument after the season, for the Women's League's history. */
    private static final int HISTORY = 10;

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
        // The pyramid's sides start where their history leaves them, and their squads are made for it
        WomensPreHistory.Played history = history(repository, career.seed(), career.season());
        Map<ClubSide, Club> sides = new HashMap<>();
        for (ClubSide side : repository.sides(Category.WOMEN)) {
            Division starting = history.startingDivisions().get(ClubIds.sideOf(side.clubId(), Category.WOMEN));
            sides.put(new ClubSide(side.clubId(), side.category(), side.founded(), starting),
                    repository.club(side.clubId()));
        }
        GeneratedWorld made = worlds.generateWomen(sides, career.season(), Women.FIRST_PLAYER_ID, taken(career),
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
        List<Honour> honours = history.seasons().stream().map(PreHistoryBeginnings::honour).toList();
        return WomensMoney.fitted(career.withWomen(new Women(Women.competition(divisions, honours), market, outside)),
                repository);
    }

    /**
     * @return the Women's League's history up to the season before the career's first, which places each of the
     *         pyramid's sides
     */
    static WomensPreHistory.Played history(ClubRepository repository, long seed, int firstSeason) {
        Map<ClubSide, Club> sides = new HashMap<>();
        for (ClubSide side : repository.sides(Category.WOMEN)) {
            sides.put(side, repository.club(side.clubId()));
        }
        return WomensPreHistory.play(sides, firstSeason - 1, Streams.of(seed, Purpose.WOMEN, firstSeason, HISTORY),
                repository.northing());
    }

    /**
     * Gives the Women's Cup its amateur sides, if the career's women have none: one for each of the first
     * {@value #CUP_AMATEURS} of the cup's amateur clubs, playing at the club's ground. A career whose women were
     * founded before there was a Women's Cup gets them as its next season begins.
     */
    static Career amateurs(Career career, WorldGenerator worlds) {
        Women women = career.women();
        if (!women.founded() || women.outside().stream()
                .anyMatch(r -> ClubIds.clubOf(r.clubId()) >= ClubIds.FIRST_AMATEUR)) {
            return career;
        }
        Map<ClubSide, Club> sides = new HashMap<>();
        career.world().amateurClubs().stream().sorted(java.util.Comparator.comparingInt(Club::id)).limit(CUP_AMATEURS)
                .forEach(club -> sides.put(new ClubSide(club.id(), Category.WOMEN, club.founded(), null), club));
        int firstId = women.players().mapToInt(LeaguePlayer::id).max().orElse(Women.FIRST_PLAYER_ID - 1) + 1;
        List<ClubRoster> outside = new ArrayList<>(women.outside());
        outside.addAll(worlds.womensRosters(sides, career.season(), firstId, taken(career),
                Streams.of(career.seed(), Purpose.WOMEN, career.season(), AMATEURS)));
        return career.withWomen(new Women(women.competition(), women.market(), outside));
    }

    /**
     * Gives every women's side in the pyramid a manager of the computer's if it has none, as a club's is given one when
     * a career is founded: so that a side's board has someone to judge, and its job can fall vacant for the user.
     * A career whose women came before their managers gets them as its next season begins.
     */
    static Career managed(Career career) {
        ManagementState management = JobMarket.appoint(career.management(), career.women().divisions(),
                Streams.of(career.seed(), Purpose.WOMEN, career.season(), MANAGERS));
        return management == career.management() ? career : career.withManagement(management);
    }

    /**
     * @return every name in use, the players' of both games and the staff's, so that nobody is mistaken for anybody
     */
    private static Set<String> taken(Career career) {
        Set<String> taken = new HashSet<>();
        career.market().players().forEach(p -> taken.add(p.player().name()));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> taken.add(p.player().name())));
        career.squads().academy().players().forEach(p -> taken.add(p.player().name()));
        career.women().players().forEach(p -> taken.add(p.player().name()));
        career.extension(Groundstaff.EXTENSION).people().forEach(p -> taken.add(p.name()));
        career.coaches().people().forEach(p -> taken.add(p.name()));
        return taken;
    }
}
