package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class AchievementsTest {

    private static final int US = 3;
    private static final int THEM = 4;

    private static Fixture fixture(CompetitionFormat format) {
        return new Fixture(1, 2027, 5, format, CountyPyramid.ONE, 0, US, THEM, false);
    }

    private static InningsScore innings(int club, int runs, int wickets, int balls) {
        return new InningsScore(club, runs, wickets, balls, false, List.of(), List.of());
    }

    private static Set<Achievement> earned(CompetitionFormat format, Outcome outcome, String summary,
                                           InningsScore... innings) {
        return Achievements.of(fixture(format), new FixtureResult(1, outcome.classify(fixture(format)), List.of(),
                summary, 1, new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings))), US);
    }

    @Test
    void aWinByAnInningsCounts() {
        assertEquals(EnumSet.of(Achievement.INNINGS_VICTORY), earned(CricketFormats.FOUR_DAY, Outcome.HOME_WIN,
                "Us won by an innings and 3 runs", innings(US, 500, 5, 600), innings(THEM, 200, 10, 300),
                innings(THEM, 297, 10, 400)));
    }

    @Test
    void theOtherSidesWinCountsForNothing() {
        assertEquals(Set.of(), earned(CricketFormats.FOUR_DAY, Outcome.AWAY_WIN, "Them won by an innings and 3 runs",
                innings(THEM, 500, 5, 600), innings(US, 200, 10, 300), innings(US, 297, 10, 400)));
    }

    @Test
    void aSmallTotalDefendedInAFullT20Counts() {
        assertEquals(EnumSet.of(Achievement.DEFEND_UNDER_120, Achievement.BY_A_WHISKER),
                earned(CricketFormats.T20, Outcome.HOME_WIN, "Us won by 4 runs", innings(US, 110, 7, 120),
                        innings(THEM, 106, 9, 120)));
        assertEquals(Set.of(), earned(CricketFormats.T20, Outcome.HOME_WIN, "Us won by 20 runs (DLS method)",
                innings(US, 80, 2, 60), innings(THEM, 60, 3, 60)), "an innings the rain cut short");
    }

    @Test
    void aMatchSettledAfterwardsWasNotWonInIt() {
        assertEquals(Set.of(), earned(CricketFormats.T20, Outcome.HOME_WIN, "Match tied. Us won the super over",
                innings(US, 110, 10, 100), innings(THEM, 110, 10, 100)));
    }

    @Test
    void chasesAndWicketMarginsCount() {
        assertEquals(EnumSet.of(Achievement.CHASE_300, Achievement.LAST_WICKET),
                earned(CricketFormats.ONE_DAY, Outcome.HOME_WIN, "Us won by 1 wicket with 2 balls remaining",
                        innings(THEM, 301, 6, 300), innings(US, 302, 9, 298)));
        assertEquals(EnumSet.of(Achievement.TEN_WICKETS),
                earned(CricketFormats.ONE_DAY, Outcome.HOME_WIN, "Us won by 10 wickets", innings(THEM, 90, 10, 150),
                        innings(US, 91, 0, 80)));
    }

    @Test
    void winningAfterFollowingOnCounts() {
        assertEquals(EnumSet.of(Achievement.FOLLOW_ON), earned(CricketFormats.FOUR_DAY, Outcome.HOME_WIN,
                "Us won by 20 runs", innings(THEM, 500, 8, 600), innings(US, 200, 10, 300), innings(US, 450, 10, 700),
                innings(THEM, 130, 10, 200)));
    }

    @Test
    void theSidesOwnBattersAndBowlersCountEvenInDefeat() {
        InningsScore ours = new InningsScore(US, 220, 3, 120, false,
                List.of(new InningsScore.Batting(1, "A", 201, 90, true)), List.of());
        InningsScore theirs = new InningsScore(THEM, 221, 7, 118, false,
                List.of(new InningsScore.Batting(2, "B", 100, 50, true)),
                List.of(new InningsScore.Bowling(3, "C", 24, 30, 7)));
        assertEquals(EnumSet.of(Achievement.DOUBLE_HUNDRED, Achievement.T20_HUNDRED, Achievement.SEVEN_WICKETS),
                earned(CricketFormats.T20, Outcome.AWAY_WIN, "Them won by 3 wickets", ours, theirs));
    }

    private static Team team(String name, long id) {
        return new Team(IntStream.rangeClosed(1, 11).mapToObj(i -> new Player(name + i, new BattingAttributes(50),
                new BowlingAttributes(50))).collect(ImmutableList.toImmutableList()), name, id);
    }

    /** Which margins a real match's summary earns the side that won it. */
    private static Set<Achievement> wonBy(MatchType type, int[]... scores) {
        Team a = team("A", 1);
        Team b = team("B", 2);
        // Each score is the side (0 or 1), its runs and its wickets
        ImmutableList<Innings> innings = Arrays.stream(scores).map(s -> InningsFixtures
                .innings(s[0] == 0 ? a : b, s[0] == 0 ? b : a, type).runs(s[1]).wickets(s[2]).build())
                .collect(ImmutableList.toImmutableList());
        String summary = new Match(1, innings, a, b, type).result().summary();
        return earned(CricketFormats.FOUR_DAY, Outcome.HOME_WIN, summary);
    }

    @Test
    void theMarginsAreReadFromTheSummariesMatchesGive() {
        MatchType t20 = MatchType.TWENTY_OVER;
        assertEquals(EnumSet.of(Achievement.INNINGS_VICTORY), wonBy(MatchType.TEST, new int[]{0, 400, 10},
                new int[]{1, 100, 10}, new int[]{1, 150, 10}));
        assertEquals(EnumSet.of(Achievement.BY_A_WHISKER), wonBy(t20, new int[]{0, 100, 6}, new int[]{1, 99, 10}));
        assertEquals(EnumSet.of(Achievement.LAST_WICKET), wonBy(t20, new int[]{0, 100, 6}, new int[]{1, 101, 9}));
        assertEquals(EnumSet.of(Achievement.TEN_WICKETS), wonBy(t20, new int[]{0, 100, 6}, new int[]{1, 101, 0}));
    }

    private static UserSeason season(int year, Division division, int position, int target, boolean... did) {
        return new UserSeason(year, US, division, position, 8, target, did[0], did[1], did[2], did[3]);
    }

    private static Set<Achievement> fromSeasons(UserSeason... seasons) {
        return Achievements.fromSeasons(Arrays.asList(seasons)).stream().map(Feat::achievement)
                .collect(Collectors.toSet());
    }

    @Test
    void aNationalLeagueSideTakenToTheTopCounts() {
        UserSeason bottom = season(2027, CountyPyramid.NATIONAL_NORTH, 1, 0, true, true, false, false);
        UserSeason top = season(2031, CountyPyramid.TWO, 2, 0, false, true, false, false);

        assertEquals(EnumSet.of(Achievement.CHAMPIONS, Achievement.PROMOTION, Achievement.FROM_THE_NATIONAL_LEAGUE),
                fromSeasons(bottom, top));
        assertEquals(EnumSet.of(Achievement.PROMOTION), fromSeasons(top));
    }

    @Test
    void runsOfSeasonsCount() {
        UserSeason down = season(2027, CountyPyramid.ONE, 8, 0, false, false, true, false);
        UserSeason up = season(2028, CountyPyramid.TWO, 1, 6, true, true, false, true);

        assertEquals(EnumSet.of(Achievement.CHAMPIONS, Achievement.PROMOTION, Achievement.CUP_WINNERS,
                Achievement.THE_DOUBLE, Achievement.BOUNCE_BACK, Achievement.ABOVE_STATION),
                fromSeasons(down, up));
        UserSeason[] ten = new UserSeason[10];
        Arrays.setAll(ten, i -> season(2027 + i, CountyPyramid.ONE, 1, 0, true, false, false, false));
        assertEquals(EnumSet.of(Achievement.CHAMPIONS, Achievement.THREE_IN_A_ROW, Achievement.LOYAL_SERVANT),
                fromSeasons(ten));
    }

    @Test
    void anAchievementIsKeptTheFirstTimeAlone() {
        List<Feat> feats = List.of(new Feat(Achievement.FOLLOW_ON, 2027, 1, US, THEM));

        assertSame(feats, Achievements.adding(feats, List.of(new Feat(Achievement.FOLLOW_ON, 2028, 1, US, THEM))));
        assertEquals(2, Achievements.adding(feats, List.of(new Feat(Achievement.CHASE_300, 2028, 1, US, THEM))).size());
    }
}
