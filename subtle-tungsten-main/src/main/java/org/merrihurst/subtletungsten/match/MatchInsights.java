package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchInsight;
import org.merrihurst.subtletungsten.engine.BallChanges;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.ball.BallCondition;
import org.merrihurst.subtletungsten.engine.ball.GroundCondition;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.LightCondition;
import org.merrihurst.subtletungsten.engine.ball.PitchCondition;
import org.merrihurst.subtletungsten.engine.ball.WeatherCondition;
import org.merrihurst.subtletungsten.engine.ball.WindCondition;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * Works out the {@link MatchInsight} for the latest innings of a match. Like {@link InningsView}, it reads a mutable
 * {@link Innings}, so call it while holding the latest innings' lock. The earlier ones are complete, so no longer change.
 */
final class MatchInsights {

    /**
     * How many of the latest overs are listed.
     */
    static final int RECENT_OVERS = 5;

    private MatchInsights() {
    }

    /**
     * @param captain says which ball the side bowling is using
     */
    static MatchInsight of(Match match, Captain captain) {
        Innings innings = match.getLatestInnings();
        List<Bowled> overs = overs(innings);

        List<MatchInsight.FallOfWicket> fallen = new ArrayList<>();
        // The balls since the last wicket
        List<BallResult> stand = new ArrayList<>();
        int runs = innings.getOpeningPenalties();
        int legalBalls = 0;
        for (Bowled over : overs) {
            for (BallResult ball : over.balls()) {
                runs += ball.runs();
                if (ball.isLegal()) {
                    legalBalls++;
                }
                stand.add(ball);
                if (ball.wicket()) {
                    fallen.add(new MatchInsight.FallOfWicket(fallen.size() + 1, runs, ball.dismissed().name(),
                            Scorecard.formatOvers(legalBalls, innings.getMatchType().ballsPerOver()),
                            runs(stand)));
                    stand.clear();
                }
            }
        }

        List<MatchInsight.RecentOver> recent = new ArrayList<>();
        for (int i = Math.max(0, overs.size() - RECENT_OVERS); i < overs.size(); i++) {
            Bowled over = overs.get(i);
            recent.add(new MatchInsight.RecentOver(i + 1, over.bowler().name(), runs(over.balls()),
                    wickets(over.balls()), over.balls().stream().map(InningsView::symbol).toList(), over.finished()));
        }

        List<MatchInsight.InningsProgress> progress = new ArrayList<>();
        List<Team> batted = new ArrayList<>();
        for (Innings each : match.inningses()) {
            Team team = each.getBattingTeam();
            progress.add(new MatchInsight.InningsProgress(team.name(), !team.equals(match.playerTeam()),
                    batted.contains(team), points(each)));
            batted.add(team);
        }

        PitchCondition pitch = PitchCondition.of(match.surface(), match.unrolledPitch(), match.progress(),
                match.rolled());
        NewBallRule.BallInUse inUse = captain.takeNewBall(innings);
        BallCondition ball = BallCondition.of(innings.getMatchType(), inUse.age(), inUse.earlierBalls(),
                BallChanges.ageInPlay(innings.getMatchType(), innings.getOvers(), inUse.age()), match.dayNight());
        WeatherCondition weather = WeatherCondition.of(match.weatherNow(), match.isDewToCome());
        InningsPhase phase = InningsPhase.of(innings.getMatchType(), innings.getMaxOvers(), innings.getOvers().size());
        // Before a new batter comes in, the ground is described for a right-hander
        Player striker = innings.nextStriker();
        End towards = End.of(innings.getOvers().size()).opposite();
        BattingHand hand = striker == null ? BattingHand.RIGHT : striker.battingAttributes().hand();
        GroundCondition ground = GroundCondition.of(match.ground(), towards, hand);
        WindCondition wind = WindCondition.of(match.weatherNow().wind(), towards, hand);
        return new MatchInsight(partnership(innings, stand), List.copyOf(fallen), List.copyOf(recent),
                List.copyOf(progress), match.type().isMultiDay() ? 0 : innings.getMaxOvers(),
                innings.getMatchType().ballsPerOver(), innings.getRunsToWin(),
                new MatchInsight.Conditions(pitch.name(), pitch.detail(), ball.name(), ball.detail(), weather.name(),
                        weather.detail() + LightCondition.of(match) + timeLost(match),
                        phase.label(), phase.detail(), ground.name(), ground.detail(),
                        wind == null ? null : wind.name(), wind == null ? null : wind.detail()));
    }

