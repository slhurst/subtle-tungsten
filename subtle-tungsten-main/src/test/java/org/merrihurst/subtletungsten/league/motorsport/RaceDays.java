package org.merrihurst.subtletungsten.league.motorsport;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.ClubChoicesFor;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.event.EventPlayer;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * Races a career's week: each team puts the drivers its line-up picks in the car its garage has built, and a driver who
 * crashes is hurt. It's the motorsport's {@link EventPlayer}, so the career's weekly loop plays races as it plays
 * cricket's fixtures, the user's own included, as a career with no user's events simulates them.
 */
final class RaceDays implements EventPlayer {

    private static final PlayerCondition FRESH = new PlayerCondition(0, 0, 0, 0, 0);

    @Override
    public Matchday matchday(Career career, Clubs clubs, MarketBook book, ClubChoicesFor choices) {
        Garage garage = career.extension(Garage.SLOT);
        return new Matchday() {
            @Override
            public List<PlayedFixture> play(List<Fixture> fixtures, Map<Integer, PlayerCondition> conditions) {
                return race(career, book, choices, garage, fixtures, conditions);
            }

            @Override
            public List<Candidate> candidates(int clubId, Fixture fixture, Map<Integer, PlayerCondition> conditions) {
                // Every driver on the books can race; one who is hurt is the line-up's to leave out
                return book.roster(clubId).stream()
                        .map(p -> new Candidate(p, conditions.getOrDefault(p.id(), FRESH), true)).toList();
            }
        };
    }

    private static List<PlayedFixture> race(Career career, MarketBook book, ClubChoicesFor choices, Garage garage,
                                            List<Fixture> fixtures, Map<Integer, PlayerCondition> conditions) {
        {
            List<PlayedFixture> played = new ArrayList<>();
            for (Fixture race : fixtures) {
                List<Race.Entry> grid = new ArrayList<>();
                for (int team : race.entrants()) {
                    List<Candidate> roster = book.roster(team).stream()
                            .map(p -> new Candidate(p, conditions.getOrDefault(p.id(), FRESH), true)).toList();
                    Selection picked = choices.of(team).selection(career, team, race, roster);
                    List<LeaguePlayer> drivers = picked.xi().stream().map(id -> book.player(id)).toList();
                    grid.add(new Race.Entry(team, drivers, garage.car(team), Map.of()));
                }
                RandomGenerator random = Streams.of(career.seed(), Purpose.FORM, career.season(), race.week(),
                        race.id());
                FixtureResult result = Race.run(race, grid, random);
                Set<Integer> hurt = new HashSet<>();
                for (PlayerPerformance p : result.performances()) {
                    if (p.figures() instanceof RaceFigures figures && figures.crashed()) {
                        hurt.add(p.playerId());
                    }
                }
                played.add(new PlayedFixture(result, hurt));
            }
            return played;
        }
    }
}
