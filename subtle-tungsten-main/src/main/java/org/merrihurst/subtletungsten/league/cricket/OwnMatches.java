package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.CareerEngine;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.OwnFixture;
import org.merrihurst.career.Purpose;
import org.merrihurst.career.Streams;
import org.merrihurst.career.UserEvents;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.random.RandomGenerator;

/**
 * The user's own fixtures, which they play as matches in the app: the sides picked and the match made for one, and
 * what came of one once its match is over, summed up as the simulator would have played it, so that the career takes
 * a fixture the user played as it takes any other.
 */
@Component
public final class OwnMatches {

    private final ClubDirectory repository;
    private final FixtureSimulator simulator;
    private final CareerEngine engine;

    @Autowired
    public OwnMatches(ClubDirectory repository, FixtureSimulator simulator, CareerEngine engine) {
        this.repository = repository;
        this.simulator = simulator;
        this.engine = engine;
    }

    /**
     * @param matches finds a match the user is playing by its id
     * @return the user's matches as the career sees them, as {@link #seen(LongFunction, Function)} has them, none of
     * which has had a super over
     */
    public UserEvents seen(LongFunction<Optional<Match>> matches) {
        return seen(matches, match -> new SuperOvers(match, List.of()));
    }

    /**
     * @param matches    finds a match the user is playing by its id
     * @param superOvers finds the super overs of one that's over
     * @return the user's matches as the career sees them: a fixture's is over once its match is complete, and if that
     * was tied and the user is to play super overs, once they've been played
     */
    public UserEvents seen(LongFunction<Optional<Match>> matches, Function<Match, SuperOvers> superOvers) {
        return (career, fixture, own) -> matches.apply(own.matchId()).filter(Match::isComplete)
                .map(superOvers).filter(settled -> !settled.awaited())
                .map(settled -> new UserEvents.Ended() {
                    @Override
                    public boolean washedOut() {
                        return settled.match().result().noResult();
                    }

                    @Override
                    public PlayedFixture played() {
                        FixtureSetup setup = setup(career, fixture, own);
                        return own.washedOutDays() == null ? simulator.playedOf(setup, settled)
                                : simulator.playedOnReserveDay(setup, settled, own.washedOutDays(), own.injured());
                    }
                });
    }

    /**
     * The sides picked for the user's fixture, and what a match needs to be made of them.
     *
     * @param playerTeam the user's club's team, in the form it takes into the match
     * @param opposition the other's
     * @param weather    the fixture's weather, which its simulation would draw
     * @param surface    the pitch the ground prepares for it
     * @param coin       which way the coin lands, if the user tosses it
     * @param fitness    the players' carried tiredness and chances of injury, as a simulation would have them
     * @param ground     where it's played
     * @param reserves   who each side can bring on for a concussed batter
     * @param dayNight   whether it's a day-night match
     */
    public record OwnMatch(Fixture fixture, Team playerTeam, Team opposition, MatchType type, MatchWeather weather,
                           PitchSurface surface, Toss.Coin coin, OwnFixture link, MatchFitness fitness,
                           MatchGround ground, Reserves reserves, boolean dayNight) {
    }

    /**
     * The weather and pitch a fixture starts in, and whether it's a day-night match.
     */
    public record Conditions(MatchType type, MatchWeather weather, PitchSurface surface, boolean dayNight) {
    }

    /**
     * @return the weather and pitch the fixture will start in, whether the user plays it or it's simulated: they come
     * from the fixture's seed and week alone, so they're known before the sides are picked and don't depend on who's
     * picked
     */
    public Conditions conditionsOf(Career whole, Fixture fixture) {
        Career career = WomensSeason.forUser(whole);
        int seed = FixtureSimulator.seedFor(career.seed(), fixture.id());
        MatchType type = FixtureSetup.matchType(fixture.format());
        Clubs clubs = new Clubs(repository, career);
        Groundkeeping keeping = Venues.groundkeeping(clubs, fixture);
        TimeOfYear time = TimeOfYear.ofWeek(fixture.week());
        MatchWeather weather = engine.isReserveDay(career, fixture.id())
                ? simulator.reserveDayWeatherOf(type, keeping, time, seed)
                : simulator.weatherOf(type, keeping, time, seed);
        return new Conditions(type, weather,
                Pitches.of(career, clubs, fixture).surface(seed), DayNightRounds.isDayNight(career, fixture));
    }

