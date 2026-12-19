package org.merrihurst.subtletungsten.league.motorsport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * Plays a race: each car's pace is its driver's, its car's and its driver's form on the day, with chance on top and a
 * chance of retiring. Every team of the series is an entrant, so the result is a finishing order of many, not a win,
 * a draw or a tie.
 */
final class Race {

    static final double CRASH_CHANCE = 0.04;
    private static final double BREAKDOWN_CHANCE = 0.03;

    /**
     * A team's cars on the grid.
     *
     * @param drivers the drivers racing, from the team's line-up
     * @param car     the car's rating, which its development raises
     * @param form    each driver's form on the day
     */
    record Entry(int teamId, List<LeaguePlayer> drivers, int car, Map<Integer, Integer> form) {
    }

    static FixtureResult run(Fixture race, List<Entry> grid, RandomGenerator random) {
        record Car(int teamId, LeaguePlayer driver, double time, boolean crashed, boolean retired) {
        }
        List<Car> cars = new ArrayList<>();
        for (Entry entry : grid) {
            for (LeaguePlayer driver : entry.drivers()) {
                Driver athlete = (Driver) driver.athlete();
                double speed = athlete.pace() * 0.5 + athlete.racecraft() * 0.3 + entry.car() * 0.7
                        + entry.form().getOrDefault(driver.id(), 0) + random.nextGaussian() * 6;
                double fate = random.nextDouble();
                boolean crashed = fate < CRASH_CHANCE;
                boolean retired = crashed || fate < CRASH_CHANCE + BREAKDOWN_CHANCE;
                cars.add(new Car(entry.teamId(), driver, -speed, crashed, retired));
            }
        }
        cars.sort(Comparator.comparing(Car::retired).thenComparingDouble(Car::time)
                .thenComparingInt(c -> c.driver().id()));

        List<PlayerPerformance> performances = new ArrayList<>();
        Map<Integer, Integer> teamPoints = new LinkedHashMap<>();
        Map<Integer, Integer> teamBest = new HashMap<>();
        grid.forEach(e -> teamPoints.put(e.teamId(), 0));
        int place = 0;
        for (Car car : cars) {
            int finished = car.retired() ? 0 : ++place;
            int points = Championship.pointsFor(finished);
            performances.add(new PlayerPerformance(car.driver().id(), car.teamId(),
                    new RaceFigures(finished, points, car.crashed())));
            teamPoints.merge(car.teamId(), points, Integer::sum);
            teamBest.merge(car.teamId(), finished == 0 ? Integer.MAX_VALUE : finished, Math::min);
        }
        // The race's entrants are teams, placed by what their cars scored and then by their best car
        int[] order = teamPoints.keySet().stream()
                .sorted(Comparator.comparing((Integer t) -> teamPoints.get(t), Comparator.reverseOrder())
                        .thenComparing(teamBest::get).thenComparing(t -> t))
                .mapToInt(Integer::intValue).toArray();
        Car winner = cars.getFirst();
        String summary = winner.driver().name() + " wins round " + race.week() + " of " + race.division().label();
        return new FixtureResult(race.id(), Classification.finished(order), performances, summary, 1,
                new Grid(grid(performances)));
    }

    /**
     * @return the drivers' classification of a race, the retired level last, which their championship counts
     */
    static Classification drivers(FixtureResult result) {
        List<List<Integer>> places = new ArrayList<>();
        List<Integer> retired = new ArrayList<>();
        for (Grid.Car car : Grid.of(result).cars()) {
            if (car.finished()) {
                places.add(List.of(car.driverId()));
            } else {
                retired.add(car.driverId());
            }
        }
        if (!retired.isEmpty()) {
            places.add(retired);
        }
        return new Classification(Classification.Status.FINISHED, places);
    }

    private static List<Grid.Car> grid(List<PlayerPerformance> performances) {
        return performances.stream().map(p -> {
            RaceFigures figures = (RaceFigures) p.figures();
            return new Grid.Car(p.playerId(), p.clubId(), figures.place(), figures.points());
        }).toList();
    }

    private Race() {
    }
}
