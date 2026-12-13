package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.engine.ball.PitchCondition;
import org.merrihurst.subtletungsten.engine.ball.WeatherCondition;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;

/**
 * What the match start page shows: who's playing, and how the toss went if the coin has been tossed.
 */
final class TossPage {

    private TossPage() {
    }

    /**
     * The match start page.
     *
     * @param saveWarning what to tell the user if the match isn't being saved, if it isn't
     * @param delay       how much play rain has cost before the start, if it has
     * @param kept        whether the XI selection was resubmitted with changes the match is too far along to take
     * @param toss        how the toss went, if the coin has been tossed
     * @param elsewhere   whether the page was sent here because the match was played on without it
     */
    record Page(String saveWarning, String playerTeam, String oppositionTeam, long playerTeamId,
                long oppositionTeamId, long matchId, String format, String formatDetail, String forecast,
                String delay, List<XiPlayer> playerXi, List<XiPlayer> oppositionXi, boolean kept,
                MainController.TossResult toss, boolean elsewhere) {
    }

    static Page of(Match match, boolean kept, String saveWarning, boolean elsewhere) {
        int lost = match.oversLostToWeather();
        String delay = lost > 0 ? "Rain has delayed the start: " + (match.type().isMultiDay()
                ? "the match has lost " : "each side has lost ") + lost + (lost == 1 ? " over." : " overs.") : null;
        return new Page(saveWarning, match.playerTeam().name(), match.opposingTeam().name(), match.playerTeam().id(),
                match.opposingTeam().id(), match.id(), match.type().getLabel(), describe(match),
                WeatherCondition.forecast(match.weather()) + PitchCondition.report(match.surface().type()), delay,
                xi(match.playerTeam()), xi(match.opposingTeam()),
                // Only a tossed match keeps its XIs, whatever the address says
                kept && match.toss() != null,
                match.toss() == null ? null : MainController.TossResult.of(match, saveWarning), elsewhere);
    }

    /**
     * A member of an XI, in batting order.
     */
    public record XiPlayer(String name, boolean keeper) {
    }

    private static List<XiPlayer> xi(Team team) {
        return team.players().stream().map(p -> new XiPlayer(p.name(), p.equals(team.wicketkeeper()))).toList();
    }

    private static String describe(Match match) {
        // The neutral ground is where every match was before grounds were kept, so it goes without saying
        String at = match.ground().equals(MatchGround.NEUTRAL) ? "" : ", at " + match.ground().name();
        MatchType type = match.type();
        if (type.isMultiDay()) {
            return "Two innings a side over " + type.getDays() + " days of " + type.getOversPerDay() + " overs" + at;
        }
        return "One innings a side of " + match.oversPerInnings() + " overs" + at;
    }
}
