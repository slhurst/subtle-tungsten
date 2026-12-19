package org.merrihurst.subtletungsten.league.motorsport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.merrihurst.subtletungsten.league.competition.PlayerChampionship;
import org.merrihurst.subtletungsten.league.competition.PointsRule;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.competition.TableRules;
import org.merrihurst.subtletungsten.league.competition.TieBreak;
import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * The motorsport's two championships from the same races. A division's table is the constructors': each team takes
 * what its cars scored. The drivers' is kept apart, by {@link #DRIVERS}, over the drivers' own classification.
 */
final class Championship implements TableRules {

    static final Championship INSTANCE = new Championship();

    /**
     * What each place pays, from first.
     */
    static final List<Integer> PAID = List.of(25, 18, 15, 12, 10, 8, 6, 4, 2, 1);

    static int pointsFor(int place) {
        return place >= 1 && place <= PAID.size() ? PAID.get(place - 1) : 0;
    }

    /**
     * A driver's points by their place in a classification of drivers. The retired share the last place, which pays
     * nothing however few finished.
     */
    static final PointsRule DRIVERS = (_, finish, driver) -> finish.places().stream()
            .filter(place -> place.size() == 1 && place.contains(driver))
            .findFirst().map(_ -> pointsFor(finish.placeOf(driver))).orElse(0);

    /**
     * The drivers' championship, from each race's classification of its drivers.
     */
    static final PlayerChampionship DRIVERS_CHAMPIONSHIP = new PlayerChampionship() {
        @Override
        public Optional<Classification> classify(FixtureResult result) {
            return Optional.of(Race.drivers(result));
        }

        @Override
        public PointsRule points() {
            return DRIVERS;
        }
    };

    /**
     * A team's points: what its cars scored, which a race's classification of teams doesn't say, so the table asks the
     * whole result.
     */
    static final PointsRule CONSTRUCTORS = new PointsRule() {
        @Override
        public int points(Fixture event, Classification finish, int team) {
            throw new UnsupportedOperationException("A team's points are its cars', which only the result holds");
        }

        @Override
        public int most(Fixture event) {
            return pointsFor(1) + pointsFor(2);
        }

        @Override
        public int points(Fixture event, FixtureResult result, int team) {
            return result.performances().stream().filter(p -> p.clubId() == team)
                    .mapToInt(p -> ((RaceFigures) p.figures()).points()).sum();
        }
    };

    /**
     * A team's wins and podiums in a table's row.
     */
    record Podiums(int wins, int podiums) implements Standing.Detail {
        @Override
        public List<StatBook.Cell> cells() {
            return List.of(new StatBook.Cell(String.valueOf(wins), true),
                    new StatBook.Cell(String.valueOf(podiums), true));
        }
    }

    @Override
    public Counting count(List<Integer> clubIds, List<Counted> events, PointsRule points) {
        Map<Integer, Integer> wins = new HashMap<>();
        Map<Integer, Integer> podiums = new HashMap<>();
        for (Counted counted : events) {
            for (PlayerPerformance p : counted.result().performances()) {
                int place = ((RaceFigures) p.figures()).place();
                if (place == 1) {
                    wins.merge(p.clubId(), 1, Integer::sum);
                }
                if (place >= 1 && place <= 3) {
                    podiums.merge(p.clubId(), 1, Integer::sum);
                }
            }
        }
        return new Counting() {
            @Override
            public List<TieBreak> tieBreaks() {
                return List.of(TieBreak.byMost(team -> wins.getOrDefault(team, 0)),
                        TieBreak.byMost(team -> podiums.getOrDefault(team, 0)));
            }

            @Override
            public Standing.Detail detail(int clubId) {
                return new Podiums(wins.getOrDefault(clubId, 0), podiums.getOrDefault(clubId, 0));
            }
        };
    }

    @Override
    public List<StatBook.Column> columns() {
        return List.of(new StatBook.Column("W", null, "Race wins", true),
                new StatBook.Column("Pod", null, "Podiums", true));
    }

    @Override
    public String tieBreaks() {
        return "Teams level on points are separated by race wins, then podiums, then by drawing lots.";
    }
}
