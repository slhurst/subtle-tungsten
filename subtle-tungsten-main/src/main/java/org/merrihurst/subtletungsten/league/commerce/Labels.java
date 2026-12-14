package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.finance.BuildingProject;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;

import java.util.Locale;

/**
 * Words for the things the money pages show.
 */
public final class Labels {

    private Labels() {
    }

    public static String slot(SponsorSlot slot) {
        return switch (slot.type()) {
            case SHIRT -> "Main shirt";
            case T20_SHIRT -> "T20 shirt";
            case KIT -> "Kit supplier";
            case GROUND_NAME -> "Ground name";
            case STAND_NAME -> "Name of the " + slot.stand();
            case BOUNDARY_BOARDS -> "Boundary boards";
        };
    }

    public static String project(BuildingProject project) {
        return switch (project.kind()) {
            case NEW_STAND -> "a new " + project.stand() + " of " + project.amount() + " seats";
            case EXTEND_STAND -> project.amount() + " more seats in the " + project.stand();
            case FLOODLIGHTS -> "floodlights";
            case HOSPITALITY -> project.amount() + " hospitality " + (project.amount() == 1 ? "box" : "boxes");
            case PAVILION -> "a better pavilion";
        };
    }

    public static String category(LedgerCategory category) {
        return switch (category) {
            case MERIT -> "League position prize money";
            case PRIZE -> "Champions and promotion prizes";
            case CUP_PRIZE -> "Cup prize money";
            default -> {
                String name = category.name().toLowerCase(Locale.ROOT).replace('_', ' ');
                yield Character.toUpperCase(name.charAt(0)) + name.substring(1);
            }
        };
    }

    /**
     * @return a short key for a sponsor's offer that a form can send back
     */
    public static String key(SponsorSlot slot, String sponsor) {
        return slot.type().name() + "|" + (slot.stand() == null ? "" : slot.stand()) + "|" + sponsor;
    }
}