    /**
     * @return the concession of the user's fixture this week, if either side has too few players to play it. It's never
     * made a match, and having it simulated records it
     */
    public Optional<ConcededMatch> conceded(Career whole, Fixture fixture) {
        Career career = WomensSeason.forUser(whole);
        Matchmaking matchmaking = matchmaking(career);
        Map<Integer, PlayerCondition> conditions = career.squads().conditions();
        return ConcededMatch.of(fixture, matchmaking.pick(Sides.home(fixture), fixture, conditions),
                matchmaking.pick(Sides.away(fixture), fixture, conditions));
    }

    private Matchmaking matchmaking(Career career) {
        return new Matchmaking(career, new Clubs(repository, career),
                MarketBook.open(career.market(), career.sport().squads(), career.week()), engine.choicesFor(career));
    }

    /**
     * Picks the sides for the user's fixture, so that it can be played as a {@link Match}. Nothing is changed until
     * {@link CareerEngine#linked} says what match was made.
     *
     * @throws IllegalStateException if a side has too few players to play it (see {@link #conceded})
     */
    public OwnMatch prepare(Career whole, long fixtureId) {
        Fixture fixture = engine.requireOwn(whole, fixtureId);
        Career career = WomensSeason.forUser(whole);
        int mine = career.userClub().orElseThrow();
        Clubs clubs = new Clubs(repository, career);
        if (conceded(whole, fixture).isPresent()) {
            throw new IllegalStateException("This match can't be played, as a side has too few players");
        }
        Matchmaking matchmaking = matchmaking(career);
        RandomGenerator form = Streams.of(career.seed(), Purpose.FORM, career.season(), career.week(),
                Math.toIntExact(fixture.id()));
        // The carried form is drawn as in Matchmaking, then the match's own, away side first, as in a simulation: so
        // the user plays the fixture a simulation would have
        Matchmaking.Made made = matchmaking.make(fixture, mine, career.squads().conditions(), form);
        int seed = FixtureSimulator.seedFor(career.seed(), fixture.id());
        List<Team> teams = made.userFirst(seed);
        MatchType type = FixtureSetup.matchType(fixture.format());
        OwnFixture link = new OwnFixture(fixtureId, 1, made.picks(), null);
        boolean reserveDay = engine.isReserveDay(career, fixtureId);
        Conditions conditions = conditionsOf(whole, fixture);
        FixtureSetup setup = matchmaking.setup(fixture, made.home(), made.away(), career.squads().conditions());
        return new OwnMatch(fixture, teams.get(0), teams.get(1), type,
                conditions.weather(), conditions.surface(),
                reserveDay ? FixtureSimulator.reserveDayCoinOf(seed) : FixtureSimulator.coinOf(seed), link,
                FixtureSimulator.fitnessOf(setup), Venues.venue(clubs, fixture), FixtureSimulator.reservesOf(setup),
                setup.dayNight());
    }

    /**
     * @return the setup of a fixture the user played, from the XIs picked when its match was made, which is what the
     * simulator sums its match up from
     */
    public FixtureSetup setup(Career whole, Fixture fixture, OwnFixture own) {
        Career career = WomensSeason.forUser(whole);
        Clubs clubs = new Clubs(repository, career);
        Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        career.market().players().forEach(p -> everyone.put(p.id(), p));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> everyone.put(p.id(), p)));
        return Matchmaking.played(career, clubs, fixture, own, everyone);
    }
}
