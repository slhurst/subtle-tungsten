package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BalanceReportTest {

    private static BalanceReport report(CalibrationReport.Measure... measures) {
        return new BalanceReport("Cricket",
                List.of(BalanceReport.Section.of("T20", List.of(measures), "the whole report\n")));
    }

    @Test
    void everyFigureIsListedWithTheWholeReport() {
        String markdown = report(new CalibrationReport.Measure("Runs per innings", 150, 140, 165),
                new CalibrationReport.Measure("Balls per wicket", 16.966, 17, 24)).markdown();

        assertTrue(markdown.contains("| ok | Runs per innings | 150 | 140 to 165 |"), markdown);
        assertTrue(markdown.contains("| **OFF** | Balls per wicket | 16.97 | 17 to 24 |"), markdown);
        assertTrue(markdown.contains("the whole report\n```"), markdown);
    }

    @Test
    void driftListsOnlyWhatIsOff() {
        String drift = report(new CalibrationReport.Measure("Runs per innings", 150, 140, 165),
                new CalibrationReport.Measure("Sixes per innings", Double.NaN, 3, 12)).drift();

        assertTrue(drift.contains("### Cricket: T20"), drift);
        assertTrue(drift.contains("| **OFF** | Sixes per innings | - | 3 to 12 |"), drift);
        assertFalse(drift.contains("Runs per innings"), drift);
    }

    @Test
    void nothingOffIsNoDrift() {
        assertEquals("", report(new CalibrationReport.Measure("Runs per innings", 150, 140, 165)).drift());
    }

    @Test
    void theEconomysChecksAreItsLines() {
        BalanceReport.Section section = BalanceReport.Section.of(new EconomyReport(List.of()));

        assertEquals(new EconomyReport(List.of()).checks().size(), section.lines().size());
        assertTrue(section.lines().stream().anyMatch(line -> !line.passed()));
        assertTrue(section.detail().startsWith("Economy report"));
    }
}
