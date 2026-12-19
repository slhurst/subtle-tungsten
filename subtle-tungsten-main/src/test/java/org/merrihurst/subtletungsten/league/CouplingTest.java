package org.merrihurst.subtletungsten.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.merrihurst.subtletungsten.league.Coupling.Dependency;
import org.merrihurst.subtletungsten.league.Coupling.Rule;

/**
 * The guard rails of {@code docs/sports-framework.md}: each rule's packages may have the dependencies it forbids only
 * as its list under {@code src/test/resources/coupling} allows, so that each step towards a framework can only take
 * couplings away. A change that removes one must remove its line too, and a new one fails until someone decides it
 * belongs. A new rule is a new entry in {@link #RULES} and a new list.
 */
class CouplingTest {

    /**
     * The career's packages, kept off cricket and the app, and off the Spring and jOOQ that the core is to be free of.
     * Everything of the project's outside the career is named, so that a new package of the app's needs adding here.
     * {@code league.cricket} is cricket's side of the career's seams, so cricket belongs there and the rule leaves it out;
     * and for the same reason it's cricket the career's own packages mustn't reach into.
     */
    static final Rule CAREER = new Rule("career",
            List.of("league", "model.league"),
            List.of("league.cricket"),
            List.of("Application", "api", "engine", "match", "model", "persistence", "repository", "service", "simulate",
                    "web", "org.springframework", "org.jooq", "league.cricket"),
            List.of("league", "model.league"));

    /**
     * The career's core packages, which a sport without two sides at a home ground uses, kept off the versus layer.
     * Every package of the career is either here or named in {@link #NOT_CORE}.
     */
    static final Rule VERSUS = new Rule("versus",
            List.of("league.board", "league.career", "league.coaches", "league.commerce", "league.competition",
                    "league.event", "league.extension", "league.finance", "league.history", "league.market",
                    "league.sport", "league.squad", "league.world", "model.league"),
            List.of("league.versus"),
            List.of());

    /**
     * The career's packages outside the core: cricket's own, and the versus layer itself, which the rule forbids the
     * core and so mustn't watch. {@code history} is the core's record of the seasons before a career; how a sport makes
     * them up is its own ({@code league.cricket.history}).
     */
    private static final List<String> NOT_CORE = List.of("league.cricket", "league.groundspeople", "league.records",
            "league.versus");

    static final List<Rule> RULES = List.of(CAREER, VERSUS);

    /**
     * The proof's motorsport (phase 9), in the test tree, kept to the core: off cricket, the versus layer and the app,
     * as a sport using the core as a library would be. Its list holds what the core still forces on it.
     */
    static final Rule MOTORSPORT = new Rule("motorsport",
            List.of("league.motorsport"),
            List.of(),
            List.of("Application", "api", "engine", "match", "model", "persistence", "repository", "service", "simulate",
                    "web", "org.springframework", "org.jooq", "league.cricket", "league.versus", "league.groundspeople",
                    "league.records"),
            List.of("league", "model.league"));

    private static final List<Path> TEST_SOURCES = List.of(Path.of("src/test/java"));

    private static final List<Path> SOURCES = List.of(
            Path.of("src/main/java"),
            Path.of("../subtle-tungsten-api/src/main/java"));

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

    @Test
    void careerRuleNamesEveryTopLevelPackageOfTheProjects() throws IOException {
        // The career rule names what it forbids rather than forbidding everything outside the career, so a new
        // top-level package would otherwise escape it without anyone deciding it should.
        List<String> unnamed = new ArrayList<>();
        for (Path source : SOURCES) {
            Path root = source.resolve(Coupling.ROOT.replace('.', '/'));
            try (Stream<Path> children = Files.list(root)) {
                children.map(child -> child.getFileName().toString().replace(".java", ""))
                        .filter(name -> !CAREER.forbids(name) && !CAREER.watches(name))
                        .forEach(unnamed::add);
            }
        }
        assertEquals(List.of(), unnamed);
    }

    @Test
    void versusRuleSortsEveryPackageOfTheCareer() throws IOException {
        // A new package of the career would otherwise be outside the core without anyone deciding it should be. Only
        // the main module has league packages: the api module's part of the career is model.league, which is watched.
        Path league = SOURCES.getFirst().resolve((Coupling.ROOT + "league").replace('.', '/'));
        List<String> unsorted = new ArrayList<>();
        try (Stream<Path> children = Files.list(league)) {
            children.filter(Files::isDirectory)
                    .map(child -> "league." + child.getFileName())
                    .filter(name -> !VERSUS.watches(name) && !NOT_CORE.contains(name))
                    .forEach(unsorted::add);
        }
        assertEquals(List.of(), unsorted);
    }

    @Test
    void noPackageIsBothCoreAndNot() {
        assertEquals(List.of(), NOT_CORE.stream().filter(VERSUS::watches).toList());
    }

