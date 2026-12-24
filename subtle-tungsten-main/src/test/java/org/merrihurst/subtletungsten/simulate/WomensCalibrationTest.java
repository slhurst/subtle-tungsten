package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.moment.MomentRule;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The women's odds against the women's reference figures ({@code docs/womens-cricket.md}), as
 * {@link CalibrationReportTest} holds the men's to theirs. Rerun {@code InningsSimulatorRunner --women} for the full
 * report when one of these fails.
 * <p>
 * The figures are held to the same sides the report plays, the static squads with their finer ratings, because the
 * targets are as narrow as the real game's spread and those sides are the ones the women's odds are tuned on. The
 * determinism test's unrated XIs score about a tenth more and take a tenth longer to bowl out, so no table could put
 * both in the middle of every range. The moments, compared with a men's match, keep the unrated XIs on both sides.
 */
@Slow
@SpringBootTest
class WomensCalibrationTest {

    private static final Team SOUTH_AFRICA = WomensSides.of(InningsSimulatorDeterminismTest.SOUTH_AFRICA);
    private static final Team ENGLAND = WomensSides.of(InningsSimulatorDeterminismTest.ENGLAND);

    @Autowired
    InningsSimulator inningsSimulator;

    @Autowired
    TeamRepository teams;

    /** The rated static squads, bowling at women's speeds, as {@code InningsSimulatorRunner --women} plays them. */
    private Team bowling;
    private Team batting;

    @BeforeEach
    void ratedSides() {
        bowling = WomensSides.of(teams.getTeamByName(InningsSimulatorRunner.BOWLING_SQUAD));
        batting = WomensSides.of(teams.getTeamByName(InningsSimulatorRunner.BATTING_SQUAD));
    }

    private static void assertOnTarget(CalibrationReport report) {
        List<CalibrationReport.Measure> off = report.measures().stream().filter(m -> !m.onTarget()).toList();
        assertTrue(off.isEmpty(), off + "\n" + report.format());
    }

    @Test
    void everyFormatIsOnTarget() throws ExecutionException, InterruptedException {
        for (MatchType matchType : List.of(MatchType.FOUR_DAY, MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            assertOnTarget(inningsSimulator.massAnalysis(300, matchType, bowling, batting, Category.WOMEN)
                    .report());
        }
    }

    @Test
    void everyFormatIsOnTargetInDetail() throws ExecutionException, InterruptedException {
        for (MatchType matchType : List.of(MatchType.FOUR_DAY, MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            // A four-day innings' total varies so much that 300 of them can land several runs either side of the
            // mean, which sits only a few runs inside its target, so it takes twice as many to judge
            // A T20's bowled share sits just inside its target (26.7% over 10,000 innings, against at most 27%), and
            // has so few wickets an innings that chance alone moves it by a point over 300
            int innings = matchType.isMultiDay() ? 600 : matchType == MatchType.TWENTY_OVER ? 3000 : 300;
            assertOnTarget(inningsSimulator.detailedAnalysis(innings, matchType, bowling, batting, Category.WOMEN)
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
                    .mapToObj(seed -> InningsSimulator.playMatch(seed % 2 == 0 ? bowling : batting,
                            seed % 2 == 0 ? batting : bowling, seed, matchType, Category.WOMEN))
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

    /**
     * The moments that get past the default threshold an innings, over whole matches of the format.
     */
    private static double bigMomentsAnInnings(MatchType matchType, Category category, int matches) {
        Team southAfrica = category == Category.WOMEN ? SOUTH_AFRICA : InningsSimulatorDeterminismTest.SOUTH_AFRICA;
        Team england = category == Category.WOMEN ? ENGLAND : InningsSimulatorDeterminismTest.ENGLAND;
        return IntStream.rangeClosed(1, matches).parallel().mapToObj(seed -> {
            List<Innings> inningses = InningsSimulator.playMatch(seed % 2 == 0 ? southAfrica : england,
                    seed % 2 == 0 ? england : southAfrica, seed, matchType, category);
            Match match = new Match(seed, ImmutableList.copyOf(inningses), inningses.getFirst().getBattingTeam(),
                    inningses.getFirst().getBowlingTeam(), matchType, null, MatchWeather.NEUTRAL,
                    PitchSurface.NEUTRAL).withCategory(category);
            return inningses.stream().mapToLong(innings -> MomentRule.of(match, innings, Stakes.NONE).stream()
                    .flatMap(List::stream).flatMap(Optional::stream).filter(MomentThreshold.DEFAULT::lets).count())
                    .boxed().toList();
        }).flatMap(List::stream).mapToLong(Long::longValue).average().orElseThrow();
    }

    /**
     * Fewer sixes and fifties would leave a women's match with fewer moments, so a women's six weighs more and a
     * woman is set sooner, and about as many balls are stopped for as in a men's match.
     */
    @Test
    void aWomensMatchIsStoppedForAboutAsOftenAsAMens() {
        for (MatchType matchType : List.of(MatchType.FOUR_DAY, MatchType.TWENTY_OVER)) {
            // Enough four-day matches that one side's luck in a few of them can't carry it out of the band
            int matches = matchType == MatchType.FOUR_DAY ? 100 : 60;
            double womens = bigMomentsAnInnings(matchType, Category.WOMEN, matches);
            double mens = bigMomentsAnInnings(matchType, Category.MEN, matches);
            assertEquals(mens, womens, mens * 0.2, matchType + ": women's moments an innings against men's");
        }
    }
}
