package org.merrihurst.subtletungsten.model;

import java.util.Map;

/**
 * What the players bring into a match from outside it, as a league's do: tiredness from earlier matches, how likely
 * bowling is to hurt them, and how much the occasion weighs on them. Players are named, as a match tells them apart by
 * name. A match with no league around it has {@link #NONE}.
 *
 * @param carried  the overs of a fast bowler's effort each player still feels from earlier matches (as
 *                 {@code Workload.Tiredness.workload}); anyone not listed starts fresh
 * @param overRisk the chance that bowling an over hurts each player when fresh; tiredness makes it likelier. Anyone
 *                 not listed is never hurt, so with none listed injuries are off
 * @param nerves   how much the occasion weighs on each player, as {@code PlayerMind.nerves} has it: a derby, on a
 *                 player who has been at the club a long time and feels it. Anyone not listed feels nothing of it
 */
public record MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves) {

    public static final MatchFitness NONE = new MatchFitness(Map.of(), Map.of(), Map.of());

    public MatchFitness {
        carried = Map.copyOf(carried);
        overRisk = Map.copyOf(overRisk);
        nerves = nerves == null ? Map.of() : Map.copyOf(nerves);
    }

    /**
     * What players bring into an ordinary match, which nobody is nervous about.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk) {
        this(carried, overRisk, Map.of());
    }
}
