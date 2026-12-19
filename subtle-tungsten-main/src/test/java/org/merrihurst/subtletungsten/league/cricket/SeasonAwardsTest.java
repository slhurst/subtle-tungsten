package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.squad.Accolade;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SeasonAwardsTest {

    private static SeasonReview review() {
        return SeasonReview.of(Worlds.afterFirstSeason().competition().honours().getLast());
    }

    private static SeasonReview.DivisionAwards top() {
        return review().divisionAwards().stream().filter(a -> a.division() == CountyPyramid.ONE).findFirst().orElseThrow();
    }

    @Test
    void everyDivisionOfBothPyramidsHasItsAwards() {
        List<Division> awarded = java.util.stream.Stream.concat(review().divisionAwards().stream(),
                        SeasonReview.of(Worlds.afterFirstSeason().women().competition().honours().getLast()).divisionAwards()
                                .stream())
                .map(SeasonReview.DivisionAwards::division).toList();
        assertEquals(CountyPyramid.PYRAMID.divisions(), awarded);
    }

    @Test
    void theTeamOfTheSeasonIsElevenDifferentPlayers() {
        assertEquals(11, top().team().stream().map(SeasonReview.Winner::playerId).distinct().count());
    }

    @Test
    void theYoungPlayerIsYoung() {
        Career career = Worlds.endOfFirstSeason();
        int young = SeasonAwards.of(career).getFirst().young().playerId();
        assertTrue(career.market().players().stream().filter(p -> p.id() == young).findFirst().orElseThrow().age()
                <= SeasonAwards.YOUNG);
    }

    @Test
    void winnersKeepTheirAwardsAndAreThoughtMoreOf() {
        Career career = Worlds.endOfFirstSeason();
        List<SeasonReview.DivisionAwards> awards = SeasonAwards.of(career);
        int best = awards.getFirst().player().playerId();
        Career honoured = SeasonAwards.honour(career, awards);
        assertTrue(honoured.squads().accolades().get(best).stream()
                .anyMatch(a -> a.kind() == Accolade.Kind.PLAYER_OF_THE_SEASON && a.division() == CountyPyramid.ONE));
        LeaguePlayer player = honoured.market().players().stream().filter(p -> p.id() == best).findFirst()
                .orElseThrow();
        assertTrue(player.acclaim() >= SeasonAwards.PLAYER_ACCLAIM);
        // A winter with nothing more won halves it
        Career later = SeasonAwards.honour(honoured, List.of());
        assertEquals(player.acclaim() / 2, later.market().players().stream().filter(p -> p.id() == best)
                .findFirst().orElseThrow().acclaim());
    }

    @Test
    void matchesPlayedCountPlayersOfTheMatch() {
        Map<Integer, List<Accolade>> accolades = Worlds.endOfFirstSeason().squads().accolades();
        assertTrue(accolades.values().stream().flatMap(List::stream)
                .anyMatch(a -> a.kind() == Accolade.Kind.PLAYER_OF_THE_MATCH && a.count() > 1));
    }
}
