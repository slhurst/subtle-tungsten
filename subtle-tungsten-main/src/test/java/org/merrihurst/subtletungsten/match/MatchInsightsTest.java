package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.Stoppage;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchInsight;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MatchInsightsTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final Player opener = you.players().get(0);
    private final Player partner = you.players().get(1);
    private final Player third = you.players().get(2);
    private final Player bowler = them.players().get(10);
    private final Player otherBowler = them.players().get(9);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private Match match(MatchType type, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), you, them, type);
    }

    private Innings innings(MatchType type) {
        return new Innings(them, you, _ -> false, type);
    }

    private static MatchInsight insights(Match match) {
        return MatchInsights.of(match, new RulebookCaptain());
    }

    private static BallResult ball(int runs, Player batter) {
        return new BallResult(runs, false, batter, null);
    }

    private static BallResult bowled(Player batter) {
        return new BallResult(0, true, batter, WicketType.BOWLED);
    }

    private static Over dots(Player bowler, Player striker, Player nonStriker) {
        ImmutableList<BallResult> balls = ImmutableList.of(ball(0, striker), ball(0, striker), ball(0, striker),
                ball(0, striker), ball(0, striker), ball(0, striker));
        return new Over(bowler, balls, nonStriker, striker);
    }

    @Test
    void beforeABallTheOpenersHaveNothingBetweenThem() {
        MatchInsight insight = insights(match(MatchType.TWENTY_OVER, innings(MatchType.TWENTY_OVER)));
        assertEquals(new MatchInsight.Partnership(0, 0, List.of(new MatchInsight.Contribution("You1", 0, 0),
                new MatchInsight.Contribution("You2", 0, 0))), insight.partnership());
        assertEquals(List.of(), insight.fallOfWickets());
        assertEquals(List.of(), insight.recentOvers());
        assertEquals(List.of(new MatchInsight.InningsProgress("You", false, false, List.of())), insight.inningses());
        assertEquals(20, insight.scheduledOvers());
        assertNull(insight.target());
        assertEquals("New ball", insight.conditions().ball());
        // A one-day pitch barely wears, so it plays about as a typical one does from start to finish
        assertEquals("Used pitch", insight.conditions().pitch());
        assertEquals("Cloudy", insight.conditions().weather());
        assertEquals("Neutral ground", insight.conditions().ground());
        assertEquals("A ground of the usual size. The rope is 68 m away all round.",
                insight.conditions().groundDetail());
    }

    @Test
    void theWeatherIsTheNextDeliverysAndWarnsOfDewToCome() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchWeather dewy = new MatchWeather(List.of(Weather.Sky.OVERCAST), true);
        Match first = new Match(1, ImmutableList.of(innings(t)), you, them, t, null, dewy);
        MatchInsight.Conditions before = insights(first).conditions();
        assertEquals("Overcast", before.weather());
        assertTrue(before.weatherDetail().endsWith("Dew is expected under the lights in the second innings."));

        Innings finished = InningsFixtures.innings(you, them, t).runs(150).wickets(10).build();
        Match second = new Match(1, ImmutableList.of(finished, new Innings(you, them, _ -> false, t)), you, them, t,
                null, dewy);
        assertEquals("Dew", insights(second).conditions().weather());
    }

    @Test
    void aPartnershipCountsEverythingSinceTheLastWicket() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, ImmutableList.of(ball(4, opener), bowled(opener), ball(1, third),
                BallResult.extra(Extra.WIDE, 1, partner), BallResult.extra(Extra.NO_BALL, 3, partner),
                BallResult.extra(Extra.LEG_BYE, 1, partner), ball(2, third), ball(0, third), ball(0, third)),
                partner, third));

        MatchInsight insight = insights(match(MatchType.TWENTY_OVER, innings));

        assertEquals(new MatchInsight.Partnership(8, 6, List.of(new MatchInsight.Contribution("You2", 2, 2),
                new MatchInsight.Contribution("You3", 3, 4))), insight.partnership());
        assertEquals(List.of(new MatchInsight.FallOfWicket(1, 4, "You1", "0.2", 4)), insight.fallOfWickets());
    }

    @Test
    void thereIsNoPartnershipWhileAnEndWaitsForABatter() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.addOver(dots(bowler, opener, partner));
        innings.setPartOver(new PartOver(otherBowler, ImmutableList.of(ball(2, partner), bowled(partner)), null, opener));

        MatchInsight insight = insights(match(MatchType.TWENTY_OVER, innings));

        assertNull(insight.partnership());
        assertEquals(List.of(new MatchInsight.FallOfWicket(1, 2, "You2", "1.2", 2)), insight.fallOfWickets());
        assertEquals(new MatchInsight.RecentOver(2, "Them10", 2, 1, List.of("2", "W"), false),
                insight.recentOvers().getLast());
        assertEquals(List.of(new MatchInsight.Point(6, 0, 0, 0, 0), new MatchInsight.Point(8, 2, 1, 2, 1)),
                insight.inningses().getFirst().points());
    }

    @Test
    void aRunOutNamesTheNonStrikerAndKeepsTheRunsCompleted() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setPartOver(new PartOver(bowler,
                ImmutableList.of(BallResult.runOut(1, opener, true).withNonStriker(partner)), null, opener));

        assertEquals(List.of(new MatchInsight.FallOfWicket(1, 1, "You2", "0.1", 1)),
                insights(match(MatchType.TWENTY_OVER, innings)).fallOfWickets());
    }

    @Test
    void onlyTheLastFewOversAreListedOldestFirst() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        for (int i = 0; i < 7; i++) {
            innings.addOver(i % 2 == 0 ? dots(bowler, opener, partner) : dots(otherBowler, partner, opener));
        }

        List<MatchInsight.RecentOver> recent = insights(match(MatchType.TWENTY_OVER, innings)).recentOvers();

        assertEquals(List.of(3, 4, 5, 6, 7), recent.stream().map(MatchInsight.RecentOver::over).toList());
        assertTrue(recent.stream().allMatch(MatchInsight.RecentOver::finished));
    }

    @Test
    void everyInningsOfTheMatchIsChartedAndASidesSecondIsMarked() {
        Innings first = InningsFixtures.innings(you, them, MatchType.TEST).runs(12).declared().build();
        Innings second = InningsFixtures.innings(them, you, MatchType.TEST).runs(6).declared().build();
        Innings third = InningsFixtures.innings(you, them, MatchType.TEST).runs(6).overs(2).inProgress().build();

        MatchInsight insight = insights(match(MatchType.TEST, first, second, third));

        assertEquals(List.of(false, true, false),
                insight.inningses().stream().map(MatchInsight.InningsProgress::opponents).toList());
        assertEquals(List.of(false, false, true),
                insight.inningses().stream().map(MatchInsight.InningsProgress::secondInnings).toList());
        assertEquals(List.of(new MatchInsight.Point(6, 0, 0, 0, 0), new MatchInsight.Point(12, 6, 0, 6, 0)),
                insight.inningses().getLast().points());
        assertEquals(0, insight.scheduledOvers(), "a Test innings has no useful limit");
        assertTrue(insight.conditions().ballDetail().startsWith("2 overs old."),
                "each innings starts with a new ball, however many overs the match has seen");
    }

    @Test
    void aLimitedOversInningsShowsItsPhaseAndATestNone() {
        Innings powerplay = InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).overs(5).inProgress().build();
        assertEquals("Powerplay", insights(match(MatchType.TWENTY_OVER, powerplay)).conditions().phase());
        Innings after = InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).overs(6).inProgress().build();
        MatchInsight.Conditions middle = insights(match(MatchType.TWENTY_OVER, after)).conditions();
        assertEquals("Middle overs", middle.phase());
        assertFalse(middle.phaseDetail().isEmpty());

        Innings test = InningsFixtures.innings(you, them, MatchType.TEST).overs(5).inProgress().build();
        MatchInsight.Conditions conditions = insights(match(MatchType.TEST, test)).conditions();
        assertNull(conditions.phase());
        assertNull(conditions.phaseDetail());
    }

    @Test
    void aPartnershipCarriesOnIntoAnOverStoppedForTheOtherEnd() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.addOver(dots(bowler, opener, partner));
        innings.setPartOver(new PartOver(otherBowler, ImmutableList.of(ball(2, partner), ball(4, partner)), partner,
                opener));

        assertEquals(new MatchInsight.Partnership(6, 8, List.of(new MatchInsight.Contribution("You1", 0, 6),
                        new MatchInsight.Contribution("You2", 6, 2))),
                insights(match(MatchType.TWENTY_OVER, innings)).partnership());
    }

    @Test
    void aChaseHasATarget() {
        Innings first = InningsFixtures.innings(them, you, MatchType.TWENTY_OVER).runs(150).overs(20).build();
        Innings chase = innings(MatchType.TWENTY_OVER);
        chase.setRunsToWin(151);

        assertEquals(151, insights(match(MatchType.TWENTY_OVER, first, chase)).target());
    }

    @Test
    void theConditionsSayWhatTheWeatherHasCost() {
        MatchWeather delayed = MatchWeather.NEUTRAL.withStoppages(List.of(new Stoppage(Stoppage.Cause.RAIN, 0, 8)));
        MatchType t = MatchType.TWENTY_OVER;
        Match limited = new Match(1, ImmutableList.of(innings(t)), you, them, t, null, delayed);
        assertTrue(insights(limited).conditions().weatherDetail()
                .endsWith("Rain delayed the start, so each side has 12 overs."));

        Match test = new Match(1, ImmutableList.of(innings(MatchType.TEST)), you, them, MatchType.TEST, null, delayed);
        assertTrue(insights(test).conditions().weatherDetail()
                .endsWith("Stoppages for the weather have cost 8 overs so far."));
    }

    @Test
    void theWindIsToldForTheEndTheNextOverIsFrom() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchWeather windy = MatchWeather.NEUTRAL.withWinds(List.of(new Wind(15, 0)));
        Innings innings = innings(t);
        Match match = new Match(1, ImmutableList.of(innings), you, them, t, null, windy);
        assertEquals("Fresh breeze", insights(match).conditions().wind());
        assertTrue(insights(match).conditions().windDetail().contains("into the bowler's face"));
        innings.addOver(dots(bowler, opener, partner));
        assertTrue(insights(match).conditions().windDetail().contains("from behind the bowler"));
        assertNull(insights(match(t, innings(t))).conditions().wind(), "nothing is said of a calm");
        assertNull(insights(match(t, innings(t))).conditions().windDetail());
    }
}
