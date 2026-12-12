package org.merrihurst.subtletungsten.model;

import java.util.Map;

/**
 * What the players bring into a match from outside it, as a league's do: tiredness from earlier matches, and how
 * likely bowling is to hurt them. Players are named, as a match tells them apart by name. A match with no league
 * around it has {@link #NONE}.
 *
 * @param carried  the overs of a fast bowler's effort each player still feels from earlier matches (as
 *                 {@code Workload.Tiredness.workload}); anyone not listed starts fresh
 * @param overRisk the chance that bowling an over hurts each player when fresh; tiredness makes it likelier. Anyone
 *                 not listed is never hurt, so with none listed injuries are off
 */
public record MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk) {

    public static final MatchFitness NONE = new MatchFitness(Map.of(), Map.of());

    public MatchFitness {
        carried = Map.copyOf(carried);
        overRisk = Map.copyOf(overRisk);
    }
}
