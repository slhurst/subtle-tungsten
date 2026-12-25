package org.merrihurst.subtletungsten.service;

import org.merrihurst.career.Advance;
import org.merrihurst.career.Career;
import org.merrihurst.career.CareerEngine;
import org.merrihurst.career.Decision;
import org.merrihurst.career.OwnFixture;
import org.merrihurst.career.UserEvents;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.league.cricket.FixtureStakes;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.UnaryOperator;

/**
 * What a client does with their career: start one, continue it, and play or simulate their own fixtures. Each call is
 * one change to the client's career under its lock, and is saved before it returns.
 */
@Component
public class CareerService {

    /**
     * How many careers may be founded at once. Founding is a few seconds of CPU and a lot of memory, so a burst of
     * clients starting careers shouldn't be able to take the server down.
     */
    static final int MAX_FOUNDING = 2;

    /**
     * Thrown when {@link #MAX_FOUNDING} careers are already being founded.
     */
    public static final class Busy extends RuntimeException {
        public Busy() {
            super("Too many careers are being started at the moment; try again in a few seconds");
        }
    }

    /**
     * Thrown when the client has a career and hasn't agreed to replace it.
     */
    public static final class CareerExists extends RuntimeException {
        public CareerExists() {
            super("You already have a career; confirm that starting another replaces it");
        }
    }

    private final Semaphore founding;
    private final CareerRepository careers;
    private final CareerEngine engine;
    private final MatchService matches;
    private final MatchSetup setup;
    private final OwnMatches own;

    @Autowired
    public CareerService(CareerRepository careers, CareerEngine engine, MatchService matches, MatchSetup setup,
                         OwnMatches own) {
        this(careers, engine, matches, setup, own, MAX_FOUNDING);
    }

    CareerService(CareerRepository careers, CareerEngine engine, MatchService matches, MatchSetup setup,
                  OwnMatches own, int maxFounding) {
        this.own = own;
        this.founding = new Semaphore(maxFounding);
        this.careers = careers;
        this.engine = engine;
        this.matches = matches;
        this.setup = setup;
    }

    /**
     * Starts a career, replacing the client's own if they have one and {@code replace} says they may. A few seconds'
     * work, done before the client's lock is taken, but whether there's a career to replace is settled under it, so
     * that requests racing to start can't both succeed.
     *
     * @param club the club to manage, or empty to start as an unknown manager with a National League club
     * @throws CareerExists if the client has a career and {@code replace} is false
     * @throws Busy         if too many are being founded already
     */
    public void start(UUID clientId, String userName, OptionalInt club, long seed, boolean replace) {
        start(clientId, userName, club, seed, replace, Difficulty.NORMAL);
    }

    /**
     * As {@link #start(UUID, String, OptionalInt, long, boolean)}, with the computer as hard to beat as
     * {@code difficulty} says. The world founded is the same at every difficulty.
     */
    public void start(UUID clientId, String userName, OptionalInt club, long seed, boolean replace,
                      Difficulty difficulty) {
        if (!replace && careers.has(clientId)) {
            throw new CareerExists();
        }
        if (!founding.tryAcquire()) {
            throw new Busy();
        }
        Career founded;
        try {
            founded = engine.found(userName, club, seed);
        } finally {
            founding.release();
        }
        if (!careers.start(clientId, founded.withDifficulty(difficulty).withId(UUID.randomUUID()), replace)) {
            throw new CareerExists();
        }
    }

    /**
     * @return whether the client's saved career is from an older version of the app, which can't carry it on
     */
    public boolean outdated(UUID clientId) {
        return careers.outdated(clientId);
    }

    public Optional<Career> career(UUID clientId) {
        return careers.get(clientId);
    }

    /**
     * @return a fixture's full result, with its players' figures and its inningses' best batting and bowling, which a
     * career's snapshot leaves out. Empty if it hasn't been played, or was never stored, as when the store keeps nothing
     */
    public Optional<FixtureResult> fullResult(UUID clientId, long fixtureId) {
        return careers.result(clientId, fixtureId);
    }

