package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.model.field.FieldPreset;

import java.util.List;

/**
 * Sets the field of the user's side to a preset, or to one the user has adjusted.
 */
public class FieldChoice {
    public Long matchId;
    /** The preset to set, or, with positions, the one they were adjusted from, if any */
    public FieldPreset preset;

    /** Where the nine fielders are to stand, or {@code null} to set the preset */
    public List<org.merrihurst.subtletungsten.model.field.Position> positions;

    /** Who is to bowl the next over, as some presets differ with the bowler. Not needed during an over */
    public String bowlerName;

    /** What the page is showing */
    public Position position;

    public FieldChoice() {}
}
