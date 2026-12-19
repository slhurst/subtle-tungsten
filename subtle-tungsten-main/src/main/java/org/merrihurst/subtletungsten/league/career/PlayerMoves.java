package org.merrihurst.subtletungsten.league.career;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import org.merrihurst.subtletungsten.league.competition.PlayerMove;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

/**
 * The end of a season's moves of players between clubs, which a sport's structure asks for from its championship of
 * players ({@link org.merrihurst.subtletungsten.league.competition.CompetitionStructure#climb}). A sport that keeps no
 * such championship, as cricket doesn't, is never asked, so nothing changes and nothing is drawn.
 */
final class PlayerMoves {

    private PlayerMoves() {
    }

    /**
     * @param members each division's clubs this season
     * @param clubs   the clubs, for the news
     */
    static Career climb(Career career, Map<Division, List<Integer>> members, Clubs clubs, List<NewsItem> news) {
        if (!career.sport().championship().kept()) {
            return career;
        }
        Map<Division, Standings> players = new TreeMap<>();
        for (Division division : career.sport().pyramid().of(Category.MEN)) {
            Optional<Standings> standings = Tables.players(career, division);
            standings.ifPresent(s -> players.put(division, s));
        }
        Map<Integer, List<Integer>> rosters = new HashMap<>();
        career.market().contracts().forEach(c -> rosters.computeIfAbsent(c.clubId(), _ -> new ArrayList<>())
                .add(c.playerId()));
        Map<Integer, LeaguePlayer> byId = new HashMap<>();
        career.market().players().forEach(p -> byId.put(p.id(), p));
        // Only the men's game has a ladder so far: the women's season ends on its own (WomensSeason)
        List<PlayerMove> moves = career.sport().structure().climb(Category.MEN, players, members, rosters,
                id -> ability(byId, id));
        return apply(career, moves, clubs, news);
    }

    private static int ability(Map<Integer, LeaguePlayer> players, int id) {
        LeaguePlayer player = players.get(id);
        if (player == null) {
            throw new IllegalStateException("Player " + id + " is under contract but not in the market");
        }
        return player.athlete().ability();
    }

    /**
     * Moves each player's contract to their new club as it stands. A player is moved only while under contract at the
     * club they're moved from and not out on loan, since a loan would be left with the club they've left.
     *
     * @throws IllegalArgumentException if a player isn't under contract at the club they're moved from, or is on loan
     */
    static Career apply(Career career, List<PlayerMove> moves, Clubs clubs, List<NewsItem> news) {
        if (moves.isEmpty()) {
            return career;
        }
        Map<Integer, Contract> contracts = new LinkedHashMap<>();
        career.market().contracts().forEach(c -> contracts.put(c.playerId(), c));
        Map<Integer, String> names = career.market().names();
        Set<Integer> loaned = new HashSet<>();
        career.market().loans().forEach(loan -> loaned.add(loan.playerId()));
        for (PlayerMove move : moves) {
            Contract was = contracts.get(move.playerId());
            if (was == null || was.clubId() != move.fromClub()) {
                throw new IllegalArgumentException(move.playerId() + " isn't under contract at " + move.fromClub());
            }
            if (loaned.contains(move.playerId())) {
                throw new IllegalArgumentException(move.playerId() + " is out on loan, so can't move");
            }
            contracts.put(move.playerId(), new Contract(was.playerId(), move.toClub(), was.annualWage(),
                    was.expirySeason(), was.fullTime()));
            news.add(new NewsItem(career.season(), 24, names.getOrDefault(move.playerId(), "A player") + " moves from "
                    + clubs.club(move.fromClub()).name() + " to " + clubs.club(move.toClub()).name()));
        }
        return career.withMarket(career.market().withContracts(List.copyOf(contracts.values())));
    }
}