    @Test
    void coreUsingTheVersusLayerFails() {
        String source = """
                package org.merrihurst.subtletungsten.league.competition;

                import org.merrihurst.subtletungsten.league.versus.HomeAndAway;
                """;
        assertEquals(List.of("not allowed:     league.competition -> league.versus.HomeAndAway"),
                Coupling.problems(VERSUS, Coupling.of(source), Set.of()));
    }

    @ParameterizedTest
    @FieldSource("RULES")
    void eachRuleWatchesSomething(Rule rule) {
        // Were the paths or a rule's packages wrong, nothing would be found, and an empty list would pass.
        assertTrue(found().stream().anyMatch(d -> rule.watches(d.from())), rule.name());
    }

    @Test
    void newCricketImportIntoACareerPackageFails() {
        String source = """
                package org.merrihurst.subtletungsten.league.board;

                import org.merrihurst.subtletungsten.model.league.Club;
                import org.merrihurst.subtletungsten.engine.mind.Captain;

                class Chairman {
                }
                """;
        assertEquals(List.of("not allowed:     league.board -> engine.mind.Captain"),
                Coupling.problems(CAREER, Coupling.of(source), Set.of()));
    }

    @Test
    void allowanceNoLongerUsedFails() {
        Set<Dependency> allowed = Set.of(Dependency.parse("league.board -> model.Category"));
        assertEquals(List.of("no longer used:  league.board -> model.Category"),
                Coupling.problems(CAREER, Set.of(), allowed));
    }

    @Test
    void careerTypesAreNotCoupling() {
        String source = """
                package org.merrihurst.subtletungsten.model.league;

                import org.merrihurst.subtletungsten.league.competition.LeagueTable;
                import org.merrihurst.subtletungsten.model.league.*;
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
    void cricketsSideOfTheSeamsMayUseCricket() {
        String source = """
                package org.merrihurst.subtletungsten.league.cricket;

                import org.merrihurst.subtletungsten.model.players.Player;
                """;
        assertEquals(Set.of(), CAREER.breaches(Coupling.of(source)));
        assertTrue(CAREER.watches("league.cricketlike"));
    }

    @Test
    void theCareerMayNotReachIntoCricketsSide() {
        String source = """
                package org.merrihurst.subtletungsten.league.market;

                import org.merrihurst.subtletungsten.league.cricket.Cricketer;
                import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
                """;
        assertEquals(Set.of(new Dependency("league.market", "league.cricket.Cricketer")),
                CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void prefixesMatchWholeSegments() {
        Rule rule = new Rule("versus", List.of("league.core"), List.of("league.versus"), List.of());
        assertTrue(rule.forbids("league.versus.Gate"));
        assertFalse(rule.forbids("league.versusless.Gate"));
        assertTrue(rule.watches("league.core.board"));
        assertFalse(rule.watches("league.corelike"));
    }

    @Test
    void staticImportsNestedTypesAndQualifiedNamesCountAsTheirTopLevelType() {
        String source = """
                package org.merrihurst.subtletungsten.league;

                import static org.merrihurst.subtletungsten.model.MatchType.T20;
                import org.merrihurst.subtletungsten.engine.over.OverCalculator.Conditions;

                class Something {
                    org.merrihurst.subtletungsten.model.players.Player player;
                }
                """;
        assertEquals(Set.of(
                        Dependency.parse("league -> engine.over.OverCalculator"),
                        Dependency.parse("league -> model.MatchType"),
                        Dependency.parse("league -> model.players.Player")),
                CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void wildcardsAndTheLibrariesTheCoreMustDoWithoutCount() {
        String source = """
                package org.merrihurst.subtletungsten.league.career;

                import org.merrihurst.subtletungsten.engine.*;
                import org.springframework.stereotype.Service;
                import static org.jooq.impl.DSL.field;
                import com.fasterxml.jackson.databind.ObjectMapper;
                """;
        assertEquals(Set.of(
                        Dependency.parse("league.career -> engine.*"),
                        Dependency.parse("league.career -> org.jooq.impl.DSL"),
                        Dependency.parse("league.career -> org.springframework.stereotype.Service")),
                CAREER.breaches(Coupling.of(source)));
    }

    @Test
    void allowanceListsSkipCommentsAndBlankLines() {
        assertEquals(Set.of(Dependency.parse("league -> engine.Form")),
                Coupling.allowances(List.of("# why", "", "  league -> engine.Form  ")));
    }

    @Test
    void malformedAllowanceIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Dependency.parse("league engine.Form"));
    }

    @Test
    void importItCannotReadFails() {
        String source = """
                package org.merrihurst.subtletungsten.league;

                import org.merrihurst.subtletungsten.engine.lowercase.member;
                """;
        assertThrows(IllegalStateException.class, () -> Coupling.of(source));
    }

    @Test
    void missingSourcesFail() {
        assertThrows(IllegalStateException.class, () -> Coupling.of(List.of(Path.of("no/such/sources"))));
    }
}
