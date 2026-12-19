package org.merrihurst.subtletungsten.league.career;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.merrihurst.subtletungsten.league.competition.PlayerMove;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.model.Category;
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
        List<PlayerMove> moves = career.sport().structure().climb(Category.MEN, players, members, rosters,
                id -> byId.get(id).athlete().ability());
        return apply(career, moves, clubs, news);
    }

    /**
     * Moves each player's contract to their new club as it stands.
     *
     * @throws IllegalArgumentException if a player isn't under contract at the club they're moved from
     */
    static Career apply(Career career, List<PlayerMove> moves, Clubs clubs, List<NewsItem> news) {
        if (moves.isEmpty()) {
            return career;
        }
        List<Contract> contracts = new ArrayList<>(career.market().contracts());
        for (PlayerMove move : moves) {
            int at = -1;
            for (int i = 0; i < contracts.size(); i++) {
                if (contracts.get(i).playerId() == move.playerId()) {
                    at = i;
                }
            }
            if (at < 0 || contracts.get(at).clubId() != move.fromClub()) {
                throw new IllegalArgumentException(move.playerId() + " isn't under contract at " + move.fromClub());
            }
            Contract was = contracts.get(at);
            contracts.set(at, new Contract(was.playerId(), move.toClub(), was.annualWage(), was.expirySeason(),
                    was.fullTime()));
            String name = career.market().players().stream().filter(p -> p.id() == move.playerId())
                    .map(LeaguePlayer::name).findFirst().orElse("A player");
            news.add(new NewsItem(career.season(), 24, name + " moves from " + clubs.club(move.fromClub()).name()
                    + " to " + clubs.club(move.toClub()).name()));
        }
        return career.withMarket(career.market().withContracts(contracts));
    }
}
