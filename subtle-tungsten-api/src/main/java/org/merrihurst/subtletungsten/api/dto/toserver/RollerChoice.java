package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.model.pitch.Roller;

/**
 * The roller the user wants on the pitch before their side bats on.
 */
public class RollerChoice {
    public Long matchId;
    public Roller roller;

    /** What the page is showing */
    public Position position;

    public RollerChoice() {}
}
