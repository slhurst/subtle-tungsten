package org.merrihurst.subtletungsten.model.players;

// interface to include bowling abilities
public interface Bowler {
    int speedInMph();

    default int lengthAccuracy() {
        return 100;
    }

    default int lineAccuracy() {
        return 100;
    }
}
