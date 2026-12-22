package org.merrihurst.subtletungsten.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Pins which of the career's pages still say cricket's words in their templates, so that the list can only shrink as
 * the pages take their words from the sport's {@code Glossary} (docs/sports-framework.md, phase 8). A page is every
 * {@code career*} template and the partials it includes, less the pages only cricket has ({@link #CRICKETS_OWN}),
 * which move to cricket's side in phase 7. The test fails on a cricket word a page says that isn't allowed, and on an
 * allowance no longer used.
 */
class CareerWordsTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");

    private static final Path ALLOWANCES = Path.of("src/test/resources/glossary/career-pages.txt");

    /**
     * The words that give a page away as cricket's. A word inside another, as in an id such as {@code minBatting},
     * doesn't count, as it isn't read.
     */
    static final Pattern CRICKET = Pattern.compile("\\b(?:runs?|wickets?|innings|overs|batters?|batting|bowlers?"
            + "|bowling|elevens?|county|counties|pitch(?:es)?|cricket(?:ers?)?|keepers?|keeping|wicketkeepers?"
            + "|all-rounders?|spinners?|seamers?|centur(?:y|ies)|stumps|declar\\w*)\\b", Pattern.CASE_INSENSITIVE);

    /**
     * The career's pages that only cricket has: what its line-up is picked on, its scorecard, record book and season's
     * statistics (whose every column is a batter's or a bowler's, from cricket's own {@code SeasonStats}), its second
     * elevens (an extension's), the
     * match's own partials, and the parts of other pages that are cricket's own: what the groundspeople are asked for
     * (an extension's), the League's rules (another's) and a ground described by its pitches and boundary. Nothing here is checked, and nothing it
     * includes is checked on its account.
     */
    static final Set<String> CRICKETS_OWN = Set.of("careerPick", "careerScorecard", "careerRecords", "careerStats",
            "careerSeconds", "partials/ground", "partials/outlook", "partials/headToHead", "partials/playerSplits",
            "partials/momentOverlay",
            "partials/playerCard", "partials/playerCards", "partials/pitchRequests", "partials/pitchAsk",
            "partials/groundDescription", "partials/groundPlaying", "partials/seasonRules");

    private static final Pattern COMMENT = Pattern.compile("\\{\\{!.*?}}", Pattern.DOTALL);

    /** Any partial's name, so that one whose name has a dot or a dash in it isn't left unread. */
    private static final Pattern INCLUDE = Pattern.compile("\\{\\{>\\s*([^}\\s]+)\\s*}}");

    @Test
    void careerPagesSayOnlyTheCricketWordsAllowed() throws IOException {
        List<String> problems = problems(found(TEMPLATES), allowances(Files.readAllLines(ALLOWANCES,
                StandardCharsets.UTF_8)));
        assertTrue(problems.isEmpty(), () -> "Cricket's words on the career's pages differ from " + ALLOWANCES
                + ". Remove what's no longer said; say a new word through the sport's Glossary instead of adding it:\n"
                + String.join("\n", problems));
    }

    @Test
    void aNewCricketWordOnAPageFails() {
        SortedSet<String> found = found(Map.of("careerSquad", "<th>Wickets</th>")::get, List.of("careerSquad"));
        assertEquals(List.of("not allowed:     careerSquad wickets"), problems(found, Set.of()));
    }

    @Test
    void anAllowanceNoLongerUsedFails() {
        assertEquals(List.of("no longer used:  careerSquad wickets"),
                problems(new TreeSet<>(), Set.of("careerSquad wickets")));
    }

    @Test
    void commentsAndWordsInsideOthersDontCount() {
        SortedSet<String> found = found(Map.of("careerHub", "{{! the innings page's\n picture }}<input id=\"minBatting\">")::get,
                List.of("careerHub"));
        assertEquals(Set.of(), found);
    }

    @Test
    void aPartialIsCheckedOnlyThroughAPageThatIsntCricketsOwn() {
        Map<String, String> templates = Map.of(
                "careerHub", "{{> partials/news}}{{>partials/front-page}}",
                "partials/front-page", "a declaration",
                "partials/news", "a century",
                "careerPick", "{{> partials/picking}}",
                "partials/picking", "a wicketkeeper");
        assertEquals(Set.of("partials/news century", "partials/front-page declaration"),
                found(templates::get, List.of("careerHub", "careerPick")));
    }

    private static SortedSet<String> found(Path templates) throws IOException {
        List<String> pages;
        try (Stream<Path> files = Files.list(templates)) {
            pages = files.map(f -> f.getFileName().toString())
                    .filter(n -> n.startsWith("career") && n.endsWith(".mustache"))
                    .map(n -> n.substring(0, n.length() - ".mustache".length()))
                    .sorted().toList();
        }
        return found(name -> {
            try {
                return Files.readString(templates.resolve(name + ".mustache"), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException("Can't read the template " + name, e);
            }
        }, pages);
    }

    /**
     * @return each "template word" said by the pages given, or by a partial one of them includes, less those only
     * cricket has
     */
    static SortedSet<String> found(Function<String, String> templates, List<String> pages) {
        SortedSet<String> found = new TreeSet<>();
        Set<String> seen = new HashSet<>();
        Deque<String> toRead = new ArrayDeque<>(pages);
        while (!toRead.isEmpty()) {
            String name = toRead.pop();
            if (CRICKETS_OWN.contains(name) || !seen.add(name)) {
                continue;
            }
            String text = COMMENT.matcher(templates.apply(name)).replaceAll("");
            Matcher word = CRICKET.matcher(text);
            while (word.find()) {
                found.add(name + " " + word.group().toLowerCase(Locale.ROOT));
            }
            Matcher include = INCLUDE.matcher(text);
            while (include.find()) {
                toRead.push(include.group(1));
            }
        }
        return found;
    }

    static Set<String> allowances(List<String> lines) {
        Set<String> allowed = new TreeSet<>();
        for (String line : lines) {
            String trimmed = line.strip();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                allowed.add(trimmed);
            }
        }
        return allowed;
    }

    static List<String> problems(SortedSet<String> found, Set<String> allowed) {
        List<String> problems = new ArrayList<>();
        found.stream().filter(f -> !allowed.contains(f)).forEach(f -> problems.add("not allowed:     " + f));
        new TreeSet<>(allowed).stream().filter(a -> !found.contains(a))
                .forEach(a -> problems.add("no longer used:  " + a));
        return problems;
    }
}
