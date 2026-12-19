package org.merrihurst.subtletungsten.service;

import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.career.DressingRooms;
import org.merrihurst.subtletungsten.league.career.SavedFilter;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.market.PersonalTerms;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * What a client does with their club: picking its sides and doing its business in the transfer market. Each call is one
 * change to the client's career under its lock, saved before it returns. A call that leaves the career as it was saves
 * nothing.
 */
@Component
public class ClubService {

    private final CareerRepository careers;
    private final SquadDesk squad;
    private final UserMarket market;

    public ClubService(CareerRepository careers, SquadDesk squad, UserMarket market) {
        this.careers = careers;
        this.squad = squad;
        this.market = market;
    }

    // The side

    public void pick(UUID clientId, long fixtureId, List<Integer> batting, Set<Integer> reserves, int keeper) {
        pick(clientId, fixtureId, batting, reserves, keeper, null);
    }

    /**
     * @param captain the id of who captains, or {@code null} to leave it to the selectors
     */
    public void pick(UUID clientId, long fixtureId, List<Integer> batting, Set<Integer> reserves, int keeper,
                     Integer captain) {
        change(clientId, career -> squad.pick(career, fixtureId, batting, reserves, keeper, captain));
    }

    /**
     * @param playerId the club captain to appoint, or {@code null} to choose the captain fixture by fixture again
     * @throws IllegalArgumentException if they aren't one of the club's own players at the club, not out on loan
     */
    public void appointCaptain(UUID clientId, Integer playerId) {
        change(clientId, career -> squad.appoint(career, playerId));
    }

    public void useSuggestion(UUID clientId, long fixtureId) {
        change(clientId, career -> squad.useSuggestion(career, fixtureId));
    }

    public void clearPick(UUID clientId, long fixtureId) {
        change(clientId, career -> squad.clearPick(career, fixtureId));
    }

    // The board

    public UserMarket.Outcome askForWages(UUID clientId) {
        return act(clientId, market::askForWages);
    }

    // The market

    /**
     * @throws IllegalStateException if there are as many saved as there can be, and this isn't one of them
     */
    public void saveFilter(UUID clientId, SavedFilter filter) {
        change(clientId, career -> career.withSquads(career.squads().withDesk(
                career.squads().desk().withFilter(filter))));
    }

    public void deleteFilter(UUID clientId, String name) {
        change(clientId, career -> career.withSquads(career.squads().withDesk(
                career.squads().desk().withoutFilter(name))));
    }

    public UserMarket.Outcome offer(UUID clientId, int playerId, long fee, PersonalTerms terms) {
        return act(clientId, career -> market.offer(career, playerId, fee, terms));
    }

    public UserMarket.Outcome renew(UUID clientId, int playerId, PersonalTerms terms) {
        return act(clientId, career -> market.renew(career, playerId, terms));
    }

    public UserMarket.Outcome release(UUID clientId, int playerId) {
        return act(clientId, career -> market.release(career, playerId));
    }

    public UserMarket.Outcome borrow(UUID clientId, int playerId, int wageShare, long fee, int untilWeek,
                                     boolean recallable) {
        return act(clientId, career -> market.borrow(career, playerId, wageShare, fee, untilWeek, recallable));
    }

    public UserMarket.Outcome lendOut(UUID clientId, int playerId, int borrower, int wageShare, long fee,
                                      int untilWeek, boolean recallable) {
        return act(clientId, career -> market.lendOut(career, playerId, borrower, wageShare, fee, untilWeek,
                recallable));
    }

    public UserMarket.Outcome promote(UUID clientId, int playerId) {
        return act(clientId, career -> market.promote(career, playerId));
    }

    public UserMarket.Outcome letGo(UUID clientId, int playerId) {
        return act(clientId, career -> market.letGo(career, playerId));
    }

    public UserMarket.Outcome recall(UUID clientId, int playerId) {
        return act(clientId, career -> market.recall(career, playerId));
    }

    public UserMarket.Outcome accept(UUID clientId, int playerId) {
        return act(clientId, career -> market.accept(career, playerId));
    }

    public UserMarket.Outcome counter(UUID clientId, int playerId, long fee) {
        return act(clientId, career -> market.counter(career, playerId, fee));
    }

    public UserMarket.Outcome decline(UUID clientId, int playerId) {
        return act(clientId, career -> market.decline(career, playerId));
    }

    private UserMarket.Outcome act(UUID clientId, Function<Career, UserMarket.Outcome> action) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            // The user's side's business is done on the career as their side sees it, and put back
            Career seen = WomensSeason.forUser(career);
            UserMarket.Outcome outcome = action.apply(seen);
            // An offer turned down can still change the career: the player remembers how hard they were pushed. A
            // captain the business has taken from the club is forgotten there and then: this is one of
            // DressingRooms.forgetLeavers' three callers, with DressingRooms.afterWeek and Rollover.begin
            return outcome.career() != seen ? Change.of(DressingRooms.forgetLeavers(
                    WomensSeason.fromUser(career, outcome.career()), outcome.career()), outcome)
                    : Change.unchanged(outcome);
        });
    }

    private void change(UUID clientId, UnaryOperator<Career> change) {
        careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            return Change.of(WomensSeason.fromUser(career, change.apply(WomensSeason.forUser(career))), null);
        });
    }
}
