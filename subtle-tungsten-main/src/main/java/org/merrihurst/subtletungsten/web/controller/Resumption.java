package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

/**
 * Where the main menu's Resume takes the user. A career is what there is to carry on with, so it's the career's match
 * if the career is waiting on one, and otherwise its hub. Only a client without a career resumes a match of its own:
 * the newest one still in progress, as that's the one most likely to be wanted.
 */
@Component
public class Resumption {

    private final CareerService careers;
    private final MatchService matches;
    private final ClubRepository clubs;

    public Resumption(CareerService careers, MatchService matches, ClubRepository clubs) {
        this.careers = careers;
        this.matches = matches;
        this.clubs = clubs;
    }

    /**
     * Somewhere to resume.
     *
     * @param href   what it is, to go to
     * @param what   what's there, for the menu to say
     * @param career whether it's the client's career or its match, which the menu then shows as the career
     */
    public record Target(String href, String what, boolean career) {
    }

    /**
     * @return where the client would carry on, or empty if there's nothing in progress
     */
    public Optional<Target> of(UUID clientId) {
        Optional<Career> found = careers.career(clientId);
        if (found.isPresent()) {
            Career career = found.get();
            Clubs names = new Clubs(clubs, career);
            // The career is immutable, so it can still be read after pending has let go of its lock
            Optional<Decision> pending = careers.pending(clientId);
            if (pending.isPresent() && pending.get() instanceof Decision.AwaitingMatch awaiting) {
                return Optional.of(new Target("/match?matchId=" + awaiting.matchId(),
                        "Your match: " + names.describe(awaiting.fixture()), true));
            }
            String who = career.userClub().isPresent() ? names.club(career.userClub().getAsInt()).name()
                    : career.userName() + ", without a club";
            return Optional.of(new Target("/career", who + " · " + CareerPages.when(career), true));
        }
        return matches.matches(clientId).stream()
                .filter(m -> !m.isComplete())
                .max(Comparator.comparingLong(Match::id))
                .map(m -> new Target("/match?matchId=" + m.id(),
                        m.playerTeam().name() + " v " + m.opposingTeam().name(), false));
    }
}
