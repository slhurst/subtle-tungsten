package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.field.FieldPreset;

import java.util.List;

/**
 * What the page needs for the user to set their side's field. Which presets are on offer depends on whether a spinner
 * is bowling, and between overs only the page knows who the user has in mind, so both lists are sent.
 *
 * @param current  the preset the field is set to, or was adjusted from, or {@code null} if it came from none
 * @param label    what to call the field set
 * @param pace     the presets to offer when a seamer is bowling
 * @param spin     the presets to offer when a spinner is bowling
 * @param spinners the names of the fielding side's spinners
 * @param bowler   who is bowling the over in progress, or {@code null} between overs
 */
public record FieldControls(FieldPreset current, String label, List<Preset> pace, List<Preset> spin,
                            List<String> spinners, String bowler) {

    /**
     * A preset on offer.
     *
     * @param description what the field is for, in a sentence
     */
    public record Preset(FieldPreset preset, String label, String description) {
    }
}
