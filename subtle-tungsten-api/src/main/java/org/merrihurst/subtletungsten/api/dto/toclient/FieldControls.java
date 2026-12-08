package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.field.FieldPreset;

import java.util.List;
import java.util.Map;

/**
 * What the page needs for the user to set their side's field. Which presets are on offer depends on whether a spinner
 * is bowling, and between overs only the page knows who the user has in mind, so both lists are sent, and the field
 * each of the side would bowl to.
 *
 * @param pace     the presets to offer when a seamer is bowling
 * @param spin     the presets to offer when a spinner is bowling
 * @param spinners the names of the fielding side's spinners
 * @param bowler   who is bowling the over in progress, or {@code null} between overs
 * @param bowlers  by name, the field each of the fielding side would bowl the next ball to
 * @param spots    everywhere a fielder can stand, for the batter facing
 * @param limits   the fielding restrictions on the next ball
 */
public record FieldControls(List<Preset> pace, List<Preset> spin, List<String> spinners, String bowler,
                            Map<String, Choice> bowlers, List<Spot> spots, Limits limits) {

    /**
     * A preset on offer.
     *
     * @param description what the field is for, in a sentence
     */
    public record Preset(FieldPreset preset, String label, String description) {
    }

    /**
     * @param current the preset the field is, or {@code null} if it has been adjusted
     * @param kept    whether a field is kept for the bowler
     */
    public record Choice(MatchState.FieldView field, FieldPreset current, boolean kept) {
    }

    /**
     * A place a fielder can stand, placed as a {@link MatchState.Shot} is, and which restrictions it counts towards.
     *
     * @param position the name of the field {@code Position}
     */
    public record Spot(String position, String label, int bearing, int reach, boolean legSide,
                       boolean behindSquareLeg, boolean outsideCircle) {
    }

    /**
     * The most fielders allowed in each part of the ground.
     */
    public record Limits(int outsideCircle, int legSide, int behindSquareLeg) {
    }
}
