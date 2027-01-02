package org.merrihurst.career;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.board.JobMarket;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.PersonalTerms;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Who of the user's part-timers is at work for a fixture, which is nobody's business but theirs: what the club does
 * with the rest of its squad changes nothing about it, before the fixture's match is made or after.
 */
class AtWorkTest {

    private static final UserMarket MARKET = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
    private static final SquadDesk DESK = new SquadDesk(Worlds.CLUBS);

    private Career career;
    private int me;
    private Fixture fixture;

    /** The user's club with day jobs all round and money to spend, at its first fixture with somebody at work. */
    @BeforeEach
    void partTimersAtAFixture() {
        Career founded = Worlds.founded();
        me = founded.userClub().orElseThrow();
        List<SeasonTargets> targets = founded.management().targets().stream()
                .map(t -> new SeasonTargets(t.clubId(), t.targetFinish(), t.cupRound(), 100_000_000)).toList();
        career = founded.withManagement(JobMarket.withTargets(founded.management(), targets))
                .withMarket(founded.market().withContracts(founded.market().contracts().stream()
                        .map(c -> c.clubId() == me ? new Contract(c.playerId(), me, c.annualWage(), c.expirySeason(),
                                false) : c).toList()));
        for (int stops = 0; stops < 40; stops++) {
            career = Worlds.QUICK.advance(career, UserEvents.NONE).career();
            List<Fixture> own = Worlds.QUICK.own(career);
            if (!own.isEmpty()) {
                fixture = own.getFirst();
                if (free(career).containsValue(false)) {
                    return;
                }
            }
            for (Fixture each : own) {
                career = Worlds.QUICK.simulateOwn(career, each.id());
            }
        }
        fail("nobody was ever at work");
    }

    /** As the team sheet, the selectors and the match have it. */
    private Map<Integer, Boolean> free(Career of) {
        return DESK.candidates(of, fixture).stream().collect(Collectors.toMap(c -> c.player().id(),
                Candidate::available));
    }

    /** As the squad page has it. */
    private static Map<Integer, Boolean> onSquadPage(Career of) {
        return DESK.squad(of).rows().stream().collect(Collectors.toMap(r -> r.player().id(),
                SquadDesk.Row::available));
    }

    private Set<Integer> squad(Career of) {
        return new HashSet<>(free(of).keySet());
    }

    /** Does each of the business that can be done, and expects it to change nobody else's day. */
    private void changesNobodyElses(Career before, Set<Integer> players, IntFunction<UserMarket.Outcome> business) {
        Map<Integer, Boolean> was = free(before);
        int done = 0;
        for (int id : players.stream().sorted().toList()) {
            UserMarket.Outcome outcome = business.apply(id);
            if (!outcome.done()) {
                continue;
            }
            done++;
            Map<Integer, Boolean> is = free(outcome.career());
            was.forEach((other, free) -> {
                if (other != id) {
                    assertEquals(free, is.get(other), other + " after business with " + id);
                }
            });
            assertEquals(is, onSquadPage(outcome.career()), "the squad page agrees");
        }
        assertTrue(done > 0, "some business was done");
    }

    private void businessChangesNobodyElses(Career before) {
        changesNobodyElses(before, squad(before), id -> MARKET.release(before, id));
        changesNobodyElses(before, squad(before), id -> MARKET.renew(before, id, MARKET.demand(before, id)));
        // Released first, so that there's room, and back again as somebody signed
        int gone = squad(before).stream().sorted().filter(id -> MARKET.release(before, id).done()).findFirst()
                .orElseThrow();
        Career room = MARKET.release(before, gone).career();
        Set<Integer> unattached = MarketBook.open(room.market(), CricketSport.SQUADS, room.week()).freeAgents().stream()
                .map(LeaguePlayer::id).sorted().limit(40).collect(Collectors.toSet());
        changesNobodyElses(room, unattached, id -> {
            PersonalTerms asked = MARKET.demand(room, id);
            return MARKET.offer(room, id, 0, asked);
        });
    }

    @Test
    void businessBeforeTheMatchIsMadeChangesNobodyElsesDay() {
        businessChangesNobodyElses(career);
    }

    @Test
    void norDoesBusinessOnceItIsMade() {
        Career linked = Worlds.QUICK.linked(career, Worlds.own(Worlds.QUICK).prepare(career, fixture.id()).link(), 7);
        businessChangesNobodyElses(linked);
        Set<Integer> ready = linked.own().getFirst().ready();
        free(linked).forEach((id, free) -> assertTrue(free || !ready.contains(id), "kept with the fixture"));
    }

    @Test
    void theOrderOfTheContractsDoesntMatter() {
        Career reversed = career.withMarket(career.market().withContracts(career.market().contracts().reversed()));
        assertEquals(free(career), free(reversed));
    }

    @Test
    void aPlayerWhoTurnsProfessionalIsFreeAtOnce() {
        int id = free(career).entrySet().stream().filter(e -> !e.getValue()).map(Map.Entry::getKey).sorted()
                .findFirst().orElseThrow();
        Career pro = career.withMarket(career.market().withContracts(career.market().contracts().stream()
                .map(c -> c.playerId() == id ? new Contract(id, me, c.annualWage(), c.expirySeason(), true) : c)
                .toList()));
        assertEquals(Optional.of(true), Optional.ofNullable(free(pro).get(id)));
    }
}