    /**
     * @return whether the match is one the client's career is playing for them, which its pages lead back to
     */
    public boolean playsInCareer(UUID clientId, long matchId) {
        long settled = settledBy(clientId, matchId);
        return career(clientId).stream().flatMap(c -> c.own().stream())
                .anyMatch(o -> !o.isSimulated() && o.matchId() == settled);
    }

    /**
     * @return what the match is in the career, for its scoreboard to say: its competition, and what rides on it if it
     * can decide a title, promotion or relegation. Empty if it isn't one of the career's matches being played
     */
    public Optional<String> matchContext(UUID clientId, long matchId) {
        long settled = settledBy(clientId, matchId);
        return career(clientId).flatMap(career -> career.own().stream()
                .filter(o -> !o.isSimulated() && o.matchId() == settled).findFirst()
                .flatMap(own -> career.competition().fixtures().stream()
                        .filter(f -> f.id() == own.fixtureId()).findFirst())
                .map(fixture -> context(career, fixture)));
    }

    /**
     * @return the match a super over settles, which is the one the career knows, or the match itself if it isn't one
     */
    private long settledBy(UUID clientId, long matchId) {
        return match(clientId, matchId).filter(Match::isSuperOver).map(m -> m.superOver().matchId()).orElse(matchId);
    }

    static String context(Career career, Fixture fixture) {
        if (fixture.isCup()) {
            return "The Cup · " + career.sport().structure().cupRoundLabel(fixture.cupRound());
        }
        Stakes stakes = FixtureStakes.of(career, fixture);
        String riding = stakes.equals(FixtureStakes.TITLE) ? " · the title in reach"
                : stakes.equals(FixtureStakes.PROMOTION_OR_RELEGATION) ? " · promotion or relegation at stake" : "";
        return fixture.division().label() + riding;
    }

    public boolean unsaved(UUID clientId) {
        return careers.unsaved(clientId);
    }

