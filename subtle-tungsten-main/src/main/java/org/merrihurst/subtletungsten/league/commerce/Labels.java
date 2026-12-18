package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.finance.BuildingProject;
import org.merrihurst.subtletungsten.league.finance.Concessions;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerLine;
import org.merrihurst.subtletungsten.league.finance.SlotType;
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

    /**
     * @return what a sponsor in a slot does for the club's concessions, in a sentence, or {@code null} if nothing
     */
    public static String perk(SponsorSlot slot, String sponsor) {
        if (Concessions.caterer(sponsor)) {
            return "Sells its own at the ground: spectators spend "
                    + Math.round((Concessions.CATERER_LIFT - 1) * 100) + "% more on food and drink.";
        }
        if (slot.type() == SlotType.KIT && Concessions.outfitter(sponsor)) {
            return "Stocks the club shop with replica kit: spectators spend "
                    + Math.round((Concessions.OUTFITTER_LIFT - 1) * 100) + "% more on merchandise.";
        }
        return null;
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

    public static String category(LedgerLine line) {
        if (!(line instanceof LedgerCategory category)) {
            return named(line);
        }
        return switch (category) {
            case MERIT -> "League position prize money";
            case PRIZE -> "Champions and promotion prizes";
            case CUP_PRIZE -> "Cup prize money";
            case CATERING -> "Food and drink";
            case MERCHANDISE -> "Programmes and the club shop";
            case DIVIDEND -> "Dividend to the owners";
            default -> named(category);
        };
    }

    private static String named(LedgerLine line) {
        String name = line.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * @return a short key for a sponsor's offer that a form can send back
     */
    public static String key(SponsorSlot slot, String sponsor) {
        return slot.type().name() + "|" + (slot.stand() == null ? "" : slot.stand()) + "|" + sponsor;
    }
}
