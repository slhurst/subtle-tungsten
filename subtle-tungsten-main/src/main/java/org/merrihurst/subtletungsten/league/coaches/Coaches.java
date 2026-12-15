package org.merrihurst.subtletungsten.league.coaches;

import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachContract;
import org.merrihurst.subtletungsten.model.league.CoachRole;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Every coach in a career, employed or free, and their contracts. A club has at most one coach in each role, and every
 * club in the League has one in each once the career has begun.
 *
 * @param people    everyone, in the order they came into the career
 * @param contracts who works where
 */
public record Coaches(List<Coach> people, List<CoachContract> contracts) {

    /**
     * No one at all, as a career saved before there were coaches reads until it's given its own.
     */
    public static final Coaches NONE = new Coaches(List.of(), List.of());

    public Coaches {
        people = people == null ? List.of() : List.copyOf(people);
        contracts = contracts == null ? List.of() : List.copyOf(contracts);
        Map<Integer, Coach> byId = people.stream().collect(Collectors.toMap(Coach::id, Function.identity(),
                (a, b) -> {
                    throw new IllegalArgumentException("Two coaches share an id");
                }));
        Set<String> posts = new HashSet<>();
        Set<Integer> employed = new HashSet<>();
        for (CoachContract contract : contracts) {
            Coach coach = byId.get(contract.coachId());
            if (coach == null) {
                throw new IllegalArgumentException("No coach " + contract.coachId());
            }
            if (!posts.add(contract.clubId() + " " + coach.role())) {
                throw new IllegalArgumentException("Club " + contract.clubId() + " has two of " + coach.role());
            }
            if (!employed.add(contract.coachId())) {
                throw new IllegalArgumentException("Coach " + contract.coachId() + " has two clubs");
            }
        }
    }

    public Optional<Coach> person(int coachId) {
        return people.stream().filter(p -> p.id() == coachId).findFirst();
    }

    public Optional<CoachContract> contractOf(int coachId) {
        return contracts.stream().filter(c -> c.coachId() == coachId).findFirst();
    }

    /**
     * @return the club's contract with its coach in the role, if it has one
     */
    public Optional<CoachContract> contract(int clubId, CoachRole role) {
        return contracts.stream().filter(c -> c.clubId() == clubId)
                .filter(c -> person(c.coachId()).map(Coach::role).orElse(null) == role).findFirst();
    }

    /**
     * @return the club's coach in the role, if it has one
     */
    public Optional<Coach> employedBy(int clubId, CoachRole role) {
        return contract(clubId, role).flatMap(c -> person(c.coachId()));
    }

    /**
     * @return whether the club has any coach at all, which a club outside the League hasn't
     */
    public boolean employs(int clubId) {
        return contracts.stream().anyMatch(c -> c.clubId() == clubId);
    }

    /**
     * @return what a club pays its coaches a year
     */
    public long annualWages(int clubId) {
        return contracts.stream().filter(c -> c.clubId() == clubId).mapToLong(CoachContract::annualWage).sum();
    }

    /**
     * @return those of the role free to be hired, the most skilled first
     */
    public List<Coach> pool(CoachRole role) {
        Set<Integer> employed = contracts.stream().map(CoachContract::coachId).collect(Collectors.toSet());
        return people.stream().filter(p -> p.role() == role && !employed.contains(p.id()))
                .sorted(Comparator.comparingInt(Coach::skill).reversed().thenComparingInt(Coach::id))
                .toList();
    }

    int nextId() {
        return people.stream().mapToInt(Coach::id).max().orElse(0) + 1;
    }
}
