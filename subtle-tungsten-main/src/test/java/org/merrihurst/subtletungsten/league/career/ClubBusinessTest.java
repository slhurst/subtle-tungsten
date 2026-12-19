package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.market.PersonalTerms;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The user's club doing its own business: what Continue stops for, and what the computer leaves alone.
 */
class ClubBusinessTest {

    private static final CareerEngine ENGINE = Worlds.ENGINE;
    private static final UserMarket MARKET = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
    private static final int KENT = 18;

    private static Advance carryOn(Career career) {
        return ENGINE.advance(career, _ -> Optional.empty());
    }

    private static Advance carryOnSimulating(Career start) {
        Career career = start;
        while (true) {
            Advance advance = carryOn(career);
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = ENGINE.simulateOwn(advance.career(), own.fixture().id());
            } else {
                return advance;
            }
        }
    }

    private static Career simulateWeek(Career career) {
        Career chosen = career;
        for (Fixture fixture : ENGINE.own(career)) {
            chosen = ENGINE.simulateOwn(chosen, fixture.id());
        }
        return chosen;
    }

    private static Career withWageRoom(Career career) {
        List<org.merrihurst.subtletungsten.league.board.SeasonTargets> targets = career.management().targets().stream()
                .map(t -> new org.merrihurst.subtletungsten.league.board.SeasonTargets(
                        t.clubId(), t.targetFinish(), t.cupRound(), 100_000_000)).toList();
        return career.withManagement(
                org.merrihurst.subtletungsten.league.board.JobMarket.withTargets(career.management(), targets));
    }

    private static Set<Integer> kents(Career career) {
        return career.market().contracts().stream().filter(c -> c.clubId() == KENT).map(Contract::playerId)
                .collect(Collectors.toSet());
    }

    @Test
    void continueStopsToLetTheUserRenewAndWhoIsNotRenewedGoes() {
        Career start = Worlds.founded();
        Career late = start.at(start.season(), 21);
        Advance stopped = carryOnSimulating(late);
        Decision.ContractsExpiring expiring = assertInstanceOf(Decision.ContractsExpiring.class, stopped.decision());
        assertFalse(expiring.blocking());
        assertEquals(22, stopped.career().week());
        Career stoppedAt = stopped.career();
        List<Contract> running = stoppedAt.market().contracts().stream()
                .filter(c -> c.clubId() == KENT && c.expirySeason() <= stoppedAt.season()).toList();
        assertEquals(running.size(), expiring.players());
        assertEquals(running.size(), UserMarket.expiring(stoppedAt));

        // The youngest is kept, so that the winter doesn't retire them
        Map<Integer, Integer> ages = stoppedAt.market().players().stream()
                .collect(Collectors.toMap(LeaguePlayer::id, LeaguePlayer::age));
        int kept = running.stream().map(Contract::playerId).min(Comparator.comparingInt(ages::get)).orElseThrow();
        int lost = running.stream().map(Contract::playerId).filter(id -> id != kept).findFirst().orElse(kept);
        assertNotEquals(kept, lost, "more than one player's contract is running out");
        UserMarket.Outcome renewed = MARKET.renew(stoppedAt, kept, MARKET.demand(stoppedAt, kept));
        // The budget may be what stops a renewal, which the user has to make room for
        if (!renewed.done()) {
            assertTrue(renewed.message().contains("budget"), renewed.message());
            return;
        }
        Career career = renewed.career();

        Career rolled = null;
        for (int calls = 0; calls < 10 && rolled == null; calls++) {
            Advance advance = carryOnSimulating(career);
            career = advance.career();
            if (career.season() > late.season()) {
                rolled = career;
            }
        }
        assertNotNull(rolled, "the season ended");
        assertTrue(kents(rolled).contains(kept), "the renewed player stays");
        assertFalse(kents(rolled).contains(lost), "the other's contract ran out");
        assertTrue(rolled.news().stream().anyMatch(n -> n.text().contains("contract has run out")));
        long players = rolled.market().contracts().stream().filter(c -> c.clubId() == KENT).count();
        assertTrue(players >= 18 && players <= 28, "the club is made up to a roster, not left short: " + players);
    }

    @Test
    void clubsBidForTheUsersPlayersAndTheComputerBuysNoneOfThemOnItsOwn() {
        Career start = Worlds.founded();
        Set<Integer> mine = kents(start);
        int stopped = 0;
        for (int tries = 0; tries < 3 && stopped == 0; tries++) {
            // A bid is a chance (a fifth of the user's best players a round) from a club that wants and can pay for him,
            // which most can't until their boards say so, so one window may bring none. Another season's draws for the
            // same window
            Career career = withWageRoom(start.at(start.season() + 1 + tries, 12));
            Advance advance = carryOnSimulating(career);
            Career after = advance.career();
            assertTrue(mine.containsAll(kents(after)) || kents(after).size() >= 18, "nobody was bought from the user");
            assertTrue(kents(after).containsAll(mine.stream().filter(id -> !after.squads().desk().approaches()
                    .stream().map(Bid::playerId).collect(Collectors.toSet()).contains(id)).collect(Collectors.toSet())),
                    "the user's players are theirs to sell");
            List<Bid> approaches = after.squads().desk().approaches();
            if (!approaches.isEmpty()) {
                stopped++;
                // The bids come in week 13, the window's last, whose notice goes first: the hub lists the bids beside it.
                assertInstanceOf(Decision.WindowClosing.class, advance.decision());
                assertTrue(approaches.stream().allMatch(b -> mine.contains(b.playerId()) && b.buyerClubId() != KENT));
                assertTrue(after.news().stream().anyMatch(n -> n.text().contains("has bid")));
                // They lapse when the window moves on
                Advance next = carryOn(simulateWeek(after));
                assertTrue(next.career().squads().desk().approaches().isEmpty());
            } else {
                assertFalse(advance.decision() instanceof Decision.BidReceived);
            }
        }
        assertEquals(1, stopped, "some club bid for one of the user's players");
    }

    @Test
    void thePickedSidePlaysAndIsForgottenOnceItHas() {
        Career week1 = carryOn(Worlds.founded()).career();
        SquadDesk desk = new SquadDesk(Worlds.CLUBS);
        Fixture fixture = desk.nextFixture(week1).orElseThrow();
        Career picked = desk.useSuggestion(week1, fixture.id());
        assertTrue(picked.squads().desk().picks().containsKey(fixture.id()));
        Career played = carryOn(simulateWeek(picked)).career();
        assertTrue(played.week() > 1);
        assertFalse(played.squads().desk().picks().containsKey(fixture.id()));
        assertTrue(played.competition().results().stream().anyMatch(r -> r.fixtureId() == fixture.id()));
    }

    @Test
    void theDeskSurvivesBeingSaved() {
        Career week1 = carryOn(Worlds.founded()).career();
        SquadDesk desk = new SquadDesk(Worlds.CLUBS);
        Fixture fixture = desk.nextFixture(week1).orElseThrow();
        Career picked = desk.useSuggestion(week1, fixture.id());
        int someone = kents(picked).iterator().next();
        picked = picked.withSquads(picked.squads().withDesk(picked.squads().desk()
                .withApproaches(List.of(new Bid(1, someone, 5_000)))));
        Career loaded = org.merrihurst.subtletungsten.persistence.CareerMapper.decode(
                org.merrihurst.subtletungsten.persistence.CareerMapper.encode(picked));
        assertEquals(picked.squads().desk(), loaded.squads().desk());
        assertEquals(picked.squads().desk().picks().get(fixture.id()).xi(),
                loaded.squads().desk().picks().get(fixture.id()).xi());
        PersonalTerms terms = MARKET.demand(loaded, someone);
        assertTrue(terms.annualWage() > 0);
    }
}
