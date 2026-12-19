package org.merrihurst.career.commerce;

import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.finance.Concessions;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.finance.LedgerLine;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorSlot;
import org.merrihurst.career.sport.Glossary;

import java.util.Locale;

/**
 * Words for the things the money pages show.
 */
public final class Labels {

    private Labels() {
    }

    public static String slot(SponsorSlot slot) {
        return slot.type().perStand() ? String.format(Locale.UK, slot.type().label(), slot.stand())
                : slot.type().label();
    }

    /**
     * @return what a sponsor in a slot does for the club's concessions, in a sentence, or {@code null} if nothing
     */
    public static String perk(SponsorSlot slot, String sponsor) {
        if (Concessions.caterer(sponsor)) {
            return "Sells its own at the ground: spectators spend "
                    + Math.round((Concessions.CATERER_LIFT - 1) * 100) + "% more on food and drink.";
        }
        if (slot.type().equals(SlotType.KIT) && Concessions.outfitter(sponsor)) {
            return "Stocks the club shop with replica kit: spectators spend "
                    + Math.round((Concessions.OUTFITTER_LIFT - 1) * 100) + "% more on merchandise.";
        }
        return null;
    }

    /**
     * @param glossary the club's sport's words, which name its facilities
     */
    public static String project(BuildingProject project, Glossary glossary) {
        return switch (project.kind()) {
            case NEW_STAND -> "a new " + project.stand() + " of " + project.amount() + " seats";
            case EXTEND_STAND -> project.amount() + " more seats in the " + project.stand();
            case FLOODLIGHTS -> "floodlights";
            case HOSPITALITY -> project.amount() + " hospitality " + (project.amount() == 1 ? "box" : "boxes");
            case FACILITIES -> "a better " + glossary.facilities();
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
        return slot.type().key() + "|" + (slot.stand() == null ? "" : slot.stand()) + "|" + sponsor;
    }
}
