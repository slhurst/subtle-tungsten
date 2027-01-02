package org.merrihurst.subtletungsten.service;

import org.merrihurst.career.Career;
import org.merrihurst.career.OwnFixture;
import org.merrihurst.career.store.CareerStore.CareerStoreException;
import org.merrihurst.career.store.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.persistence.CareerFile.FiledMatch;
import org.merrihurst.subtletungsten.persistence.CareerFile;
import org.merrihurst.subtletungsten.persistence.CareerFileKey;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Downloads a client's career as a file and takes one back, as whoever uploads it: the career, the history of its
 * fixtures, and the matches the user's fixtures of the week are being played in.
 */
@Component
public class CareerFiles {

    /**
     * How many files may be made or read at once, as a long career's takes a good deal of memory.
     */
    static final int MAX_AT_ONCE = 2;

    /**
     * The match id of a fixture whose match the file didn't have, though it has been played. No match is ever given it.
     */
    static final long LOST_MATCH = Long.MAX_VALUE;

    /**
     * The most of a career's history put in a file, in characters, so that a download is never too big to upload. It's
     * about twenty seasons, and the oldest fixtures are the ones left out.
     */
    static final long MAX_HISTORY = 256L * 1024 * 1024;

    private static final Logger logger = LoggerFactory.getLogger(CareerFiles.class);

    /**
     * Thrown when {@link #MAX_AT_ONCE} files are already being made or read.
     */
    public static final class Busy extends RuntimeException {
        public Busy() {
            super("Too many careers are being downloaded or uploaded at the moment; try again in a few seconds");
        }
    }

    private final Semaphore working = new Semaphore(MAX_AT_ONCE);
    private final CareerRepository careers;
    private final MatchService matches;
    private final CareerFileKey key;

    public CareerFiles(CareerRepository careers, MatchService matches, CareerFileKey key) {
        this.careers = careers;
        this.matches = matches;
        this.key = key;
    }

    /**
     * @param season the season the career has reached, to name the file by
     */
    public record Download(int season, int week, byte[] file) {
    }

    /**
     * @return the client's career as a file, or empty if they have none
     * @throws Busy if too many are being made or read already
     */
    public Optional<Download> download(UUID clientId) {
        return oneOfFew(() -> careers.snapshot(clientId, (career, results) -> {
            List<FiledMatch> filed = new ArrayList<>();
            // Read under the career's lock, which is taken before any match's
            career.own().stream()
                    .filter(own -> !own.isSimulated() && !own.awaitsReserveDay())
                    .flatMap(own -> withSuperOvers(clientId, own.matchId()))
                    .forEach(id -> matches.export(clientId, id).ifPresent(m -> filed.add(
                            new FiledMatch(m.matchId(), m.formatVersion(), m.json(), m.inningses()))));
            return new CareerFile.Contents(CareerMapper.encode(career), filed, latest(results, MAX_HISTORY));
        }).map(contents -> new Download(contents.career().season(), contents.career().week(),
                // Signed and compressed after the lock is released
                CareerFile.write(contents, key.get()))));
    }

    /**
     * @return the ids of the match and any super overs it has had, or none if the client has no such match
     */
    private Stream<Long> withSuperOvers(UUID clientId, long matchId) {
        if (matches.matches(clientId).stream().noneMatch(m -> m.id() == matchId)) {
            return Stream.empty();
        }
        return Stream.concat(Stream.of(matchId),
                matches.superOvers(clientId, matchId).played().stream().map(Match::id));
    }

    /**
     * @param results in the order they were played
     * @return the latest of them that come to no more than {@code limit} characters
     */
    static List<StoredResult> latest(List<StoredResult> results, long limit) {
        int from = results.size();
        long size = 0;
        while (from > 0 && size + results.get(from - 1).json().length() <= limit) {
            size += results.get(--from).json().length();
        }
        return results.subList(from, results.size());
    }

