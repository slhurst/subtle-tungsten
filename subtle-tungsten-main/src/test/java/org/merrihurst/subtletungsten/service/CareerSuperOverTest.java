package org.merrihurst.subtletungsten.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.career.Career;
import org.merrihurst.career.Decision;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.persistence.CareerFileKey;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A career waits for the super over of a cup tie its user has tied, and takes its winner from it.
 */
class CareerSuperOverTest {

    private final UUID client = UUID.randomUUID();
    private final CareerRepository careers = new CareerRepository(CareerStore.NONE);
    private final MatchRepository repository = new MatchRepository(MatchStore.NONE);
    /** The user's side hits fours in a super over and the other side singles, so the user's always wins it. */
    private final Set<String> usersBatters = new HashSet<>();
    private String userSide;
    private final MatchService matches = new MatchService(repository, new InningsCalculator(new OverCalculator(
            d -> new BallResult(usersBatters.contains(d.batter().name()) ? 4 : 1, false, d.batter(), null))),
            new RulebookCaptain(), new MatchSaver(MatchStore.NONE, 1, Runnable::run));
    private final MatchSetup setup = new MatchSetup(matches, repository, new CoinToss());
    private final CareerService service = new CareerService(careers, Worlds.QUICK, matches, setup,
            Worlds.own(Worlds.QUICK));

    private Fixture tie;
    private long matchId;

    @BeforeEach
    void tieACupTie() {
        careers.start(client, Worlds.founded().withId(UUID.randomUUID()));
        Decision next = service.continueCareer(client);
        while (!(next instanceof Decision.OwnFixture(Fixture fixture) && fixture.isCup())) {
            next = next instanceof Decision.OwnFixture(Fixture league) ? service.simulateOwn(client, league.id())
                    : service.continueCareer(client);
        }
        tie = ((Decision.OwnFixture) next).fixture();
        matchId = service.playOwn(client, tie.id());
        repository.update(client, matchId, match -> match
                .withInnings(innings(match, match.playerTeam())).withInnings(innings(match, match.opposingTeam())));
        Team mine = matches.match(client, matchId).playerTeam();
        userSide = mine.name();
        mine.players().forEach(p -> usersBatters.add(p.name()));
    }

    private static Innings innings(Match match, Team batting) {
        return InningsFixtures.innings(batting, match.opponentOf(batting), match.type())
                .runs(150).wickets(6).overs(match.type().getMaxOvers()).build();
    }

    private Career career() {
        return careers.get(client).orElseThrow();
    }

    @Test
    void theCareerWaitsForTheSuperOverThenTakesItsWinner() {
        assertEquals(TieBreak.Rule.MUST_BE_SETTLED, matches.match(client, matchId).tieBreak().rule());
        assertInstanceOf(Decision.AwaitingMatch.class, service.continueCareer(client));
        assertTrue(service.superOverAwaited(client, matchId));
        Match superOver = setup.superOver(client, matchId);
        assertTrue(service.playsInCareer(client, superOver.id()));
        assertEquals(service.matchContext(client, matchId), service.matchContext(client, superOver.id()));
        assertInstanceOf(Decision.AwaitingMatch.class, service.continueCareer(client));

        setup.playOut(client, superOver.id());

        assertFalse(service.superOverAwaited(client, matchId));
        assertFalse(service.pending(client).orElse(null) instanceof Decision.AwaitingMatch);
        service.continueCareer(client);
        assertEquals("Match tied: " + userSide + " won the super over", career().competition().results().stream()
                .filter(r -> r.fixtureId() == tie.id()).findFirst().orElseThrow().summary());
    }

    @Test
    void havingItSimulatedKeepsTheScoreAndPlaysOnlyTheSuperOver() {
        service.simulateOwn(client, tie.id());

        SuperOvers superOvers = matches.superOvers(client, matchId);
        assertEquals(1, superOvers.played().size());
        assertEquals("Match tied: " + userSide + " won the super over", career().competition().results().stream()
                .filter(r -> r.fixtureId() == tie.id()).findFirst().orElseThrow().summary());
    }

    @Test
    void aSuperOverPartWayThroughGoesWithTheCareersFile(@TempDir Path directory) {
        Match superOver = setup.superOver(client, matchId);
        setup.startSuperOver(client, superOver.id(),
                superOver.superOver().best(superOver.playerTeam()).stream().map(Player::name).toList());
        CareerFiles files = new CareerFiles(careers, matches, new CareerFileKey(directory.resolve("c.db").toString()));
        UUID other = UUID.randomUUID();
        // So that the ids the matches had are taken
        repository.createMatch(other, superOver.playerTeam(), superOver.opposingTeam(), superOver.type());

        files.upload(other, files.download(client).orElseThrow()::file, false);

        long restored = careers.get(other).orElseThrow().own().stream().filter(o -> o.fixtureId() == tie.id())
                .findFirst().orElseThrow().matchId();
        assertNotEquals(matchId, restored);
        SuperOvers superOvers = matches.superOvers(other, restored);
        assertEquals(restored, superOvers.underWay().orElseThrow().superOver().matchId());
        assertEquals(1, superOvers.underWay().orElseThrow().inningses().size());
        assertTrue(service.superOverAwaited(other, restored));
    }
}
