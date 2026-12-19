package org.merrihurst.career;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.merrihurst.career.Coupling.Dependency;
import org.merrihurst.career.Coupling.Rule;

/**
 * The guard rails of {@code docs/sports-framework.md} that Maven can't keep: each rule's packages may have the
 * dependencies it forbids only as its list under {@code src/test/resources/coupling} allows, so that a coupling can only
 * go. A change that removes one must remove its line too, and a new one fails until someone decides it belongs. A new
 * rule is a new entry in {@link #RULES} and a new list.
 * <p>
 * The module depends on nothing of the project's, nor on Spring or jOOQ, so the compiler refuses any use of them in
 * code; these rules see what it doesn't: a name in a comment or a string, and the core's use of the versus layer, which
 * is in the same module.
 */
class CouplingTest {

    /**
     * The career's core, off cricket and the app: Maven keeps their types out of the code, and this keeps their names
     * out of the comments and strings, so that the core reads as any sport's.
     */
    static final Rule CAREER = new Rule("career",
            List.of("career"),
            List.of("subtletungsten", "org.springframework", "org.jooq"),
            List.of());

    /**
     * The career's core, which a sport without two sides at a home ground uses, kept off the versus layer, which is
     * only for the sports that have them.
     */
    static final Rule VERSUS = new Rule("versus",
            List.of("career"),
            List.of("career.versus"),
            List.of("career.versus"),
            List.of());

    static final List<Rule> RULES = List.of(CAREER, VERSUS);

    /**
     * The proof's motorsport (phase 9), in the test tree, kept to the core as a sport using it as a library would be:
     * off the versus layer, and with no name of cricket's. Its list holds what the core still forces on it.
     */
    static final Rule MOTORSPORT = new Rule("motorsport",
            List.of("career.motorsport"),
            List.of("subtletungsten", "career.versus"),
            List.of());

    private static final List<Path> TEST_SOURCES = List.of(Path.of("src/test/java"));

    private static final List<Path> SOURCES = List.of(Path.of("src/main/java"));

    private static SortedSet<Dependency> found;

    private static synchronized SortedSet<Dependency> found() {
        if (found == null) {
            found = Coupling.of(SOURCES);
        }
        return found;
    }

    private static Path allowances(Rule rule) {
        return Path.of("src/test/resources/coupling", rule.name() + ".txt");
    }

    @ParameterizedTest
    @FieldSource("RULES")
    void packagesDependOnlyAsAllowed(Rule rule) throws IOException {
        Path list = allowances(rule);
        List<String> problems = Coupling.problems(rule, found(),
                Coupling.allowances(Files.readAllLines(list, StandardCharsets.UTF_8)));
        assertTrue(problems.isEmpty(), () -> "Dependencies forbidden by the " + rule.name() + " rule differ from "
                + list + ". Remove what's no longer used; add what's new only if it belongs there:\n"
                + String.join("\n", problems));
    }

    @Test
    void theMotorsportUsesOnlyTheCore() throws IOException {
        Path list = allowances(MOTORSPORT);
        SortedSet<Dependency> inTests = Coupling.of(TEST_SOURCES);
        assertTrue(inTests.stream().anyMatch(d -> MOTORSPORT.watches(d.from())), "The motorsport wasn't found");
        List<String> problems = Coupling.problems(MOTORSPORT, inTests,
                Coupling.allowances(Files.readAllLines(list, StandardCharsets.UTF_8)));
        assertTrue(problems.isEmpty(), () -> "The motorsport's dependencies differ from " + list
                + ". Remove what's no longer used; add what's new only if the core still forces it:\n"
                + String.join("\n", problems));
    }

    @ParameterizedTest
    @FieldSource("RULES")
    void eachRuleWatchesSomething(Rule rule) {
        // Were the paths or a rule's packages wrong, nothing would be found, and an empty list would pass.
        assertTrue(found().stream().anyMatch(d -> rule.watches(d.from())), rule.name());
    }

    @Test
    void coreUsingTheVersusLayerFails() {
        String source = """
                package org.merrihurst.career.competition;

                import org.merrihurst.career.versus.Sides;
                """;
        assertEquals(List.of("not allowed:     career.competition -> career.versus.Sides"),
                Coupling.problems(VERSUS, Coupling.of(source), Set.of()));
    }

