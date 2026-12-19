package org.merrihurst.career.finance;

import java.util.Objects;

/**
 * A kind of sponsorship a club sells, as its sport has it ({@link SponsorSlots}). The core offers the kinds any club
 * with a shirt and a ground has, and its rules name a few of them (a kit supplier stocks the shop, a stand is named
 * one at a time); a sport adds its own, as cricket does its boundary boards.
 *
 * @param key      what a save and a page's form call it, unique among the sport's: {@code SHIRT}
 * @param label    what it's called on the sponsors page, with a capital: "Main shirt". For a kind sold once for each
 *                 stand, {@code %s} stands for the stand's name
 * @param worth    its worth beside the main shirt sponsorship
 * @param perStand whether it's sold once for each of the club's stands, rather than once
 */
public record SlotType(String key, String label, double worth, boolean perStand) {

    public static final SlotType SHIRT = new SlotType("SHIRT", "Main shirt", 1, false);
    public static final SlotType KIT = new SlotType("KIT", "Kit supplier", 0.35, false);
    public static final SlotType GROUND_NAME = new SlotType("GROUND_NAME", "Ground name", 0.7, false);
    public static final SlotType STAND_NAME = new SlotType("STAND_NAME", "Name of the %s", 0.1, true);

    public SlotType {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(label, "label");
        if (key.isBlank()) {
            throw new IllegalArgumentException("A kind of sponsorship needs a key");
        }
        if (!Double.isFinite(worth) || worth <= 0) {
            throw new IllegalArgumentException(key + "'s worth must be positive");
        }
        if (perStand != label.contains("%s")) {
            throw new IllegalArgumentException(key + "'s label names the stand, as %s, if and only if it's a stand's");
        }
    }

    /**
     * A kind of sponsorship sold once.
     */
    public SlotType(String key, String label, double worth) {
        this(key, label, worth, false);
    }

    @Override
    public String toString() {
        return key;
    }
}
