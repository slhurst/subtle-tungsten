package org.merrihurst.subtletungsten.league.squad;

/**
 * The injury-risk rating the squad page shows, so that resting a player is a choice whose price can be seen.
 */
public enum InjuryRisk {
    LOW("Low"), MODERATE("Moderate"), HIGH("High"), VERY_HIGH("Very high");

    private final String label;

    InjuryRisk(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static InjuryRisk of(double chance) {
        if (chance < 0.012) {
            return LOW;
        }
        if (chance < 0.018) {
            return MODERATE;
        }
        return chance < 0.035 ? HIGH : VERY_HIGH;
    }
}
