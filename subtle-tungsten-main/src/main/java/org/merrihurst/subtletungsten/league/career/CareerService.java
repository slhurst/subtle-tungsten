package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * What a client does with their career: start one, continue it, and play or simulate their own fixtures. Each call is
 * one change to the client's career under its lock, and is saved before it returns.
 */
@Component
public class CareerService {

    private final CareerRepository careers;
    private final CareerEngine engine;
    private final MatchService matches;

    public CareerService(CareerRepository careers, CareerEngine engine, MatchService matches) {
        this.careers = careers;
        this.engine = engine;
        this.matches = matches;
    }

    /**
     * Starts a career, which replaces any the client has. A few seconds' work, done before the client's lock is taken.
     *
     * @param club the club to manage, or empty to start as an unknown manager with a National League club
     */
    public void start(UUID clientId, String userName, OptionalInt club, long seed) {
        careers.start(clientId, engine.found(userName, club, seed));
    }

    public Optional<Career> career(UUID clientId) {
        return careers.get(clientId);
    }

    public boolean unsaved(UUID clientId) {
        return careers.unsaved(clientId);
    }

    /**
     * Moves the world on until the next thing the user must decide, or has arrived at.
     *
     * @throws IllegalStateException if the client has no career
     */
    public Decision continueCareer(UUID clientId) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            Advance advance = engine.advance(career, matchId -> match(clientId, matchId));
            return new Change<>(advance.career(), advance.played(), advance.decision());
        });
    }

    /**
     * @return what the world is waiting for, if it's waiting for the user
     */
    public Optional<Decision> pending(UUID clientId) {
        return careers.update(clientId, current -> {
            Optional<Decision> pending = current.flatMap(career ->
                    engine.pending(career, matchId -> match(clientId, matchId)));
            return Change.unchanged(pending);
        });
    }

    /**
     * Starts the match for one of the user's fixtures this week, which the existing match pages play. Asking again
     * gives the same match.
     *
     * @return the match's id
     */
    public long playOwn(UUID clientId, long fixtureId) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            Optional<OwnFixture> existing = career.own().stream()
                    .filter(o -> o.fixtureId() == fixtureId && !o.isSimulated()).findFirst();
            if (existing.isPresent()) {
                return Change.unchanged(existing.get().matchId());
            }
            CareerEngine.OwnMatch prepared = engine.prepareOwn(career, fixtureId);
            UUID token = UUID.nameUUIDFromBytes(("career " + career.seed() + " fixture " + fixtureId)
                    .getBytes(StandardCharsets.UTF_8));
            Match match = matches.createMatch(clientId, token, prepared.playerTeam(), prepared.opposition(),
                    prepared.type());
            return Change.of(engine.linked(career, prepared, match.id()), match.id());
        });
    }

    /**
     * Has one of the user's fixtures this week played for them, instead of playing it.
     */
    public void simulateOwn(UUID clientId, long fixtureId) {
        careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            return Change.of(engine.simulateOwn(career, fixtureId), null);
        });
    }

    public void apply(UUID clientId, int clubId) {
        change(clientId, career -> engine.apply(career, clubId));
    }

    public void accept(UUID clientId, int clubId) {
        change(clientId, career -> engine.accept(career, clubId));
    }

    public void resign(UUID clientId) {
        change(clientId, engine::resign);
    }

    private void change(UUID clientId, UnaryOperator<Career> change) {
        careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            return Change.of(change.apply(career), null);
        });
    }

    private Optional<Match> match(UUID clientId, long matchId) {
        try {
            return Optional.of(matches.match(clientId, matchId));
        } catch (MatchService.RequestRefused e) {
            return Optional.empty();
        }
    }
}
