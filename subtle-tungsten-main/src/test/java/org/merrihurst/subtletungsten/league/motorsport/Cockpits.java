package org.merrihurst.subtletungsten.league.motorsport;

import java.util.Comparator;
import java.util.List;

import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.LineUp;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Whom a team fields: its two best fit drivers race, and the next is the reserve.
 */
final class Cockpits implements LineUp {

    static final Cockpits INSTANCE = new Cockpits();

    static final int CARS = 2;

    @Override
    public Selection select(List<Candidate> roster, Fixture fixture) {
        List<Integer> fastest = roster.stream().filter(Candidate::available)
                .sorted(Comparator.comparingInt((Candidate c) -> c.player().athlete().ability()).reversed()
                        .thenComparingInt(c -> c.player().id()))
                .map(c -> c.player().id()).limit(CARS + 1).toList();
        if (fastest.size() < CARS) {
            throw new IllegalStateException("A team needs " + CARS + " fit drivers, not " + fastest);
        }
        List<Integer> cars = fastest.subList(0, CARS);
        // A selection still names a keeper, which a motorsport doesn't have, so the lead driver stands in
        return new Selection(fastest, cars, cars.getFirst());
    }
}
