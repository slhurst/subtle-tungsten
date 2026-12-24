package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.FieldControls;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.OverRate;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out the {@link FieldControls} for the side in the field.
 */
final class FieldOptions {

    private FieldOptions() {
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param wind the wind the next ball will be bowled in, or {@code null} in a calm
     */
    static FieldControls of(Innings innings, MatchState.WindArrow wind) {
        PartOver partOver = innings.getPartOver();
        Map<String, FieldControls.Choice> bowlers = new LinkedHashMap<>();
        for (Player player : innings.getBowlingTeam().players()) {
            FieldSetting setting = FieldViews.next(innings, player);
            bowlers.put(player.name(), new FieldControls.Choice(InningsView.view(innings, setting, player).withWind(wind),
                    setting.adjusted() ? null : setting.preset(), innings.getKeptFields().containsKey(player)));
        }
        Player striker = innings.nextStriker();
        BattingHand hand = striker == null ? BattingHand.RIGHT : striker.battingAttributes().hand();
        MatchType type = innings.getMatchType();
        return new FieldControls(
                // Presets only tell seam from spin, so one style of each stands for the rest
                presets(innings, BowlingStyle.FAST), presets(innings, BowlingStyle.FINGER_SPIN),
                innings.getBowlingTeam().players().stream()
                        .filter(p -> p.bowlingAttributes().style().isSpin()).map(Player::name).toList(),
                partOver == null ? null : partOver.bowler().name(),
                bowlers,
                Arrays.stream(Position.values())
                        .map(p -> new FieldControls.Spot(p.name(), p.label(), FieldViews.bearing(p.angle(), hand),
                                FieldViews.reach(p), p.isLegSide(), p.isBehindSquareOnLegSide(), p.isOutsideCircle()))
                        .toList(),
                new FieldControls.Limits(FieldRestrictions.maxOutsideCircle(type, innings.phase(),
                        OverRate.behind(innings)),
                        type.isMultiDay() ? Field.SIZE : FieldRestrictions.MAX_LEG_SIDE,
                        FieldRestrictions.MAX_BEHIND_SQUARE_ON_LEG_SIDE));
    }

    private static List<FieldControls.Preset> presets(Innings innings, BowlingStyle style) {
        return FieldPreset.suiting(innings.getMatchType(), innings.phase(), style).stream()
                .map(p -> new FieldControls.Preset(p, p.label(), p.description()))
                .toList();
    }
}