    @Test
    void theVersusLayerMayUseTheCore() {
        String source = """
                package org.merrihurst.career.versus;

                import org.merrihurst.career.model.Fixture;
                """;
        assertEquals(Set.of(), VERSUS.breaches(Coupling.of(source)));
    }

    @Test
    void cricketsNameInTheCoreFailsEvenInAComment() {
        String source = """
                package org.merrihurst.career.board;

                import org.merrihurst.career.model.Club;

                /** Unlike {@link org.merrihurst.subtletungsten.engine.mind.Captain}. */
                class Chairman {
                }
                """;
        assertEquals(List.of("not allowed:     career.board -> subtletungsten.engine.mind.Captain"),
                Coupling.problems(CAREER, Coupling.of(source), Set.of()));
    }

    @Test
    void allowanceNoLongerUsedFails() {
        Set<Dependency> allowed = Set.of(Dependency.parse("career.board -> subtletungsten.model.MatchType"));
        assertEquals(List.of("no longer used:  career.board -> subtletungsten.model.MatchType"),
                Coupling.problems(CAREER, Set.of(), allowed));
    }

    @Test
    void careerTypesAreNotCoupling() {
        String source = """
                package org.merrihurst.career.model;

                import org.merrihurst.career.competition.LeagueTable;
                import org.merrihurst.career.model.*;
                import java.util.List;

                record Fixture() {
                }
                """;
        assertEquals(Set.of(), CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void packagesOutsideARuleAreNotChecked() {
        String source = """
                package org.merrihurst.subtletungsten.match;

                import org.merrihurst.subtletungsten.engine.mind.Captain;
                """;
        assertEquals(Set.of(), CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void theRootPackageIsTheCoresToo() {
        String source = """
                package org.merrihurst.career;

                import org.merrihurst.career.versus.Outcome;
                """;
        assertEquals(Set.of(new Dependency("career", "career.versus.Outcome")), VERSUS.breaches(Coupling.of(source)));
    }

    @Test
    void prefixesMatchWholeSegments() {
        Rule rule = new Rule("versus", List.of("career.core"), List.of("career.versus"), List.of());
        assertTrue(rule.forbids("career.versus.Gate"));
        assertFalse(rule.forbids("career.versusless.Gate"));
        assertTrue(rule.watches("career.core.board"));
        assertFalse(rule.watches("career.corelike"));
    }

    @Test
    void staticImportsNestedTypesAndQualifiedNamesCountAsTheirTopLevelType() {
        String source = """
                package org.merrihurst.career;

                import static org.merrihurst.subtletungsten.model.MatchType.T20;
                import org.merrihurst.subtletungsten.engine.over.OverCalculator.Conditions;

                class Something {
                    org.merrihurst.subtletungsten.model.players.Player player;
                }
                """;
        assertEquals(Set.of(
                        Dependency.parse("career -> subtletungsten.engine.over.OverCalculator"),
                        Dependency.parse("career -> subtletungsten.model.MatchType"),
                        Dependency.parse("career -> subtletungsten.model.players.Player")),
                CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void wildcardsAndTheLibrariesTheCoreMustDoWithoutCount() {
        String source = """
                package org.merrihurst.career.world;

                import org.merrihurst.subtletungsten.engine.*;
                import org.springframework.stereotype.Service;
                import static org.jooq.impl.DSL.field;
                import java.util.List;
                """;
        assertEquals(Set.of(
                        Dependency.parse("career.world -> org.jooq.impl.DSL"),
                        Dependency.parse("career.world -> org.springframework.stereotype.Service"),
                        Dependency.parse("career.world -> subtletungsten.engine.*")),
                CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void allowanceListsSkipCommentsAndBlankLines() {
        assertEquals(Set.of(Dependency.parse("career -> subtletungsten.engine.Form")),
                Coupling.allowances(List.of("# why", "", "  career -> subtletungsten.engine.Form  ")));
    }

    @Test
    void malformedAllowanceIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Dependency.parse("career engine.Form"));
    }

    @Test
    void importItCannotReadFails() {
        String source = """
                package org.merrihurst.career;

                import org.merrihurst.subtletungsten.engine.lowercase.member;
                """;
        assertThrows(IllegalStateException.class, () -> Coupling.of(source));
    }

    @Test
    void missingSourcesFail() {
        assertThrows(IllegalStateException.class, () -> Coupling.of(List.of(Path.of("no/such/sources"))));
    }
}
