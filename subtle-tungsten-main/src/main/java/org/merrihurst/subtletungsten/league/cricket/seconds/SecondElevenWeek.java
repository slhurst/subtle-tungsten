package org.merrihurst.subtletungsten.league.cricket.seconds;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.WeeklyStep;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.league.cricket.CricketEvents;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.cricket.Venues;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Plays the week's second-eleven fixtures, once the first teams' are in. A club's second eleven is picked, as its
 * selectors pick the first team, from those of its squad who played for the first team in none of the week's fixtures
 * and are fit, and the youngsters of its academy. A club that can't raise eleven doesn't play.
 * <p>
 * A second-eleven match changes nothing but the second elevens' slot: it leaves nobody tired or hurt and moves nobody's
 * form, so the first teams play exactly as they did before there were second elevens. Each match is seeded by its own
 * fixture, which has an id of its own ({@link SecondElevenSchedule#FIRST_ID}), so it draws from none of the career's
 * generators.
 */
public final class SecondElevenWeek implements WeeklyStep {

    private static final PlayerCondition FRESH = new PlayerCondition(0, 0, 0, 0, 0);
    private static final int XI = 11;

    @Override
    public Career apply(Career career, Week week) {
        // Only cricket's events have a fixture player to play them with
        if (!(week.events() instanceof CricketEvents events)) {
            return career;
        }
        SecondElevens seconds = SecondElevens.of(career);
        if (seconds.season() != week.season()) {
            Set<Integer> inGame = new HashSet<>();
            career.market().players().forEach(p -> inGame.add(p.id()));
            career.squads().academy().players().forEach(p -> inGame.add(p.id()));
            seconds = seconds.startingSeason(week.season(),
                    SecondElevenSchedule.of(week.season(), career.competition().divisions()), inGame::contains);
        }
        List<Fixture> todo = seconds.fixtures().stream().filter(f -> f.week() == week.week()).toList();
        if (todo.isEmpty()) {
            return career.withExtension(SecondElevens.EXTENSION, seconds);
        }

        Set<Integer> firstTeam = firstTeam(week.results().values());
        MarketBook book = MarketBook.open(career.market(), career.sport().squads(), week.week());
        List<Fixture> played = new ArrayList<>();
        List<FixtureSetup> setups = new ArrayList<>();
        for (Fixture fixture : todo) {
            FixtureSide home = side(career, week.clubs(), book, fixture, Sides.home(fixture), firstTeam);
            FixtureSide away = side(career, week.clubs(), book, fixture, Sides.away(fixture), firstTeam);
            if (home != null && away != null) {
                played.add(fixture);
                setups.add(FixtureSetup.of(fixture, home, away,
                                CricketGround.of(week.clubs().ground(Sides.home(fixture))).pitchLeaning(),
                                FixtureSimulator.seedFor(career.seed(), fixture.id()))
                        .withGround(Venues.venue(week.clubs(), fixture))
                        .at(TimeOfYear.ofWeek(fixture.week())));
            }
        }
        // A fixture player gives what came of each in the order given, which pairs them with their fixtures
        List<PlayedFixture> outcomes = events.players().playAll(setups);
        if (outcomes.size() != setups.size()) {
            throw new IllegalStateException(setups.size() + " 2nd XI fixtures were played, but " + outcomes.size()
                    + " results came back");
        }

        Map<Integer, CareerRecord> figures = new HashMap<>(seconds.figures());
        List<FixtureResult> results = new ArrayList<>();
        for (int i = 0; i < played.size(); i++) {
            FixtureResult result = outcomes.get(i).result();
            results.add(result);
            CareerRecord.add(figures, played.get(i), result, career.sport().statBook());
        }
        return career.withExtension(SecondElevens.EXTENSION, seconds.with(results, figures));
    }

    /**
     * @return everyone who played for a first team in the week, whichever club they played for, so that one who moved
     * clubs during it isn't picked by the other
     */
    static Set<Integer> firstTeam(Iterable<FixtureResult> results) {
        Set<Integer> played = new HashSet<>();
        for (FixtureResult result : results) {
            for (PlayerPerformance performance : result.performances()) {
                played.add(performance.playerId());
            }
        }
        return played;
    }

    /**
     * @return the club's second eleven for the fixture, or {@code null} if it can't raise one
     */
    static FixtureSide side(Career career, Clubs clubs, MarketBook book, Fixture fixture, int clubId,
                            Set<Integer> firstTeam) {
        int day = SeasonDays.start(fixture);
        List<Candidate> pool = Stream.concat(book.eligible(clubId, Sides.opponent(fixture, clubId)).stream(),
                        career.squads().academy().of(clubId).stream())
                .filter(p -> !firstTeam.contains(p.id()))
                .map(p -> new Candidate(p, career.squads().conditions().getOrDefault(p.id(), FRESH), true))
                .filter(c -> c.condition().fitOn(day))
                .toList();
        long local = pool.stream().filter(c -> !c.player().overseas()).count();
        if (local + Math.min(SquadSelector.MAX_OVERSEAS, pool.size() - local) < XI) {
            return null;
        }
        Map<Integer, LeaguePlayer> byId = new HashMap<>();
        pool.forEach(c -> byId.put(c.player().id(), c.player()));
        Selection selection = pool.stream().anyMatch(c -> Cricketer.player(c.player()).wicketkeeper())
                ? CricketLineUp.INSTANCE.select(pool, fixture)
                : withoutKeeper(pool);
        List<LeaguePlayer> xi = selection.xi().stream().map(byId::get).toList();
        return new FixtureSide(clubId, clubs.club(clubId).name() + " 2nd XI", xi, selection.specialistId());
    }

    /**
     * A side picked when nobody left can keep wicket, as when a club's only keeper is in its first team: the best
     * eleven at what they do best, with no more than two from overseas, batting in order of their batting. The match
     * finds someone to stand in behind the stumps.
     */
    static Selection withoutKeeper(List<Candidate> pool) {
        Comparator<Candidate> best = Comparator.comparingInt((Candidate c) -> {
            Player player = Cricketer.player(c.player());
            return Math.max(player.battingAttributes().overallRating(), player.bowlingAttributes().overallRating());
        }).reversed().thenComparingInt(c -> c.player().id());
        List<Candidate> xi = new ArrayList<>();
        int overseas = 0;
        for (Candidate candidate : pool.stream().sorted(best).toList()) {
            if (xi.size() == XI) {
                break;
            }
            if (candidate.player().overseas()) {
                if (overseas == SquadSelector.MAX_OVERSEAS) {
                    continue;
                }
                overseas++;
            }
            xi.add(candidate);
        }
        List<Integer> order = xi.stream()
                .sorted(Comparator.comparingInt((Candidate c) -> -Cricketer.player(c.player()).battingAttributes()
                        .overallRating()).thenComparingInt(c -> c.player().id()))
                .map(c -> c.player().id()).toList();
        return new Selection(order, order, null);
    }
}
