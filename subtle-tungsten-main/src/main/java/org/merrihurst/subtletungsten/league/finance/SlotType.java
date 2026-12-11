package org.merrihurst.subtletungsten.league.finance;

/**
 * The kinds of sponsorship a club sells.
 */
public enum SlotType {
    SHIRT(1), T20_SHIRT(0.45), KIT(0.35), GROUND_NAME(0.7), STAND_NAME(0.1), BOUNDARY_BOARDS(0.4);

    private final double worth;

    SlotType(double worth) {
        this.worth = worth;
    }

    /**
     * @return its worth beside the main shirt sponsorship
     */
    double worth() {
        return worth;
    }
}
