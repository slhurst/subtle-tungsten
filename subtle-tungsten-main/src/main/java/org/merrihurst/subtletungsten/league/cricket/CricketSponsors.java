package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorSlots;

import java.util.List;

/**
 * What a cricket club sells to sponsors: the core's shirt, kit, ground and stands, and cricket's own T20 shirt and
 * boundary boards, which {@link CareerOccasions} dresses a ground with.
 */
public final class CricketSponsors {

    /** The shirt a club wears in T20 matches, whose sponsor's name is on it then instead of the main one's. */
    public static final SlotType T20_SHIRT = new SlotType("T20_SHIRT", "T20 shirt", 0.45);
    public static final SlotType BOUNDARY_BOARDS = new SlotType("BOUNDARY_BOARDS", "Boundary boards", 0.4);

    /** In the order their offers have always been drawn. */
    public static final SponsorSlots SLOTS = new SponsorSlots(List.of(SlotType.SHIRT, T20_SHIRT, SlotType.KIT,
            SlotType.GROUND_NAME, SlotType.STAND_NAME, BOUNDARY_BOARDS));

    private CricketSponsors() {
    }
}
