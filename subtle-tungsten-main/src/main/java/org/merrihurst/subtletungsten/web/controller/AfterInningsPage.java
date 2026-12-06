package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.match.TopPerformers;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The headlines of the pages shown after an innings: what has just happened and what's needed next, or how the match
 * ended.
 */
final class AfterInningsPage {

    private static final int BALLS_PER_OVER = 6;

    private AfterInningsPage() {
    }

    /**
     * @param scores the side's score in each of its innings, e.g. {@code 210 & 87/3 dec}
     */
    public record TeamScore(String name, String scores, boolean winner) {
    }

    /**
     * @param runs     the runs the side batting last needs to win
     * @param overs    the most overs it has to score them in
     * @param runRate  the runs it needs per over if it uses them all
     */
    public record Target(int runs, int overs, String runRate) {
    }

    /**
     * Puts the innings just finished, its best players, and the target if the chase comes next.
     *
     * @param scorecards a scorecard for each innings played
     */
    static void putBreak(Match match, List<Scorecard> scorecards, Map<String, Object> model) {
        Scorecard latest = scorecards.getLast();
        model.put("latest", latest);
        model.put("latestScore", score(latest));
        putPerformers(List.of(latest), model);
        if (match.isFinalInningsNext()) {
            Team chasing = match.nextBattingTeam();
            Team defending = chasing.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
            // Level isn't enough: the chasing side has to pass the other's total
            int runs = match.runsFor(defending) - match.runsFor(chasing) + 1;
            int overs = match.maxOversForNextInnings();
            model.put("target", new Target(runs, overs, Scorecard.formatRunsPerOver(runs, overs * BALLS_PER_OVER)));
        }
    }

    /**
     * @param scorecards a scorecard for each innings played
     */
    static void putResult(Match match, MatchResult result, List<Scorecard> scorecards, Map<String, Object> model) {
        if (result.drawn()) {
            model.put("headline", "Match drawn");
            int lost = match.oversLostToWeather();
            model.put("detail", "Time ran out after " + match.type().getDays() + " days."
                    + (lost == 0 ? "" : " The weather cost " + lost + (lost == 1 ? " over." : " overs.")));
        } else if (result.isTie()) {
            model.put("headline", "It's a tie!");
            model.put("detail", "The scores finished level.");
        } else {
            boolean won = result.winner().equals(match.playerTeam());
            model.put("headline", result.summary() + "!");
            model.put("detail", won ? "Congratulations, your side won." : "Your side was beaten.");
            model.put("won", won);
        }
        // The side that batted first is listed first
        Team first = match.inningses().getFirst().getBattingTeam();
        Team second = first.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        model.put("teamScores", List.of(teamScore(first, result, scorecards), teamScore(second, result, scorecards)));
        putPerformers(scorecards, model);
    }

    private static TeamScore teamScore(Team team, MatchResult result, List<Scorecard> scorecards) {
        String scores = scorecards.stream().filter(c -> c.battingTeamName().equals(team.name()))
                .map(AfterInningsPage::score)
                .collect(Collectors.joining(" & "));
        // A side can win by an innings having batted once, but it has always batted
        return new TeamScore(team.name(), scores, team.equals(result.winner()));
    }

    /**
     * @return an innings' score as cricket writes it, without the wickets if the side was all out
     */
    private static String score(Scorecard card) {
        // Ten wickets end an innings, so there's no need to say so
        String score = card.wickets() == 10 ? Integer.toString(card.runs()) : card.runs() + "/" + card.wickets();
        return card.declared() ? score + " dec" : score;
    }

    private static void putPerformers(List<Scorecard> scorecards, Map<String, Object> model) {
        TopPerformers top = TopPerformers.of(scorecards);
        model.put("topBatters", top.batters());
        model.put("topBowlers", top.bowlers());
        model.put("anyBatters", !top.batters().isEmpty());
        model.put("anyBowlers", !top.bowlers().isEmpty());
    }
}
