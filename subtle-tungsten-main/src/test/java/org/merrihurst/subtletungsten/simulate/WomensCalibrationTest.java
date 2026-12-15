package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The women's odds against the women's reference figures ({@code docs/womens-cricket.md}), as
 * {@link CalibrationReportTest} holds the men's to theirs. Rerun {@code InningsSimulatorRunner --women} for the full
 * report when one of these fails.
 */
@Slow
@SpringBootTest
class WomensCalibrationTest {

    private static final Team SOUTH_AFRICA = WomensSides.of(InningsSimulatorDeterminismTest.SOUTH_AFRICA);
    private static final Team ENGLAND = WomensSides.of(InningsSimulatorDeterminismTest.ENGLAND);

    @Autowired
    InningsSimulator inningsSimulator;

    private static void assertOnTarget(CalibrationReport report) {
        List<CalibrationReport.Measure> off = report.measures().stream().filter(m -> !m.onTarget()).toList();
        assertTrue(off.isEmpty(), off + "\n" + report.format());
    }

    @Test
    void everyFormatIsOnTarget() throws ExecutionException, InterruptedException {
        for (MatchType matchType : List.of(MatchType.FOUR_DAY, MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            assertOnTarget(inningsSimulator.massAnalysis(300, matchType, SOUTH_AFRICA, ENGLAND, Category.WOMEN)
                    .report());
        }
    }

    @Test
    void everyFormatIsOnTargetInDetail() throws ExecutionException, InterruptedException {
        for (MatchType matchType : List.of(MatchType.FOUR_DAY, MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            assertOnTarget(inningsSimulator.detailedAnalysis(300, matchType, SOUTH_AFRICA, ENGLAND, Category.WOMEN)
                    .report());
        }
    }

    /**
     * Whole limited-overs matches are about as even between batting first and chasing as real ones, which is what a
     * women's innings lasting as long as a men's and making fewer runs should give.
     */
    @Test
    void battingFirstWinsAboutHalfTheLimitedOversMatches() {
        for (MatchType matchType : List.of(MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            List<List<Innings>> matches = IntStream.rangeClosed(1, 200).parallel()
                    .mapToObj(seed -> InningsSimulator.playMatch(seed % 2 == 0 ? SOUTH_AFRICA : ENGLAND,
                            seed % 2 == 0 ? ENGLAND : SOUTH_AFRICA, seed, matchType, Category.WOMEN))
                    .toList();
            long decided = matches.stream().filter(m -> m.get(0).getRuns() != m.get(1).getRuns()).count();
            long first = matches.stream().filter(m -> m.get(0).getRuns() > m.get(1).getRuns()).count();
            double share = 100.0 * first / decided;
            assertTrue(share >= 40 && share <= 62, matchType + ": batting first won " + share + "%");
        }
    }

    @Test
    void theSidesBowlAtWomensSpeeds() {
        assertEquals(73, ENGLAND.players().stream().filter(p -> p.name().equals("ST Finn")).findFirst()
                .orElseThrow().bowlingAttributes().speedInMph());
    }
}
