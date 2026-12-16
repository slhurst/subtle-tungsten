package org.merrihurst.subtletungsten.model;

import java.util.Map;

/**
 * What the players bring into a match from outside it, as a league's do: tiredness from earlier matches, how likely
 * bowling is to hurt them, how much the occasion weighs on them, and how sure of themselves their form has made them.
 * Players are named, as a match tells them apart by name. A match with no league around it has {@link #NONE}.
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
 * @param confidence how sure of themselves each player is from the matches before this one, from -1 to 1, as
 *                   {@code PlayerMind.confidence} has it: a run of scores or wickets lifts it, and a run of failures
 *                   lowers it. Anyone not listed has nothing to be sure or unsure of
 * @param history    who has got whom out in matches before this one
 */
public record MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves,
                           double knockRisk, Map<String, Double> confidence, HeadToHead history) {

    public static final MatchFitness NONE = new MatchFitness(Map.of(), Map.of(), Map.of());

    /**
     * What players bring into a match with no history between any of them.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves,
                        double knockRisk, Map<String, Double> confidence) {
        this(carried, overRisk, nerves, knockRisk, confidence, HeadToHead.NONE);
    }

    /**
     * What players bring into a match in which no batter retires hurt, with no confidence either way from the
     * matches before.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves) {
        this(carried, overRisk, nerves, 0);
    }

    /**
     * What players bring into a match from outside it, with no confidence either way from the matches before.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves,
                        double knockRisk) {
        this(carried, overRisk, nerves, knockRisk, Map.of());
    }

    public MatchFitness {
        if (!(knockRisk >= 0 && knockRisk < 1)) {
            throw new IllegalArgumentException("The chance of a knock is a probability, not " + knockRisk);
        }
        carried = Map.copyOf(carried);
        overRisk = Map.copyOf(overRisk);
        nerves = Map.copyOf(nerves);
        confidence = Map.copyOf(confidence);
        history = history == null ? HeadToHead.NONE : history;
    }

    /**
     * What players bring into an ordinary match, which nobody is nervous about.
     */
    public MatchFitness(Map<String, Double> carried, Map<String, Double> overRisk) {
        this(carried, overRisk, Map.of());
    }
}
