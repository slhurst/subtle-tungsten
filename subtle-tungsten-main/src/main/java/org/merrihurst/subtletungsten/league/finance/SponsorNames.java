package org.merrihurst.subtletungsten.league.finance;

import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Invents sponsors. Each is a made-up word and a trade, so that none is a real brand.
 */
final class SponsorNames {
    private static final List<String> HEADS = List.of("Quill", "Marrow", "Thistle", "Wren", "Copper", "Amber",
            "Otter", "Larch", "Sorrel", "Teasel", "Plover", "Bramble", "Cobble", "Juniper", "Heron", "Tansy",
            "Flint", "Osier", "Pippin", "Curlew");
    private static final List<String> TAILS = List.of("gate", "fold", "mere", "croft", "shaw", "wick", "holt",
            "ridge", "combe", "stead", "hurst", "bank");
    private static final List<String> TRADES = List.of("Brewery", "Insurance", "Engineering", "Building Society",
            "Motors", "Foods", "Freight", "Energy", "Mills", "Telecom", "Homes", "Tools", "Dairies", "Press",
            "Sportswear", "Cider");

    private SponsorNames() {
    }

    /**
     * @return a name not in {@code taken}
     */
    static String draw(Set<String> taken, RandomGenerator random) {
        while (true) {
            String name = pick(HEADS, random) + pick(TAILS, random) + " " + pick(TRADES, random);
            if (!taken.contains(name)) {
                return name;
            }
        }
    }

    private static String pick(List<String> words, RandomGenerator random) {
        return words.get(random.nextInt(words.size()));
    }
}
