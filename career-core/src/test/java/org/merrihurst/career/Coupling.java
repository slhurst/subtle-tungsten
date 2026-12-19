package org.merrihurst.career;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds what packages depend on, so that a test can pin what the career's core may couple to
 * ({@code docs/sports-framework.md}). Maven keeps the core's module off cricket's, the app's, Spring and jOOQ, as it
 * depends on none of them; what it can't see is a name in a comment or a string, and one package of the module using
 * another it mustn't, such as the core using the versus layer.
 * <p>
 * Each {@link Rule} says which packages it watches and which dependencies of theirs it forbids, and a list of
 * allowances says which of those exist today.
 * <p>
 * It reads the sources rather than the compiled classes, which needs no new library and also sees what only a
 * comment's link or an annotation names. A fully qualified name of the project's in the code counts just as an import
 * does, so a coupling can't hide by not being imported, and that includes one in a string, a comment or a Javadoc
 * link: a ratchet is better too strict than blind. A library's type counts only when imported. A type of the file's own
 * package, which needs no import, isn't seen, so a rule can only be about other packages.
 */
final class Coupling {

    /**
     * Where the project's packages start: the core's are {@code career...} under it, and cricket's and the app's
     * {@code subtletungsten...}.
     */
    static final String ROOT = "org.merrihurst.";

    private static final Pattern PACKAGE = Pattern.compile("^package\\s+([\\w.]+)\\s*;", Pattern.MULTILINE);

    /** A reference to a type of the project's: its package, then its top-level type or a wildcard. */
    private static final Pattern PROJECT_TYPE =
            Pattern.compile("\\borg\\.merrihurst\\.((?:[a-z]\\w*\\.)*)([A-Z]\\w*|\\*)");

    /** An import of anything's, up to its top-level type or a wildcard. */
    private static final Pattern IMPORT =
            Pattern.compile("^import\\s+(?:static\\s+)?((?:[a-z]\\w*\\.)+(?:[A-Z]\\w*|\\*))", Pattern.MULTILINE);

    private static final Pattern ANY_IMPORT = Pattern.compile("^import\\s", Pattern.MULTILINE);

    private Coupling() {
    }

    /**
     * One package's dependency on a type. The project's packages and types are named without {@link #ROOT}, and a
     * library's in full: {@code career.competition -> career.versus.Sides}, {@code career -> org.jooq.DSLContext}. A nested
     * type or a static member counts as its top-level type, so moving a member doesn't churn an allowance list.
     */
    record Dependency(String from, String to) implements Comparable<Dependency> {

        static Dependency parse(String line) {
            String[] parts = line.split("->");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Not a dependency: " + line);
            }
            return new Dependency(parts[0].strip(), parts[1].strip());
        }

        @Override
        public int compareTo(Dependency other) {
            return toString().compareTo(other.toString());
        }

        @Override
        public String toString() {
            return from + " -> " + to;
        }
    }

    /**
     * Which packages a rule watches, and which of their dependencies it forbids: those under a forbidden prefix and not
     * under a longer excepted one, so that an exception can be made within what's forbidden and a prohibition within
     * what's excepted. Prefixes match whole segments, so {@code career} covers {@code career.world} and not
     * {@code careers}. A rule can leave some of the packages it watches out ({@code notFrom}), as the versus rule leaves
     * out the versus layer itself.
     */
    record Rule(String name, List<String> from, List<String> notFrom, List<String> forbidden, List<String> except) {

        /**
         * A rule that watches every package under {@code from}.
         */
        Rule(String name, List<String> from, List<String> forbidden, List<String> except) {
            this(name, from, List.of(), forbidden, except);
        }

        boolean watches(String fromPackage) {
            return under(fromPackage, from) && !under(fromPackage, notFrom);
        }

        boolean forbids(String target) {
            return longest(target, forbidden) > longest(target, except);
        }

        /** The forbidden dependencies among those found. */
        SortedSet<Dependency> breaches(Set<Dependency> found) {
            SortedSet<Dependency> breaches = new TreeSet<>();
            for (Dependency dependency : found) {
                if (watches(dependency.from()) && forbids(dependency.to())) {
                    breaches.add(dependency);
                }
            }
            return breaches;
        }

        /** The length of the longest of the prefixes the name is under, or -1 if it's under none. */
        private static int longest(String name, List<String> prefixes) {
            return prefixes.stream().filter(p -> under(name, List.of(p))).mapToInt(String::length).max().orElse(-1);
        }

        private static boolean under(String name, List<String> prefixes) {
            return prefixes.stream().anyMatch(p -> name.equals(p) || name.startsWith(p + "."));
        }
    }

    /** The dependencies of one source file of the project's, or none if it's outside the project. */
    static SortedSet<Dependency> of(String source) {
        SortedSet<Dependency> found = new TreeSet<>();
        Matcher declared = PACKAGE.matcher(source);
        if (!declared.find() || !declared.group(1).startsWith(ROOT)) {
            return found;
        }
        String from = declared.group(1).substring(ROOT.length());
        String body = source.substring(declared.end());
        Matcher project = PROJECT_TYPE.matcher(body);
        while (project.find()) {
            found.add(new Dependency(from, project.group(1) + project.group(2)));
        }
        Matcher imported = IMPORT.matcher(body);
        int understood = 0;
        while (imported.find()) {
            understood++;
            if (!imported.group(1).startsWith(ROOT)) {
                found.add(new Dependency(from, imported.group(1)));
            }
        }
        // An import the patterns can't read would be a coupling that nothing sees, so it fails rather than pass.
        long imports = ANY_IMPORT.matcher(body).results().count();
        if (understood != imports) {
            throw new IllegalStateException("Can't read every import of a file in " + from);
        }
        return found;
    }

    /** The dependencies of every source under the given roots. */
    static SortedSet<Dependency> of(List<Path> sourceRoots) {
        SortedSet<Dependency> found = new TreeSet<>();
        for (Path root : sourceRoots) {
            if (!Files.isDirectory(root)) {
                throw new IllegalStateException("No sources at " + root.toAbsolutePath()
                        + ": the paths are the module's, so run the test from career-core, as Maven does");
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    try {
                        found.addAll(of(Files.readString(file, StandardCharsets.UTF_8)));
                    } catch (IllegalStateException e) {
                        throw new IllegalStateException(file + ": " + e.getMessage(), e);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return found;
    }

    /** The allowances in a list, one dependency a line, ignoring blank lines and those starting with {@code #}. */
    static SortedSet<Dependency> allowances(List<String> lines) {
        SortedSet<Dependency> allowed = new TreeSet<>();
        for (String line : lines) {
            String trimmed = line.strip();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                allowed.add(Dependency.parse(trimmed));
            }
        }
        return allowed;
    }

    /**
     * What's wrong with a rule's allowances against the dependencies found: breaches not allowed, then allowances no
     * longer breached. Both fail, so that removing a coupling also removes its allowance and the list only tightens.
     * An allowance the rule doesn't forbid at all is reported as no longer used too, as it allows nothing.
     */
    static List<String> problems(Rule rule, Set<Dependency> found, Set<Dependency> allowed) {
        SortedSet<Dependency> breaches = rule.breaches(found);
        List<String> problems = new ArrayList<>();
        breaches.stream().filter(d -> !allowed.contains(d))
                .forEach(d -> problems.add("not allowed:     " + d));
        allowed.stream().filter(d -> !breaches.contains(d)).sorted()
                .forEach(d -> problems.add("no longer used:  " + d));
        return problems;
    }
}
