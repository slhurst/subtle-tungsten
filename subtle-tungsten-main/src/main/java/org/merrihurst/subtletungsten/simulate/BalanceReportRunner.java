package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * Writes a {@link BalanceReport} to a directory: {@code cricket <dir>} or {@code economy <dir> [seasons [careers]]}.
 * The report is {@code <part>.md}, and {@code <part>-drift.md} is what is off target, written only when something is.
 * Being off target doesn't fail the run, so that a failure always means the report couldn't be made.
 */
public final class BalanceReportRunner {
    private static final int INNINGS = 1000;

    private BalanceReportRunner() {
    }

    public static void main(String[] args) throws ExecutionException, InterruptedException, IOException {
        String part = args.length > 1 ? args[0] : "";
        BalanceReport report = switch (part) {
            case "cricket" -> cricket();
            case "economy" -> new BalanceReport("Economy", List.of(BalanceReport.Section.of(EconomyRunner.run(
                    args.length > 2 ? Integer.parseInt(args[2]) : EconomyRunner.DEFAULT_SEASONS,
                    args.length > 3 ? Integer.parseInt(args[3]) : EconomyRunner.DEFAULT_CAREERS))));
            default -> throw new IllegalArgumentException("Usage: cricket|economy <dir> [seasons [careers]]");
        };
        Path directory = Files.createDirectories(Path.of(args[1]));
        Files.writeString(directory.resolve(part + ".md"), report.markdown());
        String drift = report.drift();
        if (!drift.isEmpty()) {
            Files.writeString(directory.resolve(part + "-drift.md"), drift);
        }
        System.out.print(report.markdown());
        // The simulator's context has threads of its own
        System.exit(0);
    }

    private static BalanceReport cricket() throws ExecutionException, InterruptedException {
        // No web server, which the report has no use for and whose port may be taken
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(InningsSimulatorRunner.class)
                .web(WebApplicationType.NONE).run()) {
            InningsSimulator simulator = context.getBean(InningsSimulator.class);
            TeamRepository teams = context.getBean(TeamRepository.class);
            Team bowling = teams.getTeamByName(InningsSimulatorRunner.BOWLING_SQUAD);
            Team batting = teams.getTeamByName(InningsSimulatorRunner.BATTING_SQUAD);
            List<BalanceReport.Section> sections = new ArrayList<>();
            for (Category category : Category.values()) {
                Team fielding = category == Category.WOMEN ? WomensSides.of(bowling) : bowling;
                Team chasing = category == Category.WOMEN ? WomensSides.of(batting) : batting;
                for (MatchType matchType : MatchType.values()) {
                    String name = (category == Category.WOMEN ? "Women's " : "") + matchType.getLabel();
                    CalibrationReport odds = simulator.massAnalysis(INNINGS, matchType, fielding, chasing, category)
                            .report();
                    sections.add(BalanceReport.Section.of(name + ", odds alone", odds.measures(), odds.format()));
                    CalibrationReport landed = simulator.detailedAnalysis(INNINGS, matchType, fielding, chasing,
                            category).report();
                    sections.add(BalanceReport.Section.of(name + ", every ball landed", landed.measures(),
                            landed.format()));
                    MatchCalibration matches = simulator.matchAnalysis(INNINGS, matchType, fielding, chasing,
                            category);
                    sections.add(BalanceReport.Section.of(name + ", by innings of a match", matches.measures(),
                            matches.format()));
                }
            }
            return new BalanceReport("Cricket", sections);
        }
    }
}
