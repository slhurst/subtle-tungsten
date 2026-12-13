package org.merrihurst.subtletungsten.league.groundspeople;

import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Every head groundsperson in a career, employed or free, and their contracts. A club has at most one, and every club
 * in the League has exactly one once the career has begun.
 *
 * @param people    everyone, in the order they came into the career
 * @param contracts who works where
 */
public record Groundstaff(List<Groundsperson> people, List<GroundspersonContract> contracts) {

    /**
     * No one at all, as a career saved before there were groundspeople reads until it's given its own.
     */
    public static final Groundstaff NONE = new Groundstaff(List.of(), List.of());

    public Groundstaff {
        people = people == null ? List.of() : List.copyOf(people);
        contracts = contracts == null ? List.of() : List.copyOf(contracts);
        Set<Integer> ids = people.stream().map(Groundsperson::id).collect(Collectors.toSet());
        if (ids.size() != people.size()) {
            throw new IllegalArgumentException("Two groundspeople share an id");
        }
        Set<Integer> clubs = new HashSet<>();
        Set<Integer> employed = new HashSet<>();
        for (GroundspersonContract contract : contracts) {
            if (!ids.contains(contract.groundspersonId())) {
                throw new IllegalArgumentException("No groundsperson " + contract.groundspersonId());
            }
            if (!clubs.add(contract.clubId())) {
                throw new IllegalArgumentException("Club " + contract.clubId() + " has two head groundspeople");
            }
            if (!employed.add(contract.groundspersonId())) {
                throw new IllegalArgumentException("Groundsperson " + contract.groundspersonId() + " has two clubs");
            }
        }
    }

    public Optional<GroundspersonContract> contract(int clubId) {
        return contracts.stream().filter(c -> c.clubId() == clubId).findFirst();
    }

    public Optional<GroundspersonContract> contractOf(int groundspersonId) {
        return contracts.stream().filter(c -> c.groundspersonId() == groundspersonId).findFirst();
    }

    public Optional<Groundsperson> person(int groundspersonId) {
        return people.stream().filter(p -> p.id() == groundspersonId).findFirst();
    }

    /**
     * @return the club's head groundsperson, if it has one
     */
    public Optional<Groundsperson> employedBy(int clubId) {
        return contract(clubId).flatMap(c -> person(c.groundspersonId()));
    }

    /**
     * @return what a club pays its head groundsperson a year, or nothing if it has none
     */
    public long annualWage(int clubId) {
        return contract(clubId).map(GroundspersonContract::annualWage).orElse(0L);
    }

    /**
     * @return those free to be hired, the most skilled first
     */
    public List<Groundsperson> pool() {
        Set<Integer> employed = contracts.stream().map(GroundspersonContract::groundspersonId)
                .collect(Collectors.toSet());
        return people.stream().filter(p -> !employed.contains(p.id()))
                .sorted(Comparator.comparingInt(Groundsperson::skill).reversed()
                        .thenComparingInt(Groundsperson::id))
                .toList();
    }

    int nextId() {
        return people.stream().mapToInt(Groundsperson::id).max().orElse(0) + 1;
    }
}
