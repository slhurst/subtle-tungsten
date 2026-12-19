package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.model.ground.MatchGround;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * What {@link MatchServiceTest} and {@link MatchSetupTest} share: two sides, a client with a repository of matches, a
 * coin and ball calculator the test can steer, and the services that use them.
 */
abstract class MatchFixture {

    final Team you = team("You", 1);
    final Team them = team("Them", 2);
    final UUID client = UUID.randomUUID();
    final MatchRepository matchRepository = new MatchRepository(MatchStore.NONE);

    /** Every ball is a dot unless the test says otherwise. */
    BallCalculator ballCalculator = d -> new BallResult(0, false, d.batter(), null);

    /** The coin lands heads unless the test says otherwise. */
    Toss.Coin landing = Toss.Coin.HEADS;

    final CoinToss coin = new CoinToss() {
        @Override
        public Toss.Coin flip() {
            return landing;
        }
    };

    /**
     * The numbers knocks are drawn from, in turn, after which none hurts anybody. Knocks are only drawn at all in a
     * match with a chance of them.
     */
    final Deque<Double> knockDraws = new ArrayDeque<>();

    final MatchService service = new MatchService(matchRepository,
            new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d), Fielding.unseeded(),
                    Umpiring.perfect(), Delivering.unseeded(), Strokeplay.unseeded(),
                    Knocks.seeded(new RandomGenerator() {
                        @Override
                        public long nextLong() {
                            throw new UnsupportedOperationException();
                        }

                        @Override
                        public double nextDouble() {
                            return knockDraws.isEmpty() ? 0.999 : knockDraws.poll();
                        }
                    }))),
            new RulebookCaptain(), unsaved());

    final MatchSetup setup = new MatchSetup(service, matchRepository, coin);

    static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    long newMatch() {
        return newMatch(MatchType.TEST);
    }

    /**
     * @return a match whose toss the user has won, so either side may bat first
     */
    long newMatch(MatchType type) {
        long id = untossed(type);
        setup.toss(client, id, landing);
        return id;
    }

    long untossed(MatchType type) {
        return matchRepository.createMatch(client, you, them, type).id();
    }

    /**
     * @return what an up-to-date page would be showing, or {@code null} if no innings has started
     */
    Position at(long id) {
        Match match = matchRepository.getMatch(client, id);
        return match == null || match.getLatestInnings() == null ? null : InningsView.position(match);
    }

    static MatchSaver unsaved() {
        return new MatchSaver(MatchStore.NONE, 1, Runnable::run);
    }

    /**
     * @return a league match the user has won the toss in
     */
    long leagueMatch(MatchFitness fitness) {
        return leagueMatch(fitness, Reserves.NONE);
    }

    /**
     * @return a league match the user has won the toss in, with these reserves
     */
    long leagueMatch(MatchFitness fitness, Reserves reserves) {
        long id = setup.createLeagueMatch(client, UUID.randomUUID(), you, them, MatchType.TEST, MatchWeather.NEUTRAL,
                PitchSurface.NEUTRAL, Toss.Coin.HEADS, fitness, MatchGround.NEUTRAL, Category.MEN, reserves).id();
        setup.toss(client, id, Toss.Coin.HEADS);
        return id;
    }
}
