package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.records.PlayerOfTheMatch;
import org.merrihurst.subtletungsten.match.TopPerformers;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The headlines of the pages shown after an innings: what has just happened and what's needed next, or how the match
 * ended.
 */
final class AfterInningsPage {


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
     * The best batters and bowlers of the innings shown.
     */
    record Performers(List<TopPerformers.Performance> topBatters, List<TopPerformers.Performance> topBowlers,
                      boolean anyBatters, boolean anyBowlers) implements PageModel.Part {
    }

    /**
     * The headline of the page between innings: the innings just finished, its best players, and the target if the
     * chase comes next.
     *
     * @param target what the side batting last needs, if it bats next
     */
    record Break(Scorecard latest, String latestScore, Performers performers, Target target)
            implements PageModel.Part {
    }

    /**
     * The user's choice to forfeit their side's next innings.
     *
     * @param consequence what it leaves both sides to do, for the user to confirm
     */
    record Forfeit(String consequence) {
    }

    /**
     * @return what forfeiting would do, or {@code null} if the user's side can't
     */
    static Forfeit forfeit(Match match) {
        Team side = match.playerTeam();
        if (!match.canForfeit(side)) {
            return null;
        }
        String other = match.opposingTeam().name();
        int lead = match.leadOf(side);
        if (match.inningses().size() == 2) {
            return new Forfeit(other + " will need " + (lead + 1) + " to win, with at most "
                    + match.maxOversForNextInnings() + " overs left in the match.");
        }
        return new Forfeit(-lead >= match.type().getFollowOnLead()
                ? other + " will lead by " + -lead + ", and can make your side follow on."
                : other + " will bat again at once, leading by " + -lead + ".");
    }

    /**
     * The headline of the page at the end of a match: how it ended, each side's scores and the match's best players.
     *
     * @param won whether the user's side won, if the match was won or lost rather than drawn or tied
     */
    record Result(String headline, String detail, Boolean won, List<TeamScore> teamScores,
                  PlayerOfTheMatch.Named playerOfMatch, Performers performers) implements PageModel.Part {
    }

    /**
     * @param scorecards a scorecard for each innings played
     */
    static Break breakOf(Match match, List<Scorecard> scorecards) {
        Scorecard latest = scorecards.getLast();
        Target target = null;
        if (match.isFinalInningsNext()) {
            Team chasing = match.nextBattingTeam();
            Team defending = chasing.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
            // Level isn't enough: the chasing side has to pass the other's total
            int runs = match.runsFor(defending) - match.runsFor(chasing) + 1;
            int overs = match.maxOversForNextInnings();
            target = new Target(runs, overs, Scorecard.formatRunsPerOver(
                    Math.max(0, runs - match.penaltiesOwedTo(chasing)),
                    overs * match.type().ballsPerOver(), match.type().ballsPerOver()));
        }
        return new Break(latest, score(latest, match.getLatestInnings().getWicketsToLose()), performers(List.of(latest)), target);
    }

    /**
     * As {@link #result(Match, MatchResult, List)}, for a match that may have been settled by super overs.
     */
    static Result result(Match match, MatchResult result, List<Scorecard> scorecards, SuperOvers superOvers) {
        Result played = result(match, result, scorecards);
        if (match.isSuperOver()) {
            // Nobody's figures in it count, so nobody is the player of it
            return new Result(played.headline(), played.detail(), played.won(), played.teamScores(), null,
                    played.performers());
        }
        if (superOvers.winner().isEmpty()) {
            return played;
        }
        boolean won = superOvers.winner().get().equals(match.playerTeam());
        return new Result(superOvers.summary(), won ? "Congratulations, your side won." : "Your side was beaten.", won,
                played.teamScores(), played.playerOfMatch(), played.performers());
    }

    /**
     * @param scorecards a scorecard for each innings played
     */
    static Result result(Match match, MatchResult result, List<Scorecard> scorecards) {
        // The side that batted first is listed first
        Team first = match.inningses().getFirst().getBattingTeam();
        Team second = first.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        List<TeamScore> teamScores = List.of(teamScore(first, result, scorecards),
                teamScore(second, result, scorecards));
        if (result.noResult()) {
            return new Result("No result", "Rain ended the match before either side could win it.", null, teamScores,
                    PlayerOfTheMatch.of(match, result).orElse(null), performers(scorecards));
        }
        if (result.drawn()) {
            int lost = match.oversLostToWeather();
            return new Result("Match drawn", "Time ran out after " + match.type().getDays() + " days."
                    + (lost == 0 ? "" : " The weather cost " + lost + (lost == 1 ? " over." : " overs.")), null,
                    teamScores, PlayerOfTheMatch.of(match, result).orElse(null), performers(scorecards));
        }
        if (result.isTie()) {
            return new Result(match.isSuperOver() ? "Super over tied" : "It's a tie!", "The scores finished level.", null, teamScores, PlayerOfTheMatch.of(match, result).orElse(null), performers(scorecards));
        }
        boolean won = result.winner().equals(match.playerTeam());
        // Only a win is cheered: an exclamation over the other side's margin read as if the user had won
        return new Result(result.summary() + (won ? "!" : "."),
                won ? "Congratulations, your side won." : "Your side was beaten.",
                won, teamScores, PlayerOfTheMatch.of(match, result).orElse(null),
                performers(scorecards));
    }

    private static TeamScore teamScore(Team team, MatchResult result, List<Scorecard> scorecards) {
        String scores = scorecards.stream().filter(c -> c.battingTeamName().equals(team.name()))
                .map(card -> score(card, team.players().size() - 1))
                .collect(Collectors.joining(" & "));
        // A side can win by an innings having batted once, but it has always batted
        return new TeamScore(team.name(), scores, team.equals(result.winner()));
    }

    /**
     * @param wicketsToLose how many the side had: ten, or fewer if it was short of players
     * @return an innings' score as cricket writes it, without the wickets if the side was all out
     */
    private static String score(Scorecard card, int wicketsToLose) {
        if (card.forfeited()) {
            return "forfeited";
        }
        String score = card.wickets() == wicketsToLose ? Integer.toString(card.runs()) : card.runs() + "/" + card.wickets();
        return card.declared() ? score + " dec" : score;
    }

    private static Performers performers(List<Scorecard> scorecards) {
        TopPerformers top = TopPerformers.of(scorecards);
        return new Performers(top.batters(), top.bowlers(), !top.batters().isEmpty(), !top.bowlers().isEmpty());
    }
}
