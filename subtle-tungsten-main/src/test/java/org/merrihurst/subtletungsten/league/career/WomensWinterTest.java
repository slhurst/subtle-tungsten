package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class WomensWinterTest {

    @Test
    void theWomenAreAYearOlderAndSomeHaveRetired() {
        Career before = Worlds.endOfFirstSeason();
        Career after = Worlds.afterFirstSeason();
        Map<Integer, LeaguePlayer> now = after.women().players()
                .collect(Collectors.toMap(LeaguePlayer::id, Function.identity()));
        List<LeaguePlayer> pyramid = before.women().market().players();
        long retired = pyramid.stream().filter(p -> !now.containsKey(p.id())).count();
        assertTrue(retired > 0, "some retire");
        assertTrue(retired < pyramid.size() / 5, retired + " retired");
        pyramid.stream().filter(p -> now.containsKey(p.id()))
                .forEach(p -> assertEquals(p.age() + 1, now.get(p.id()).age(), p.name()));
        // A player is equal to another by name, so it's her ratings that show she's changed
        assertTrue(pyramid.stream().filter(p -> now.containsKey(p.id()))
                .anyMatch(p -> !Cricketer.player(p).battingAttributes().equals(Cricketer.player(now.get(p.id())).battingAttributes())),
                "some develop");
        // The sides outside the pyramid stand still, as the men's amateurs do
        assertEquals(before.women().outside(), after.women().outside());
    }

    @Test
    void contractsRunOutAndEverySideHasASquadForTheNewSeason() {
        Career before = Worlds.endOfFirstSeason();
        Career after = Worlds.afterFirstSeason();
        assertEquals(after.season(), after.women().market().season());
        assertTrue(after.women().market().contracts().stream().allMatch(c -> c.expirySeason() >= after.season()));
        assertTrue(before.women().market().contracts().stream().anyMatch(c -> c.expirySeason() < after.season()),
                "some contracts ran out");
        Map<Integer, Long> squads = after.women().market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId, Collectors.counting()));
        after.women().divisions().keySet().forEach(side ->
                assertTrue(squads.getOrDefault(side, 0L) >= MarketRules.MIN_ROSTER, side + " has a squad"));
        // Only the pyramid's sides sign anyone
        assertEquals(after.women().divisions().keySet(), squads.keySet());
    }

    @Test
    void theNewWomenAreWomenWithIdsAndNamesOfTheirOwn() {
        Career before = Worlds.endOfFirstSeason();
        Career after = Worlds.afterFirstSeason();
        Set<Integer> known = new HashSet<>();
        before.women().players().forEach(p -> known.add(p.id()));
        before.squads().academy().players().forEach(p -> known.add(p.id()));
        List<LeaguePlayer> women = Stream.concat(after.women().players(), after.squads().academy().players()
                .filter(p -> p.category() == Category.WOMEN)).toList();
        List<LeaguePlayer> made = women.stream().filter(p -> !known.contains(p.id())).toList();
        assertFalse(made.isEmpty(), "stopgaps and youngsters are made");
        assertTrue(made.stream().allMatch(p -> p.category() == Category.WOMEN));
        assertTrue(made.stream().allMatch(p -> p.id() >= Women.FIRST_PLAYER_ID));
        // Nobody shares an id or a name with anyone, of either game
        List<LeaguePlayer> everyone = Stream.of(after.market().players().stream(), women.stream(),
                after.squads().academy().players().filter(p -> p.category() == Category.MEN)).flatMap(s -> s).toList();
        assertEquals(everyone.size(), everyone.stream().map(LeaguePlayer::id).distinct().count());
        assertEquals(everyone.size(), everyone.stream().map(p -> p.name()).distinct().count());
        // The men's newcomers are numbered as they would be without the women
        assertTrue(after.market().players().stream().allMatch(p -> p.id() < Women.FIRST_PLAYER_ID));
    }

    @Test
    void womensSidesOfClubsWithAcademiesHaveThemAndTownClubsDoNot() {
        Career after = Worlds.afterFirstSeason();
        Set<Integer> academies = after.squads().academy().clubs().keySet().stream()
                .filter(id -> ClubIds.categoryOf(id) == Category.WOMEN).collect(Collectors.toSet());
        assertFalse(academies.isEmpty());
        for (int side : after.women().divisions().keySet()) {
            boolean town = Worlds.CLUBS.club(ClubIds.clubOf(side)).kind() == ClubKind.TOWN;
            assertEquals(!town, academies.contains(side), side + " has an academy unless a town club's");
        }
        assertTrue(academies.stream().flatMap(side -> after.squads().academy().of(side).stream())
                .allMatch(p -> p.category() == Category.WOMEN));
    }

    @Test
    void everyRoundOfAWeekHasAGeneratorOfItsOwn() {
        assertNotEquals(WomensWinter.round(0, Rollover.PRE_SEASON_ROUNDS), WomensWinter.round(1, 0));
        assertThrows(IllegalArgumentException.class, () -> WomensWinter.round(1, 10));
    }
}
