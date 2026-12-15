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
 * @param knockRisk the chance that a ball from a bowler of {@code Knocks.REFERENCE_MPH} hurts the batter enough to
 *                  retire, before what makes it likelier or less so. With none, nobody retires hurt and nothing is
 *                  drawn for it
 */
public record MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves,
                           double knockRisk) {

    public static final MatchFitness NONE = new MatchFitness(Map.of(), Map.of(), Map.of());

    /**
     * What players bring into a match in which no batter retires hurt.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves) {
        this(carried, overRisk, nerves, 0);
    }

    public MatchFitness {
        if (!(knockRisk >= 0 && knockRisk < 1)) {
            throw new IllegalArgumentException("The chance of a knock is a probability, not " + knockRisk);
        }
        carried = Map.copyOf(carried);
        overRisk = Map.copyOf(overRisk);
        nerves = Map.copyOf(nerves);
    }

    /**
     * What players bring into an ordinary match, which nobody is nervous about.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk) {
        this(carried, overRisk, Map.of());
    }
}
