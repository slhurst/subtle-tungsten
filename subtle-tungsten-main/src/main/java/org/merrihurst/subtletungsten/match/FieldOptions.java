package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.FieldControls;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.Optional;

/**
 * Works out the {@link FieldControls} for the side in the field.
 */
final class FieldOptions {

    private FieldOptions() {
    }

    /**
     * Call it while holding the innings' lock.
     */
    static FieldControls of(Innings innings) {
        Optional<FieldSetting> set = innings.getField();
        // Until a field is set, the side has the standard one
        FieldPreset current = set.isPresent() ? set.get().preset() : FieldPreset.STANDARD;
        PartOver partOver = innings.getPartOver();
        return new FieldControls(current, current == null ? "Custom" : current.label(),
                // Presets only tell seam from spin, so one style of each stands for the rest
                presets(innings, BowlingStyle.FAST), presets(innings, BowlingStyle.FINGER_SPIN),
                innings.getBowlingTeam().players().stream()
                        .filter(p -> p.bowlingAttributes().style().isSpin()).map(Player::name).toList(),
                partOver == null ? null : partOver.bowler().name());
    }

    private static List<FieldControls.Preset> presets(Innings innings, BowlingStyle style) {
        return FieldPreset.suiting(innings.getMatchType(), innings.phase(), style).stream()
                .map(p -> new FieldControls.Preset(p, p.label(), p.description()))
                .toList();
    }
}
