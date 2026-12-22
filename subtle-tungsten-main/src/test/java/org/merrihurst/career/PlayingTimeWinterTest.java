package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.market.MarketState;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerCondition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * That the user hears, after the winter, which of their young players came on for regular cricket and which grew slowly
 * for sitting out.
 */
class PlayingTimeWinterTest {

    @Test
    void theUserIsToldOfYoungRegularsAndOfYoungstersWhoSatOut() {
        Career held = Worlds.endOfFirstSeason();
        int club = held.userClub().orElseThrow();
        List<Integer> own = held.market().contracts().stream().filter(c -> c.clubId() == club)
                .map(Contract::playerId).sorted().limit(2).toList();
        int regular = own.get(0);
        int satOut = own.get(1);
        List<LeaguePlayer> players = held.market().players().stream()
                .map(p -> own.contains(p.id()) ? young(p) : p).toList();
        MarketState market = held.market();
        Map<Integer, PlayerCondition> conditions = new HashMap<>(held.squads().conditions());
        conditions.put(regular, new PlayerCondition(0, 0, 0, 0, 20));
        conditions.put(satOut, new PlayerCondition(0, 0, 0, 0, 1));
        Career young = held.withMarket(new MarketState(market.season(), players, market.clubs(), market.contracts(),
                market.loans())).withSquads(held.squads().withConditions(conditions));

        Career next = playSeason(young);

        String regularName = name(players, regular);
        String satOutName = name(players, satOut);
        assertTrue(next.news().stream().anyMatch(n -> n.text().startsWith("Regular first-team action")
                && n.text().contains(regularName + " (19, ability ")), next.news().toString());
        assertTrue(next.news().stream().anyMatch(n -> n.text().startsWith("Some of your young players made few first-team appearances")
                && n.text().contains(satOutName + " (19, 1 appearance)")), next.news().toString());
    }

    private static Career playSeason(Career start) {
        Career career = start;
        while (career.season() == start.season()) {
            Advance advance = Worlds.QUICK.advance(career, UserEvents.NONE);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        return career;
    }

    private static LeaguePlayer young(LeaguePlayer player) {
        return new LeaguePlayer(player.id(), player.athlete(), 18, player.nationality(), player.overseas(),
                player.potential());
    }

    private static String name(List<LeaguePlayer> players, int id) {
        return players.stream().filter(p -> p.id() == id).findFirst().orElseThrow().name();
    }
}
