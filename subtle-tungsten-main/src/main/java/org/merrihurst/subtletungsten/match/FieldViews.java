package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.Optional;

/**
 * Works out the field each ball was bowled to, and describes fields to the page.
 */
final class FieldViews {

    private FieldViews() {
    }

    /**
     * @param ball   the index, from 0, of a ball of the innings, wides and no-balls included
     * @param over   which over of the innings it's in, counting from 0
     * @param bowler who bowls it
     * @return the field set for the ball, or the standard one if none was
     */
    static FieldSetting setting(Innings innings, int ball, int over, Player bowler) {
        return innings.fieldAt(ball).orElseGet(() -> {
            InningsPhase phase = InningsPhase.of(innings.getMatchType(), innings.getMaxOvers(), over);
            BowlingStyle style = bowler.bowlingAttributes().style();
            return new FieldSetting(FieldPreset.STANDARD.field(phase, style), FieldPreset.STANDARD);
        });
    }

    /**
     * @return the field the bowler would bowl the next ball to, on the user's side: during an over the one set, and
     * between overs the one their over would start with
     */
    static FieldSetting next(Innings innings, Player bowler) {
        Optional<FieldSetting> set = innings.getPartOver() == null
                ? UserCaptain.fieldToStartAnOver(innings, bowler) : innings.getField();
        return set.orElseGet(() -> new FieldSetting(
                FieldPreset.STANDARD.field(innings.phase(), bowler.bowlingAttributes().style()), FieldPreset.STANDARD));
    }

    static MatchState.FieldView view(FieldSetting setting, FieldPlacement placement, BattingHand hand) {
        FieldPreset preset = setting.preset();
        String label = preset == null ? "Custom"
                : !setting.adjusted() ? preset.label() : "Custom (from " + preset.label() + ")";
        return new MatchState.FieldView(preset == null ? null : preset.name(), label,
                setting.field().positions().stream().map(position -> {
                    Player player = placement.players().get(position);
                    return new MatchState.Fielder(position.name(), position.label(),
                            player == null ? null : player.name(), bearing(position.angle(), hand), reach(position));
                }).toList());
    }

    /**
     * @param angle from straight past the bowler, positive to the off side
     * @return the angle clockwise as seen from behind the batter: a right-hander's off side is on the right, and a
     * left-hander's on the left
     */
    static int bearing(int angle, BattingHand hand) {
        return Math.floorMod(hand == BattingHand.LEFT ? -angle : angle, 360);
    }

    /**
     * @return how far from the bat a fielder there stands, as a percentage of the way to the boundary, as a
     * {@link MatchState.Shot}'s reach is. The slips and gully stand back, and the ring is inside the circle drawn
     */
    static int reach(Position position) {
        return switch (position.depth()) {
            case CLOSE -> switch (position) {
                case FIRST_SLIP, SECOND_SLIP, THIRD_SLIP, FOURTH_SLIP, GULLY -> 28;
                case LEG_SLIP, LEG_GULLY -> 23;
                default -> 13;
            };
            case RING -> 40;
            case DEEP -> 90;
        };
    }
}
