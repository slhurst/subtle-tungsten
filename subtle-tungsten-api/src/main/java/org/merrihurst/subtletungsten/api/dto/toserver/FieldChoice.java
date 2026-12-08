package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.model.field.FieldPreset;

/**
 * Sets the field of the user's side to a preset.
 */
public class FieldChoice {
    public Long matchId;
    public FieldPreset preset;

    /** Who is to bowl the next over, as some presets differ with the bowler. Not needed during an over */
    public String bowlerName;

    /** What the page is showing */
    public Position position;

    public FieldChoice() {}
}
