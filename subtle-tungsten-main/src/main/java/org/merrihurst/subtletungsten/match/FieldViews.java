package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.FieldReader;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.UnorthodoxThreat;
import org.merrihurst.subtletungsten.engine.ball.WindCondition;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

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
            return new FieldSetting(FieldPreset.STANDARD.field(phase, style)
                    .thinnedTo(innings.getBowlingTeam().fielders()), FieldPreset.STANDARD);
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
                FieldPreset.STANDARD.field(innings.phase(), bowler.bowlingAttributes().style())
                        .thinnedTo(innings.getBowlingTeam().fielders()), FieldPreset.STANDARD));
    }

    /**
     * @return the field a ball was bowled to, as the batter who faced it saw it
     */
    static MatchState.FieldView view(FieldSetting setting, FieldPlacement placement, BattingHand hand) {
        return view(setting, placement, hand, null);
    }

    /**
     * @param reading what the batter facing makes of the field, or {@code null} if nothing
     */
    static MatchState.FieldView view(FieldSetting setting, FieldPlacement placement, BattingHand hand,
                                     String reading) {
        FieldPreset preset = setting.preset();
        String label = preset == null ? "Custom"
                : !setting.adjusted() ? preset.label() : "Custom (from " + preset.label() + ")";
        return new MatchState.FieldView(preset == null ? null : preset.name(), label,
                setting.field().positions().stream().map(position -> {
                    Player player = placement.players().get(position);
                    return new MatchState.Fielder(position.name(), position.label(),
                            player == null ? null : player.name(), bearing(position.angle(), hand), reach(position));
                }).toList(), reading, null);
    }

    /**
     * @param wind    the wind the over is bowled in
     * @param towards the end it's bowled towards
     * @return the wind as the page draws it, or {@code null} in a calm
     */
    static MatchState.WindArrow wind(Wind wind, End towards) {
        return wind.calm() ? null
                : new MatchState.WindArrow(WindCondition.bearing(wind, towards), (int) Math.round(wind.mph()));
    }

    /**
     * @param striker who faces the next ball, or {@code null} if a new batter is still to come in
     * @return what the striker makes of the field they'll face next, as their mind decides it in the engine (see
     * {@link FieldReader}), or failing that the unorthodox shot they've been playing to this bowler's kind (see
     * {@link UnorthodoxThreat}), or {@code null} if nothing
     */
    static String reading(Innings innings, FieldSetting setting, Player bowler, Player striker) {
        if (striker == null) {
            return null;
        }
        Field standard = FieldPreset.STANDARD.field(innings.phase(), bowler.bowlingAttributes().style());
        FieldReading reading = FieldReader.read(setting.field(), standard, innings.getMatchType(),
                innings.getAggression(striker), innings.ballsFaced(striker, innings.getPartOver()),
                striker.battingAttributes(), bowler.bowlingAttributes().speedInMph());
        if (reading != FieldReading.NONE) {
            return striker.name() + " is " + reading.description();
        }
        PartOver current = innings.getPartOver() != null ? innings.getPartOver()
                : PartOver.start(bowler, striker, innings.nextNonStriker());
        return UnorthodoxThreat.of(innings, current, striker)
                .map(threat -> striker.name() + " is " + threat.description()).orElse(null);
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
        return Strokeplay.reach(position);
    }
}