    /**
     * Gives the client the career in a file, beside any they have, and makes it the one they're playing. Everything in
     * it is read before anything of the client's is changed.
     *
     * @param bytes   reads the file, once it's this file's turn, so that uploads turned away hold none in memory
     * @throws CareerFile.Unreadable           if the file can't be taken
     * @throws CareerRepository.TooManyCareers if the client has as many careers as they may
     * @throws CareerRepository.CurrentUnsaved if the career they're playing can't be saved, so can't be left
     * @throws Busy                            if too many are being made or read already
     */
    public void upload(UUID clientId, Supplier<byte[]> bytes) {
        careers.requireRoom(clientId);
        oneOfFew(() -> {
            CareerFile.Contents contents = CareerFile.read(bytes.get(), key.get());
            Career career = read(contents);
            Map<Long, Match> filed = matches(contents);
            checkResults(contents.results());
            careers.restore(clientId, () -> linked(clientId, career, filed), contents.results());
            return null;
        });
    }

    private <T> T oneOfFew(Supplier<T> work) {
        if (!working.tryAcquire()) {
            throw new Busy();
        }
        try {
            return work.get();
        } finally {
            working.release();
        }
    }

    private static Career read(CareerFile.Contents contents) {
        try {
            return CareerMapper.decode(contents.career());
        } catch (CareerStoreException e) {
            // The mapper's message says whether an older or a newer version made it, which is what the user needs
            throw new CareerFile.Unreadable(e.getMessage(), e);
        }
    }

    /**
     * @return the file's matches that this version can read, by the ids they had
     */
    private static Map<Long, Match> matches(CareerFile.Contents contents) {
        Map<Long, Match> read = new HashMap<>();
        for (FiledMatch match : contents.matches()) {
            // As when the store is loaded, a match in a format too old to read is left out rather than refusing the lot
            if (match.formatVersion() < MatchMapper.FORMAT_VERSION && !MatchMapper.reads(match.formatVersion())) {
                logger.warn("Leaving out an uploaded match in format {}, which can't be read", match.formatVersion());
                continue;
            }
            try {
                read.put(match.matchId(), MatchMapper.decode(new StoredMatch("", match.matchId(), null,
                        match.formatVersion(), match.json(), match.inningses())));
            } catch (RuntimeException e) {
                throw new CareerFile.Unreadable("A match in that career file can't be read", e);
            }
        }
        return read;
    }

    private static void checkResults(List<StoredResult> results) {
        if (results.stream().anyMatch(r -> CareerMapper.isOlder(r.formatVersion()))) {
            throw new CareerFile.Unreadable(CareerMapper.OUTDATED);
        }
        if (results.stream().anyMatch(r -> r.json() == null || !CareerMapper.reads(r.formatVersion()))) {
            throw new CareerFile.Unreadable("A result in that career file can't be read");
        }
    }

    /**
     * Gives the client the career's matches, and points its fixtures at them. The ids they had belong to whoever
     * downloaded it, and may be other matches of this client's.
     * <p>
     * The career gets an id of its own too: what was started or played ahead for the career it was downloaded from, or
     * for this file the last time it was uploaded, isn't taken for this one's. Its matches are known by the tokens that
     * starting them in this career would have given them, so that they're found if the career is deleted.
     */
    private Career linked(UUID clientId, Career uploaded, Map<Long, Match> filed) {
        Career career = uploaded.withId(UUID.randomUUID());
        List<OwnFixture> own = new ArrayList<>();
        for (OwnFixture fixture : career.own()) {
            if (fixture.isSimulated() || fixture.awaitsReserveDay()) {
                own.add(fixture);
            } else if (filed.containsKey(fixture.matchId())) {
                Match match = filed.get(fixture.matchId());
                long id = matches.restore(clientId, match,
                        CareerService.tokenFor(career, fixture.fixtureId()));
                SuperOvers.of(match, filed.values()).played().forEach(superOver -> matches.restore(clientId,
                        superOver.withTieBreak(new TieBreak(superOver.tieBreak().rule(),
                                superOver.superOver().settling(id))), null));
                own.add(fixture.inMatch(id));
            } else if (fixture.result() != null) {
                own.add(fixture.inMatch(LOST_MATCH));
            }
            // Otherwise the match is gone, and the fixture is waiting to be played again
        }
        return career.withOwn(own);
    }
}