    /**
     * @return a sentence on what stoppages have cost the match, with a space before it, or an empty string if nothing
     */
    private static String timeLost(Match match) {
        int lost = match.oversLostToWeather();
        if (!match.type().isMultiDay()) {
            return rain(match, lost);
        }
        if (lost == 0) {
            return "";
        }
        return " Stoppages for the weather have cost " + lost + (lost == 1 ? " over" : " overs") + " so far.";
    }

    /**
     * @return as {@link #timeLost}, for a limited-overs match, with the par score of a chase rain might yet stop
     */
    private static String rain(Match match, int lost) {
        String cost = "";
        if (lost > 0) {
            boolean delayedOnly = match.weather().stoppages().stream()
                    .noneMatch(s -> s.from() > 0 && s.from() <= match.oversBowled());
            cost = delayedOnly ? " Rain delayed the start, so each side has " + match.oversPerInnings() + " overs."
                    : " Rain has cut this innings to " + match.getLatestInnings().getMaxOvers() + " overs.";
        }
        OptionalInt par = match.parScore();
        if (par.isPresent() && match.weather().skyOn(1) != Weather.Sky.CLEAR) {
            cost += " The par score (DLS method) is " + par.getAsInt() + ".";
        }
        return cost;
    }

    /**
     * @param stand the balls since the last wicket
     */
    private static MatchInsight.Partnership partnership(Innings innings, List<BallResult> stand) {
        List<Player> atCrease = innings.battersAtTheCrease();
        if (atCrease.size() < 2) {
            return null;
        }
        // In batting order, so the two don't swap places in the page every time the strike changes
        List<MatchInsight.Contribution> batters = innings.getBattingTeam().players().stream()
                .filter(atCrease::contains)
                .map(p -> new MatchInsight.Contribution(p.name(),
                        stand.stream().filter(b -> p.equals(b.batter())).mapToInt(BallResult::batterRuns).sum(),
                        (int) stand.stream().filter(b -> p.equals(b.batter()) && b.faced()).count()))
                .toList();
        return new MatchInsight.Partnership(runs(stand), (int) stand.stream().filter(BallResult::faced).count(),
                batters);
    }

    private static List<MatchInsight.Point> points(Innings innings) {
        List<MatchInsight.Point> points = new ArrayList<>();
        int balls = 0;
        int runs = innings.getOpeningPenalties();
        int wickets = 0;
        for (Bowled over : overs(innings)) {
            int overRuns = runs(over.balls());
            int overWickets = wickets(over.balls());
            balls += Over.legalBalls(over.balls());
            runs += overRuns;
            wickets += overWickets;
            points.add(new MatchInsight.Point(balls, runs, wickets, overRuns, overWickets));
        }
        return List.copyOf(points);
    }

    /**
     * An over of an innings, finished or not.
     */
    private record Bowled(Player bowler, List<BallResult> balls, boolean finished) {
    }

    private static List<Bowled> overs(Innings innings) {
        List<Bowled> overs = new ArrayList<>(innings.getOvers().stream()
                .map(o -> new Bowled(o.bowler(), o.ballResults(), true))
                .toList());
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            overs.add(new Bowled(partOver.bowler(), partOver.balls(), false));
        }
        return overs;
    }

    private static int runs(List<BallResult> balls) {
        return balls.stream().mapToInt(BallResult::runs).sum();
    }

    private static int wickets(List<BallResult> balls) {
        return (int) balls.stream().filter(BallResult::wicket).count();
    }
}
