package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.OptionalInt;

/**
 * The overs and resources (see {@link RainRule}) each side of a limited-overs match has, as the stoppages so far
 * leave them, and what follows from that for the target, the par score and the innings being played.
 */
record RainAllotment(int first, int second, double firstResources, double secondResources) {

    /**
     * Works out what the weather has left each side, from the stoppages play has got to: one that hasn't come yet
     * changes nothing. A delayed start takes the same from both sides. Time lost during the first innings is shared
     * between them as evenly as the overs already bowled allow, and time lost after it comes off the second.
     */
    static RainAllotment of(Match match) {
        MatchType type = match.type();
        ImmutableList<Innings> inningses = match.inningses();
        RainRule rule = ruleOf(match);
        int first = type.getMaxOvers();
        int second = type.getMaxOvers();
        double firstResources = 1;
        double secondResources = 1;
        int bowled = match.oversBowled();
        Innings opening = inningses.isEmpty() ? null : inningses.getFirst();
        int openingOvers = opening == null ? 0 : opening.getOvers().size();
        for (Stoppage stoppage : match.weather().stoppages()) {
            int from = stoppage.from();
            int lost = stoppage.overs();
            // Stoppages come in order, so none after this one has been reached either
            if (from > 0 && from > bowled) {
                break;
            }
            int firstAfter = first;
            int secondAfter;
            int facedFirst = Math.min(from, openingOvers);
            int facedSecond = Math.max(0, from - openingOvers);
            if (from == 0) {
                firstAfter = Math.max(0, first - lost);
                secondAfter = Math.max(0, second - lost);
            } else if (from < openingOvers || from == openingOvers && from < first
                    && !opening.isAllOut() && !opening.isDeclared()) {
                // Only an innings that has been started gets here, as overs have been bowled
                int fromFirst = Math.min(Math.ceilDiv(lost, 2), first - from);
                firstAfter = first - fromFirst;
                secondAfter = Math.max(0, second - Math.max(fromFirst, lost - fromFirst));
                facedSecond = 0;
            } else {
                secondAfter = Math.max(facedSecond, second - lost);
            }
            if (firstAfter < first) {
                firstResources -= rule.resourcesLost(first - facedFirst, firstAfter - facedFirst,
                        wicketsAfter(inningses, 0, facedFirst));
            }
            secondResources -= rule.resourcesLost(second - facedSecond, secondAfter - facedSecond,
                    wicketsAfter(inningses, 1, facedSecond));
            first = firstAfter;
            second = secondAfter;
        }
        return new RainAllotment(first, second, firstResources, secondResources);
    }

    /**
     * @return the rule fitted to the match's own game, as women's innings are worth fewer runs than men's
     */
    private static RainRule ruleOf(Match match) {
        return RainRule.of(match.type(), match.category());
    }

    /**
     * @return the wickets the innings at that index had lost after that many overs, or 0 if it hasn't started
     */
    private static int wicketsAfter(ImmutableList<Innings> inningses, int inningsIndex, int overs) {
        if (inningsIndex >= inningses.size()) {
            return 0;
        }
        return (int) inningses.get(inningsIndex).getOvers().stream().limit(overs)
                .flatMap(over -> over.ballResults().stream())
                .filter(BallResult::wicket)
                .count();
    }

    static int target(Match match) {
        RainAllotment allotment = of(match);
        int firstRuns = match.inningses().getFirst().getRuns();
        return ruleOf(match).target(firstRuns, allotment.firstResources(), allotment.secondResources());
    }

    static OptionalInt parScore(Match match) {
        Innings latest = match.getLatestInnings();
        if (match.type().isMultiDay() || match.inningses().size() != match.totalInningses()
                || latest.getStatus() == InningsStatus.COMPLETE) {
            return OptionalInt.empty();
        }
        RainAllotment allotment = of(match);
        return OptionalInt.of(ruleOf(match).parScore(match.inningses().getFirst().getRuns(),
                allotment.firstResources(), allotment.secondResources(),
                Math.max(0, allotment.second() - latest.getOvers().size()), latest.getWickets()));
    }

    static void apply(Match match) {
        MatchType type = match.type();
        if (type.isMultiDay() || match.inningses().isEmpty()) {
            return;
        }
        Innings latest = match.getLatestInnings();
        RainAllotment allotment = of(match);
        boolean chase = match.inningses().size() == match.totalInningses();
        if (latest.getStatus() == InningsStatus.COMPLETE
                || allotment.first() == type.getMaxOvers() && allotment.second() == type.getMaxOvers()) {
            return;
        }
        if (chase) {
            latest.setRunsToWin(target(match));
            // A revised target can be one the side has already passed
            boolean passed = latest.getRuns() >= latest.getRunsToWin();
            latest.cutShort(passed ? latest.getOvers().size() : allotment.second());
        } else {
            // With too little left for the chase to count, there's no more to play
            latest.cutShort(allotment.second() < type.fewestOvers() ? latest.getOvers().size() : allotment.first());
        }
    }
}
