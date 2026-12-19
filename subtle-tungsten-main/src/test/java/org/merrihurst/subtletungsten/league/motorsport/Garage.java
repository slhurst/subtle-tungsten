package org.merrihurst.subtletungsten.league.motorsport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.league.extension.Extension;
import org.merrihurst.subtletungsten.league.finance.Cash;

/**
 * The motorsport's extension: each team's car and what it spends a week developing it. The career keeps it in a slot;
 * a weekly step spends the budget and raises the rating, the cost goes in the team's ledger as its own line, and the
 * race reads the rating.
 *
 * @param cars    each team's car rating
 * @param budgets what each team spends on its car a week
 */
record Garage(Map<Integer, Integer> cars, Map<Integer, Long> budgets) {

    static final Extension<Garage> SLOT = new Extension<>("garage", Garage.class, new Garage(Map.of(), Map.of()));

    /**
     * What a week's spending buys, in tenths of a rating point per pound, before chance.
     */
    static final double POINTS_PER_POUND = 1.0 / 20_000;

    static final int BEST_CAR = 100;

    Garage {
        cars = Map.copyOf(cars);
        budgets = Map.copyOf(budgets);
    }

    int car(int team) {
        return cars.getOrDefault(team, 50);
    }

    Garage withBudget(int team, long weekly) {
        Map<Integer, Long> next = new HashMap<>(budgets);
        next.put(team, weekly);
        return new Garage(cars, next);
    }

    /**
     * A week of development, and what each team paid for it.
     */
    record Week(Garage garage, Map<Integer, List<Cash>> costs) {
    }

    /**
     * Spends each team's budget: the car gains in proportion, less as it nears the best a car can be.
     */
    Week develop(RandomGenerator random) {
        Map<Integer, Integer> next = new HashMap<>(cars);
        Map<Integer, List<Cash>> costs = new HashMap<>();
        budgets.keySet().stream().sorted().forEach(team -> {
            long spent = budgets.get(team);
            int car = car(team);
            double headroom = (BEST_CAR - car) / (double) BEST_CAR;
            double gained = spent * POINTS_PER_POUND * headroom * (0.5 + random.nextDouble());
            next.put(team, Math.min(BEST_CAR, car + (int) Math.floor(gained + random.nextDouble())));
            costs.put(team, List.of(new Cash(MotorsportLine.CAR_DEVELOPMENT, spent, "Car development")));
        });
        return new Week(new Garage(next, budgets), costs);
    }
}
