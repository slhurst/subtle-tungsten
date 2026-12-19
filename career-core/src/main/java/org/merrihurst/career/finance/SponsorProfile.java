package org.merrihurst.career.finance;

import org.merrihurst.career.sport.Glossary;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Who a sponsor is beyond its name: its trade, its home town and a line of character, as in "a Leeds brewery, family
 * firm since 1882".
 * <p>
 * A sponsor is saved only as its name, so all of this comes from the name alone and the same sponsor reads the same
 * way on every page and in every career. It's worked out from a hash of the name rather than any generator, so it
 * draws nothing from the engine's or the world's random numbers. A few of its lines are about the sport, so the sport
 * words them ({@link Glossary.SponsorLines}), and a page asks for its description in the career's sport's words.
 *
 * @param name      the sponsor's name, e.g. {@code Quillgate Brewery}
 * @param trade     what it does, in a few words, e.g. {@code brewery}
 * @param town      where it's from
 * @param trait     a line about it, e.g. {@code family firm since 1882}, to be worded
 * @param badge     its brand: colours and a simple badge
 */
public record SponsorProfile(String name, String trade, String town, Trait trait, Badge badge) {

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

    /** Stands in {@link #CHARACTERS} for the sport's line about a sponsor that follows it. */
    private static final String FAN = "fan";
    /** Stands in {@link #CHARACTERS} for the sport's line about a sponsor whose founder took part in it. */
    private static final String FOUNDER = "founder";

    /** Lines about a sponsor; {@code %d} is a year it gets from its name. */
    private static final List<String> CHARACTERS = List.of("family firm since %d", "founded in a back yard in %d",
            "run by the founder's great-granddaughter", "known for its radio jingle",
            FAN, "quietly profitable for a century", "new money, loud ambitions",
            "on the stock exchange since %d", "its chairman never misses a home game",
            "rescued from receivership in %d", "makes much of its royal warrant", "owned by its workers since %d",
            FOUNDER, "famous for its Christmas adverts");

    /**
     * Brand colours, each a ground and what's written on it, chosen to read well together on a board or a shirt.
     */
    private static final List<List<String>> COLOURS = List.of(List.of("#0b3d91", "#ffffff"),
            List.of("#c8102e", "#ffffff"), List.of("#006f3c", "#f2c400"), List.of("#1d1d1b", "#e5b13a"),
            List.of("#f2c400", "#1d1d1b"), List.of("#5b2c83", "#ffffff"), List.of("#e35205", "#ffffff"),
            List.of("#00857c", "#ffffff"), List.of("#7a1f2b", "#f3e5c0"), List.of("#ffffff", "#0b3d91"),
            List.of("#2e5e8c", "#f2c400"), List.of("#3b7d23", "#ffffff"), List.of("#ffffff", "#c8102e"),
            List.of("#4a4a4a", "#f39c12"));

    /**
     * A sponsor's brand.
     *
     * @param colour   its main colour, a CSS hex colour, the badge's ground
     * @param trim     its second, that its initials are written in
     * @param initials one or two letters for its monogram
     * @param shape    the badge's outline
     */
    public record Badge(String colour, String trim, String initials, Shape shape) {
        public Badge {
            Objects.requireNonNull(colour, "colour");
            Objects.requireNonNull(trim, "trim");
            Objects.requireNonNull(initials, "initials");
            Objects.requireNonNull(shape, "shape");
        }

        /**
         * @return the outline as an SVG path in a box 40 wide and 40 high
         */
        public String path() {
            return shape.path;
        }
    }

    /**
     * The line about a sponsor before it's worded, since some of the lines are the sport's.
     *
     * @param line which of the lines it is
     * @param year the year a line with one in it names
     */
    public record Trait(int line, int year) {
        public Trait {
            Objects.checkIndex(line, CHARACTERS.size());
        }

        /**
         * @param sport the sport's lines about a sponsor
         * @return the line in words, e.g. {@code family firm since 1882}
         */
        public String in(Glossary.SponsorLines sport) {
            String text = switch (CHARACTERS.get(line)) {
                case FAN -> sport.fan();
                case FOUNDER -> sport.founder();
                case String other -> other;
            };
            return text.replace("%d", Integer.toString(year));
        }
    }

    /** The outlines a badge can have. */
    public enum Shape {
        ROUNDEL("M20 2a18 18 0 1 1 0 36a18 18 0 1 1 0-36z"),
        SHIELD("M4 4h32v14c0 10-7 16-16 20C11 34 4 28 4 18z"),
        DIAMOND("M20 1l19 19l-19 19l-19-19z"),
        SQUARE("M5 3h30a2 2 0 0 1 2 2v30a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"),
        PENNANT("M3 6h34l-6 14l6 14H3z");

        private final String path;

        Shape(String path) {
            this.path = path;
        }
    }

    public SponsorProfile {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(trade, "trade");
        Objects.requireNonNull(town, "town");
        Objects.requireNonNull(trait, "trait");
        Objects.requireNonNull(badge, "badge");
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
        int line = Math.floorMod(hash, CHARACTERS.size());
        hash = mix(hash);
        // From 1890, so that a telephone company or an energy supplier isn't older than its trade
        int year = 1890 + Math.floorMod(hash, 85);
        hash = mix(hash);
        List<String> colours = COLOURS.get(Math.floorMod(hash, COLOURS.size()));
        hash = mix(hash);
        Shape shape = Shape.values()[Math.floorMod(hash, Shape.values().length)];
        return new SponsorProfile(name, trade, town, new Trait(line, year),
                new Badge(colours.get(0), colours.get(1), initials(name), shape));
    }

    /**
     * @return the first letters of its first two words, as in {@code QB} for Quillgate Brewery, or of a lone word
     */
    static String initials(String name) {
        String[] words = name.trim().split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) {
            return "?";
        }
        if (words.length == 1) {
            return words[0].substring(0, 1).toUpperCase(Locale.ROOT);
        }
        return (words[0].substring(0, 1) + words[1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    /**
     * @return what it is in a few words, to follow its name in a sentence, e.g. {@code a Leeds brewery}
     */
    public String kind() {
        return ("AEIOU".indexOf(town.charAt(0)) >= 0 ? "an " : "a ") + town + " " + trade;
    }

    /**
     * @param sport the career's sport's lines about a sponsor
     * @return what it is in a line, e.g. {@code A Leeds brewery, family firm since 1882}
     */
    public String description(Glossary.SponsorLines sport) {
        String kind = kind();
        return Character.toUpperCase(kind.charAt(0)) + kind.substring(1) + ", " + trait.in(sport);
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