    /**
     * Moves the world on until the next thing the user must decide, or has arrived at, playing every week in between.
     *
     * @throws IllegalStateException if the client has no career
     */
    public Decision continueCareer(UUID clientId) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            return advance(clientId, career);
        });
    }

    /**
     * Advances the career, and if it stops at one of the user's fixtures plays the rest of that week too, so that every
     * page shows the week's other results at once rather than waiting for the week to end. It's what ending the week
     * would play anyway, so it costs the user no more time, and nothing is left running once the call returns.
     */
    private Change<Decision> advance(UUID clientId, Career career) {
        Advance advance = engine.advance(career, seen(clientId));
        return new Change<>(engine.decidedAhead(advance.career()), advance.played(), advance.decision());
    }

    /**
     * @return what the world is waiting for, if it's waiting for the user
     */
    public Optional<Decision> pending(UUID clientId) {
        Optional<Decision> decision = careers.update(clientId, current -> {
            if (current.isEmpty()) {
                return Change.unchanged(Optional.empty());
            }
            UserEvents seen = seen(clientId);
            Career career = engine.withReserveDays(current.get(), seen);
            Optional<Decision> pending = engine.pending(career, seen);
            // A washout is saved as soon as it's seen, so that picking the side shows the reserve day's weather
            return career == current.get() ? Change.unchanged(pending) : Change.of(career, pending);
        });
        return decision;
    }

    /**
     * Starts the match for one of the user's fixtures this week, which the existing match pages play. Asking again
     * gives the same match.
     *
     * @return the match's id
     */
    public long playOwn(UUID clientId, long fixtureId) {
        long started = careers.update(clientId, current -> {
            Career career = engine.withReserveDays(
                    current.orElseThrow(() -> new IllegalStateException("There's no career")),
                    seen(clientId));
            Optional<OwnFixture> existing = career.own().stream()
                    .filter(o -> o.fixtureId() == fixtureId && !o.isSimulated() && !o.awaitsReserveDay())
                    .findFirst();
            if (existing.isPresent()) {
                return Change.unchanged(existing.get().matchId());
            }
            // A career saved before careers had ids gets one now
            Career identified = career.id() == null ? career.withId(UUID.randomUUID()) : career;
            OwnMatches.OwnMatch prepared = own.prepare(identified, fixtureId);
            UUID token = tokenFor(identified, fixtureId);
            if (engine.isReserveDay(identified, fixtureId)) {
                // The reserve day is another match
                token = UUID.nameUUIDFromBytes((token + " reserve day").getBytes(StandardCharsets.UTF_8));
            }
            Match match = setup.createLeagueMatch(clientId, token, prepared.playerTeam(), prepared.opposition(),
                    prepared.type(), prepared.weather(), prepared.surface(), prepared.coin(), prepared.fitness(),
                    prepared.ground(), identified.userCategory(), prepared.reserves());
            // Before anyone can toss for it: the client isn't told of the match until this call, under the career's
            // lock, returns
            setup.setDifficulty(clientId, match.id(), identified.difficulty());
            if (prepared.dayNight()) {
                setup.makeDayNight(clientId, match.id());
            }
            if (prepared.fixture().isCup()) {
                setup.setTieBreak(clientId, match.id(), TieBreak.Rule.MUST_BE_SETTLED);
            }
            return Change.of(engine.linked(identified, prepared.link(), match.id()), match.id());
        });
        return started;
    }

    /**
     * @return whether the user's fixture this week can't be played, as either side has too few players, so that the team
     * sheet, which says so, is the way on rather than its match
     */
    public boolean conceded(UUID clientId, long fixtureId) {
        return career(clientId).filter(c -> c.own().stream().noneMatch(o -> o.fixtureId() == fixtureId))
                .map(c -> own.conceded(c, engine.requireOwn(c, fixtureId)).isPresent()).orElse(false);
    }

    /**
     * @return what identifies the match of a fixture of this career, so that asking again finds it, but another career
     * of the same seed never does
     */
    public static UUID tokenFor(Career career, long fixtureId) {
        // The career's own id, as another career of the same seed has the same fixture ids
        return UUID.nameUUIDFromBytes(("career " + career.seed() + " " + career.id() + " fixture " + fixtureId)
                .getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Has one of the user's fixtures this week played for them, instead of playing it, and carries on as Continue does,
     * so that the hub shows how it went beside whatever comes next, with no step between. A match that is tied and only
     * waits for its super over keeps its score, and just the super over is played for them.
     *
     * @return why the world stopped: one of the user's fixtures if another this week needs them, otherwise the next
     * thing Continue would stop at
     */
    public Decision simulateOwn(UUID clientId, long fixtureId) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            Optional<OwnFixture> tied = career.own().stream()
                    .filter(o -> o.fixtureId() == fixtureId && superOverAwaited(clientId, o)).findFirst();
            if (tied.isPresent()) {
                setup.playSuperOversOut(clientId, tied.get().matchId());
                return advance(clientId, career);
            }
            return advance(clientId, engine.simulateOwn(career, fixtureId));
        });
    }

    /**
     * @return whether one of the career's matches is tied and waits for its super over
     */
    public boolean superOverAwaited(UUID clientId, long matchId) {
        return match(clientId, matchId).filter(Match::isComplete)
                .map(match -> matches.superOvers(clientId, matchId).awaited()).orElse(false);
    }

    private boolean superOverAwaited(UUID clientId, OwnFixture own) {
        return !own.isSimulated() && !own.awaitsReserveDay() && superOverAwaited(clientId, own.matchId());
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

    /**
     * Makes the computer harder or easier to beat from here on. A match already tossed for keeps the difficulty it
     * had, as do the other clubs' business and results so far.
     */
    public void setDifficulty(UUID clientId, Difficulty difficulty) {
        change(clientId, career -> career.withDifficulty(difficulty));
    }

    private void change(UUID clientId, UnaryOperator<Career> change) {
        careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            return Change.of(change.apply(career), null);
        });
    }

    private UserEvents seen(UUID clientId) {
        return own.seen(matchId -> match(clientId, matchId), match -> matches.superOvers(clientId, match.id()));
    }

    private Optional<Match> match(UUID clientId, long matchId) {
        try {
            return Optional.of(matches.match(clientId, matchId));
        } catch (MatchService.RequestRefused e) {
            return Optional.empty();
        }
    }
}
