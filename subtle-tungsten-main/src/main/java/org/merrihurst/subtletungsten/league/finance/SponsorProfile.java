package org.merrihurst.subtletungsten.league.finance;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Who a sponsor is beyond its name: its trade, its home town and a line of character, as in "a Leeds brewery, family
 * firm since 1882".
 * <p>
 * A sponsor is saved only as its name, so all of this comes from the name alone and the same sponsor reads the same
 * way on every page and in every career. It's worked out from a hash of the name rather than any generator, so it
 * draws nothing from the engine's or the world's random numbers.
 *
 * @param name      the sponsor's name, e.g. {@code Quillgate Brewery}
 * @param trade     what it does, in a few words, e.g. {@code brewery}
 * @param town      where it's from
 * @param character a line about it, e.g. {@code family firm since 1882}
 */
public record SponsorProfile(String name, String trade, String town, String character) {

    // Changing these lists, even their order, changes who every sponsor is. Nothing is saved from them, but news
    // already written would then disagree with the sponsors page, so add to their ends rather than reorder them

    /** What each of {@link SponsorNames}' trades is called in a sentence. */
    private static final Map<String, String> TRADES = Map.ofEntries(Map.entry("Brewery", "brewery"),
            Map.entry("Insurance", "insurer"), Map.entry("Engineering", "engineering firm"),
            Map.entry("Building Society", "building society"), Map.entry("Motors", "car dealer"),
            Map.entry("Foods", "food maker"), Map.entry("Freight", "haulier"), Map.entry("Energy", "energy supplier"),
            Map.entry("Mills", "woollen mill"), Map.entry("Telecom", "telephone company"),
            Map.entry("Homes", "housebuilder"), Map.entry("Tools", "toolmaker"), Map.entry("Dairies", "dairy"),
            Map.entry("Press", "printer"), Map.entry("Sportswear", "sportswear maker"),
            Map.entry("Cider", "cider maker"));

    private static final List<String> TOWNS = List.of("Leeds", "Bristol", "Norwich", "Exeter", "Derby", "York",
            "Ipswich", "Carlisle", "Hull", "Bath", "Preston", "Lincoln", "Taunton", "Worcester", "Oldham", "Swindon",
            "Halifax", "Kendal", "Luton", "Shrewsbury", "Hereford", "Durham", "Grimsby", "Truro");

    /** Lines about a sponsor; {@code %d} is a year it gets from its name. */
    private static final List<String> CHARACTERS = List.of("family firm since %d", "founded in a back yard in %d",
            "run by the founder's great-granddaughter", "known for its radio jingle",
            "keen to be seen at the cricket", "quietly profitable for a century", "new money, loud ambitions",
            "on the stock exchange since %d", "its chairman never misses a home game",
            "rescued from receivership in %d", "makes much of its royal warrant", "owned by its workers since %d",
            "its founder played for the county in %d", "famous for its Christmas adverts");

    public SponsorProfile {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(trade, "trade");
        Objects.requireNonNull(town, "town");
        Objects.requireNonNull(character, "character");
    }

    /**
     * @param name a sponsor's name, as {@link SponsorNames} makes them
     * @return who it is
     */
    public static SponsorProfile of(String name) {
        int space = name.indexOf(' ');
        String trade = TRADES.getOrDefault(space < 0 ? "" : name.substring(space + 1), "firm");
        long hash = mix(name.hashCode());
        String town = TOWNS.get(Math.floorMod(hash, TOWNS.size()));
        hash = mix(hash);
        String character = CHARACTERS.get(Math.floorMod(hash, CHARACTERS.size()));
        hash = mix(hash);
        // From 1890, so that a telephone company or an energy supplier isn't older than its trade
        int year = 1890 + Math.floorMod(hash, 85);
        return new SponsorProfile(name, trade, town, character.replace("%d", Integer.toString(year)));
    }

    /**
     * @return what it is in a few words, to follow its name in a sentence, e.g. {@code a Leeds brewery}
     */
    public String kind() {
        return ("AEIOU".indexOf(town.charAt(0)) >= 0 ? "an " : "a ") + town + " " + trade;
    }

    /**
     * @return what it is in a line, e.g. {@code A Leeds brewery, family firm since 1882}
     */
    public String description() {
        String kind = kind();
        return Character.toUpperCase(kind.charAt(0)) + kind.substring(1) + ", " + character;
    }

    /**
     * Stirs a number so that names a letter apart don't come out alike. String's hash code is fixed by the language,
     * so this is the same from one run, and one machine, to the next.
     */
    static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
