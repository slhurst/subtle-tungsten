package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Development;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The winters hand each player's season to {@link Development} as two counts side by side, appearances and fixtures
 * captained, which would be easy to swap. A captain who made no appearances that counted but captained a full season
 * grows only if the captaincy count reaches it.
 */
class CaptaincyWinterTest {

    private static final int FULL_SEASON = 24;

    /**
     * @return a young player under contract, who can neither retire nor drift out of the game this winter, with room
     * to grow as a captain
     */
    private static LeaguePlayer captain(List<LeaguePlayer> players, List<Contract> contracts) {
        Set<Integer> signed = contracts.stream().map(Contract::playerId).collect(Collectors.toSet());
        return players.stream().filter(p -> signed.contains(p.id()) && p.age() <= 22
                        && Cricketer.player(p).captaincy().management() < 70 && Cricketer.player(p).captaincy().tactics() < 70)
                .findFirst().orElseThrow();
    }

    private static Career captaining(Career career, LeaguePlayer captain) {
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        conditions.put(captain.id(), new PlayerCondition(0, 0, 0, 0, 0, FULL_SEASON));
        return career.withSquads(career.squads().withConditions(conditions));
    }

    private static CaptaincyAttributes after(List<LeaguePlayer> players, LeaguePlayer captain) {
        return Cricketer.player(players.stream().filter(p -> p.id() == captain.id()).findFirst().orElseThrow()).captaincy();
    }

    @Test
    void theMensWinterBringsOnASeasonsCaptain() {
        Career season = Worlds.endOfFirstSeason();
        LeaguePlayer captain = captain(season.market().players(), season.market().contracts());
        Career career = captaining(season, captain);

        Career wintered = RolloverWinter.develop(career, new Clubs(Worlds.CLUBS, career), Map.of(), Worlds.MODEL).career();

        CaptaincyAttributes before = Cricketer.player(captain).captaincy();
        assertNotEquals(before, after(wintered.market().players(), captain));
        assertEquals(Development.captaincy(before, FULL_SEASON), after(wintered.market().players(), captain));
    }

    @Test
    void theWomensWinterBringsOnASeasonsCaptain() {
        Career season = Worlds.endOfFirstSeason();
        LeaguePlayer captain = captain(season.women().market().players(), season.women().market().contracts());
        Career career = captaining(season, captain);

        Career wintered = WomensWinter.develop(career, Map.of(), Worlds.CLUBS, Worlds.MODEL, new ArrayList<>());

        CaptaincyAttributes before = Cricketer.player(captain).captaincy();
        assertNotEquals(before, after(wintered.women().market().players(), captain));
        assertEquals(Development.captaincy(before, FULL_SEASON), after(wintered.women().market().players(), captain));
    }
}
