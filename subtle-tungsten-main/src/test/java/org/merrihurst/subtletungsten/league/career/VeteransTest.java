package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Retirements over the years: that they're told, and that no club is left unable to field a side by them.
 */
class VeteransTest {

    private static Career playSeason(Career start) {
        Career career = start;
        while (career.season() == start.season()) {
            Advance advance = Worlds.QUICK.advance(career, _ -> Optional.empty());
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        return career;
    }

    @Test
    void theReviewNamesThoseWhoRetiredAndTheyAreGone() {
        Career next = Worlds.afterFirstSeason();
        SeasonReview review = next.competition().honours().getLast().review();
        assertFalse(review.retirements().isEmpty());
        List<String> names = next.market().players().stream().map(p -> p.name()).toList();
        assertTrue(review.retirements().stream().noneMatch(r -> names.contains(r.player())));
        assertTrue(review.retirements().stream().allMatch(r -> r.age() >= 31));
    }

    @Test
    void theUserIsToldOfTheirOwnPlayersRetiringAndFading() {
        Career held = Worlds.endOfFirstSeason();
        int club = held.userClub().orElseThrow();
        List<Integer> own = held.market().contracts().stream().filter(c -> c.clubId() == club)
                .map(Contract::playerId).sorted().limit(2).toList();
        List<LeaguePlayer> players = held.market().players().stream().map(p -> {
            // One beyond any age anybody plays to, and one fast bowler good enough not to give up yet
            if (p.id() == own.get(0)) {
                return aged(p, Cricketer.player(p), 50);
            }
            if (p.id() == own.get(1)) {
                return aged(p, Players.named(p.name()).batting(20)
                        .bowling(80, BowlingArm.RIGHT, BowlingStyle.FAST, 88).build(), 38);
            }
            return p;
        }).toList();
        MarketState market = held.market();
        Career aged = held.withMarket(new MarketState(market.season(), players, market.clubs(), market.contracts(),
                market.loans()));
        String retiring = players.stream().filter(p -> p.id() == own.get(0)).findFirst().orElseThrow().name();

        Career next = playSeason(aged);

        assertTrue(next.news().stream().anyMatch(n -> n.text().equals(retiring + " has retired, aged 51")),
                next.news().toString());
        assertTrue(next.competition().honours().getLast().review().retirements().stream()
                .anyMatch(r -> r.player().equals(retiring) && r.clubId() == club));
        // The fast bowler either faded or gave up, and either way the user hears of it
        String quick = players.stream().filter(p -> p.id() == own.get(1)).findFirst().orElseThrow().name();
        assertTrue(next.news().stream().anyMatch(n -> n.text().contains(quick)
                        && (n.text().contains("has retired") || n.text().startsWith("Age caught up"))),
                next.news().toString());
    }

    @Test
    void playersLongWithoutAClubGiveUpAndTheRestAreCounted() {
        Career held = Worlds.endOfFirstSeason();
        Set<Integer> signed = held.market().contracts().stream().map(Contract::playerId).collect(Collectors.toSet());
        List<Integer> free = held.market().players().stream().map(LeaguePlayer::id)
                .filter(id -> !signed.contains(id)).sorted().toList();
        assertFalse(free.isEmpty());
        int longUnsigned = free.getFirst();

        Career next = playSeason(held.withSquads(held.squads().withUnsigned(Map.of(longUnsigned, 3))));

        assertTrue(next.market().players().stream().noneMatch(p -> p.id() == longUnsigned));
        // The women's are counted with the men's, by player id
        Set<Integer> players = Stream.concat(next.market().players().stream(),
                next.women().market().players().stream()).map(LeaguePlayer::id).collect(Collectors.toSet());
        assertFalse(next.squads().unsigned().isEmpty());
        assertTrue(players.containsAll(next.squads().unsigned().keySet()));
    }

    private static LeaguePlayer aged(LeaguePlayer player, Player abilities, int age) {
        return new LeaguePlayer(player.id(), new Cricketer(abilities), age, player.nationality(), player.overseas(),
                player.potential());
    }

    @Slow
    @Test
    void everyClubStaysAbleToFieldASideAsItsPlayersRetire() {
        Career career = Worlds.afterFirstSeason();
        for (int season = 0; season < 8; season++) {
            career = playSeason(career);
            Map<Integer, LeaguePlayer> players = career.market().players().stream()
                    .collect(Collectors.toMap(LeaguePlayer::id, Function.identity()));
            for (int club : career.competition().divisions().keySet()) {
                List<LeaguePlayer> squad = career.market().contracts().stream().filter(c -> c.clubId() == club)
                        .map(c -> players.get(c.playerId())).toList();
                assertTrue(squad.size() >= MarketRules.MIN_ROSTER, "club " + club + " has " + squad.size());
                assertTrue(squad.stream().anyMatch(p -> Cricketer.player(p).wicketkeeper()), "no keeper at " + club);
            }
            assertEquals(0, career.market().players().stream().filter(p -> p.age() > 44).count());
        }
    }
}
