package org.merrihurst.subtletungsten.engine.moment;

/**
 * Numbers that follow from a name, for what's made up about a player that the engine doesn't know: the same name
 * always gives the same ones, and nothing is drawn from any generator.
 */
final class NameShare {

    private NameShare() {
    }

    /**
     * @param part which of the name's numbers is wanted, each a different one
     * @return a share from 0 up to but not including 1, as a hash mixed as SplitMix64 mixes its numbers
     */
    static double of(String name, int part) {
        long mixed = name.hashCode() * 0x9E3779B97F4A7C15L + (part + 1) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 30)) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94D049BB133111EBL;
        mixed ^= mixed >>> 31;
        return (mixed >>> 11) * 0x1.0p-53;
    }
}
