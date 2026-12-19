package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Region;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Makes up players' names from lists for each nationality, never giving two players the same one, since players are
 * equal by name, nor any a famous real cricketer's.
 */
final class Names {
    /** How often a home player's surname comes from their region's list rather than their country's. */
    private static final double REGIONAL = 0.3;
    /** How often an English player's name comes from the British Asian lists. */
    private static final double ASIAN = 0.1;
    /** How many names to try before telling players apart with an initial. */
    private static final int ATTEMPTS = 20;

    private final Map<String, List<String>> pools;
    private final Set<String> famous;

    /**
     * @param famous first name and surname of everyone to avoid
     */
    Names(Map<String, List<String>> pools, Set<String> famous) {
        this.pools = Map.copyOf(pools);
        this.famous = famous.stream().map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    static Names load() {
        return new Names(pools(), famousNames());
    }

    static Map<String, List<String>> pools() {
        Properties properties = new Properties();
        try (Reader reader = open("league/names.properties")) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return properties.stringPropertyNames().stream().collect(Collectors.toMap(Function.identity(),
                key -> Arrays.stream(properties.getProperty(key).split(",")).map(String::trim).toList()));
    }

    static Set<String> famousNames() {
        try (BufferedReader reader = new BufferedReader(open("league/famous-cricketers.txt"))) {
            return reader.lines().map(String::trim).filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Reader open(String resource) {
        InputStream stream = Objects.requireNonNull(Names.class.getClassLoader().getResourceAsStream(resource),
                resource);
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }

    /**
     * @param taken the names already in use, which the new one is added to
     */
    String next(Nationality nationality, Region region, Set<String> taken, RandomGenerator random) {
        return next(nationality, region, Category.MEN, taken, random);
    }

    /**
     * As {@link #next(Nationality, Region, Set, RandomGenerator)}, with a first name from the category's list. The
     * surnames are shared, and so are the names in use, since players are equal by name whatever their game. It draws
     * just as many numbers whichever the category.
     */
    String next(Nationality nationality, Region region, Category category, Set<String> taken,
                RandomGenerator random) {
        String firsts = category == Category.WOMEN ? ".women.first" : ".first";
        String first = null;
        String surname = null;
        for (int attempt = 0; attempt < ATTEMPTS || first == null; attempt++) {
            String pool = nationality.label().replace(' ', '_');
            boolean asian = nationality == Nationality.ENGLISH && random.nextDouble() < ASIAN;
            if (asian) {
                pool += ".asian";
            }
            String drawnFirst = Draws.pick(pool(pool + firsts), random);
            List<String> surnames = pool(pool + ".surname");
            if (nationality == Nationality.ENGLISH && !asian && random.nextDouble() < REGIONAL) {
                surnames = pool(pool + "." + region.name().toLowerCase(Locale.ROOT) + ".surname");
            }
            String drawnSurname = Draws.pick(surnames, random);
            String name = drawnFirst + " " + drawnSurname;
            if (!famous.contains(name.toLowerCase(Locale.ROOT))) {
                first = drawnFirst;
                surname = drawnSurname;
                if (taken.add(name)) {
                    return name;
                }
            }
        }
        for (int number = 1; ; number++) {
            String name = first + " " + initials(number) + " " + surname;
            if (taken.add(name)) {
                return name;
            }
        }
    }

    /**
     * @return A to Z, then AA, AB and so on
     */
    private static String initials(int number) {
        StringBuilder initials = new StringBuilder();
        for (int rest = number; rest > 0; rest = (rest - 1) / 26) {
            initials.append((char) ('A' + (rest - 1) % 26));
        }
        return initials.reverse().toString();
    }

    private List<String> pool(String key) {
        return Objects.requireNonNull(pools.get(key), key);
    }
}
