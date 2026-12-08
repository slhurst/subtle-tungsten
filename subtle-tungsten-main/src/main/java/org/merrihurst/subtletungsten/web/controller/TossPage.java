package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.engine.ball.PitchCondition;
import org.merrihurst.subtletungsten.engine.ball.WeatherCondition;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Map;

/**
 * What the match start page shows: who's playing, and how the toss went if the coin has been tossed.
 */
final class TossPage {

    private TossPage() {
    }

    /**
     * @param kept        whether the XI selection was resubmitted with changes the match is too far along to take
     * @param saveWarning what to tell the user if the match isn't being saved, otherwise {@code null}
     */
    static void put(Match match, boolean kept, String saveWarning, Map<String, Object> model) {
        MainController.putSaveWarning(saveWarning, model);
        model.put("playerTeam", match.playerTeam().name());
        model.put("oppositionTeam", match.opposingTeam().name());
        model.put("playerTeamId", match.playerTeam().id());
        model.put("oppositionTeamId", match.opposingTeam().id());
        model.put("matchId", match.id());
        model.put("format", match.type().getLabel());
        model.put("formatDetail", describe(match));
        model.put("forecast", WeatherCondition.forecast(match.weather())
                + PitchCondition.report(match.surface().type()));
        int lost = match.oversLostToWeather();
        if (lost > 0) {
            model.put("delay", "Rain has delayed the start: " + (match.type().isMultiDay() ? "the match has lost "
                    : "each side has lost ") + lost + (lost == 1 ? " over." : " overs."));
        }
        model.put("playerXi", xi(match.playerTeam()));
        model.put("oppositionXi", xi(match.opposingTeam()));
        // Only a tossed match keeps its XIs, whatever the address says
        model.put("kept", kept && match.toss() != null);
        if (match.toss() != null) {
            model.put("toss", MainController.TossResult.of(match, saveWarning));
        }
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
        MatchType type = match.type();
        if (type.isMultiDay()) {
            return "Two innings a side over " + type.getDays() + " days of " + type.getOversPerDay() + " overs";
        }
        return "One innings a side of " + match.oversPerInnings() + " overs";
    }
}
