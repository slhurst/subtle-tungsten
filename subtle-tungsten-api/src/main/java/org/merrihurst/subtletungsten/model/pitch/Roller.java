package org.merrihurst.subtletungsten.model.pitch;

/**
 * What the captain of the side about to bat can have done to the pitch before its innings, or before a day's play. The
 * heavier the roller, the more of everything a rolling does, for better and worse (see {@link RollerEffect}).
 */
public enum Roller {
    NONE("No roller", 0),
    LIGHT("Light roller", 0.5),
    HEAVY("Heavy roller", 1);

    private final String label;
    private final double weight;

    Roller(String label, double weight) {
        this.label = label;
        this.weight = weight;
    }

    public String label() {
        return label;
    }

    /**
     * @return how much of the heavy roller's effect it has, from 0 to 1
     */
    double weight() {
        return weight;
    }
}
