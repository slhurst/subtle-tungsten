package org.merrihurst.career.market;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A small made-up world for market tests, built up player by player. */
class MarketWorld {
    final List<LeaguePlayer> players = new ArrayList<>();
    final List<MarketClub> clubs = new ArrayList<>();
    final List<Contract> contracts = new ArrayList<>();
    final List<PlayerLoan> loans = new ArrayList<>();
    int season = 2000;

    static LeaguePlayer player(int id, Role role, int ability, int age, boolean overseas) {
        int batting = role == Role.BATTER || role == Role.KEEPER ? ability : ability - 30;
        int bowling = role == Role.PACE || role == Role.SPIN ? ability : ability - 30;
        BowlingStyle style = role == Role.SPIN ? BowlingStyle.FINGER_SPIN : BowlingStyle.FAST_MEDIUM;
        Player player = Players.named("Player " + id).batting(batting).bowling(bowling, BowlingArm.RIGHT, style)
                .keeper(role == Role.KEEPER).build();
        return new LeaguePlayer(id, new Cricketer(player), age, "English", overseas, Math.min(100, ability + 5));
    }

    LeaguePlayer freeAgent(Role role, int ability, int age) {
        LeaguePlayer player = player(players.size() + 1, role, ability, age, false);
        players.add(player);
        return player;
    }

    LeaguePlayer signed(int clubId, Role role, int ability, int age) {
        LeaguePlayer player = freeAgent(role, ability, age);
        Division division = clubs.stream().filter(c -> c.clubId() == clubId).findFirst().orElseThrow().division();
        contracts.add(new Contract(player.id(), clubId, PlayerValuation.averageWage(division), season + 1,
                division.professional()));
        return player;
    }

    MarketWorld club(int clubId, Division division) {
        clubs.add(new MarketClub(clubId, division, PlayerValuation.averageWage(division) * 60,
                PlayerValuation.averageWage(division) * 30, false));
        return this;
    }

    /** Gives a club two keepers, eight batters, seven seamers and three spinners, all of about the given ability. */
    MarketWorld squad(int clubId, int ability) {
        Role[] roles = {Role.KEEPER, Role.KEEPER, Role.BATTER, Role.BATTER, Role.BATTER, Role.BATTER, Role.BATTER,
                Role.BATTER, Role.BATTER, Role.BATTER, Role.PACE, Role.PACE, Role.PACE, Role.PACE, Role.PACE,
                Role.PACE, Role.PACE, Role.SPIN, Role.SPIN, Role.SPIN};
        for (int i = 0; i < roles.length; i++) {
            signed(clubId, roles[i], ability + i % 5 - 2, 24 + i % 8);
        }
        return this;
    }

    /** Two clubs in each division, with squads and a pool of free agents. */
    static MarketWorld pyramid(long seed) {
        Random random = new Random(seed);
        MarketWorld world = new MarketWorld();
        int[] abilities = {76, 68, 62, 56, 46, 46};
        int clubId = 1;
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            for (int n = 0; n < 2; n++, clubId++) {
                world.club(clubId, division);
                for (int i = 0; i < 22; i++) {
                    Role role = i < 2 ? Role.KEEPER : i < 10 ? Role.BATTER : i < 18 ? Role.PACE : Role.SPIN;
                    LeaguePlayer player = player(world.players.size() + 1, role,
                            abilities[division.rank()] + random.nextInt(13) - 6, 17 + random.nextInt(18), i % 11 == 5);
                    world.players.add(player);
                    world.contracts.add(new Contract(player.id(), clubId,
                            PlayerValuation.wage(player, division, abilities[division.rank()]),
                            world.season + random.nextInt(3), division.professional()));
                }
            }
        }
        for (int i = 0; i < 150; i++) {
            Role role = List.of(Role.KEEPER, Role.BATTER, Role.PACE, Role.SPIN).get(i % 4);
            world.freeAgent(role, 40 + random.nextInt(35), 17 + random.nextInt(18));
        }
        return world;
    }

    MarketState state() {
        return new MarketState(season, players, clubs, contracts, loans);
    }

    MarketBook open(int week) {
        return MarketBook.open(state(), CricketSport.SQUADS, week);
    }
}
