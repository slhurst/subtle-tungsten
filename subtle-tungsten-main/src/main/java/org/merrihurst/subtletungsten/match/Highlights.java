package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.Highlight;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentSetting;
import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.match.MatchService.RequestRefused;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A finished match's moments again, in order, for its end page to play as a reel (docs/3d-moments.md, "Highlights").
 * Nothing is kept for it: like everything about moments, the reel is rebuilt from the scorecard each time it's asked
 * for, by the code that described each ball as it was bowled ({@link InningsView#overBalls}), so a highlight is the
 * moment the innings page showed.
 * <p>
 * A list of highlights comes without their scripts, each of which is several kilobytes, and the page asks for a
 * script by its ball's address when it's about to play it. So the end page, which carries the list, stays small, and
 * a reel nobody watches costs nothing.
 */
@Service
public class Highlights {

    /** A reel is at most this long: the heaviest moments of the match, which a long one has many more of. */
    public static final int MOST = 12;

    /** A match with fewer moments than this that the setting lets through shows its heaviest few instead. */
    public static final int FEWEST = 3;

    private final MatchService matches;
    private final Occasions occasions;
    private final WinChances chances;

    /**
     * Highlights of matches that are all played for themselves at a plain ground.
     */
    public Highlights(MatchService matches) {
        this(matches, Occasions.NONE, WinChances.NONE);
    }

    /**
     * Highlights that say nothing of the chances of the result.
     */
    public Highlights(MatchService matches, Occasions occasions) {
        this(matches, occasions, WinChances.NONE);
    }

    /**
     * @param occasions says where each match was played and what rode on it, so that a highlight weighs what it
     *                  did as it was bowled and is scripted for the same rope
     */
    @Autowired
    public Highlights(MatchService matches, Occasions occasions, WinChances chances) {
        this.chances = chances;
        this.matches = matches;
        this.occasions = occasions;
    }

    /**
     * A ball that is a moment, by where it is in the match.
     *
     * @param innings  which innings, counting from 0
     * @param over     which over of the innings, counting from 0
     * @param delivery which of the over's deliveries, counting from 0
     * @param order    its place among the match's moments
     */
    private record Pick(int innings, int over, int delivery, int order, Moment moment) {
    }

    /**
     * @param setting which moments the user watches as they play. {@link MomentThreshold#OFF} is taken as the
     *                default, as a reel is only played when it's asked for
     * @return the reel {@link #reel(UUID, long, HighlightChoice)} gives for every kind of moment in every innings
     */
    public List<Highlight> reel(UUID clientId, long matchId, MomentThreshold setting) {
        return reel(clientId, matchId, new HighlightChoice(setting, HighlightChoice.Kinds.ALL, null));
    }

    /**
     * @param choice which moments the user wants to see
     * @return the match's highlights in the order they happened, without their scripts: of the moments of the kind
     * and innings chosen, those heavy enough, or the heaviest {@value #FEWEST} if fewer than that are, and never more
     * than the heaviest {@value #MOST}. It's empty if the match has no moment of the kind and innings chosen, and a
     * fixture that was simulated has no balls to show, so has none
     * @throws RequestRefused if this client has no such match, or it isn't over
     */
    public List<Highlight> reel(UUID clientId, long matchId, HighlightChoice choice) {
        Match match = finished(clientId, matchId);
        // Looked up before any innings is locked, as it may take the career's lock
        Occasion occasion = occasions.of(clientId, match);
        MomentThreshold threshold = choice.threshold();
        List<List<List<Optional<Moment>>>> moments = moments(match, occasion);
        List<List<List<BallResult>>> balls = balls(match);
        List<Pick> all = picks(moments).stream().filter(p -> choice.takes(p.innings() + 1, p.moment(),
                balls.get(p.innings()).get(p.over()).get(p.delivery()))).toList();
        List<Pick> let = all.stream().filter(p -> threshold.lets(p.moment())).toList();
        List<Pick> chosen = heaviest(let.size() < FEWEST ? heaviest(all, FEWEST) : let, MOST);
        // Two picks of one over are described together, as an over is described whole
        Map<List<Integer>, List<MatchState.Ball>> overs = new HashMap<>();
        return chosen.stream().map(p -> highlight(match, p.innings(), p.over(), p.delivery(),
                overs.computeIfAbsent(List.of(p.innings(), p.over()),
                        _ -> over(match, p.innings(), p.over(), moments.get(p.innings()).get(p.over()), occasion))
                        .get(p.delivery())).withoutScript()).toList();
    }

    /**
     * @param innings  which innings of the match, counting from 1
     * @param over     which over of the innings, counting from 1
     * @param delivery its place among the over's deliveries, wides and no-balls included, counting from 1
     * @return the highlight that ball is, with its script
     * @throws RequestRefused if this client has no such match, it isn't over, no such ball was bowled in it, or the
     *                        ball has no script to play
     */
    public Highlight one(UUID clientId, long matchId, int innings, int over, int delivery) {
        Match match = finished(clientId, matchId);
        Occasion occasion = occasions.of(clientId, match);
        List<List<List<Optional<Moment>>>> moments = moments(match, occasion);
        boolean bowled = innings >= 1 && innings <= moments.size()
                && over >= 1 && over <= moments.get(innings - 1).size()
                && delivery >= 1 && delivery <= moments.get(innings - 1).get(over - 1).size();
        MatchState.Ball ball = !bowled ? null
                : over(match, innings - 1, over - 1, moments.get(innings - 1).get(over - 1), occasion)
                .get(delivery - 1);
        if (ball == null || ball.moment() == null || ball.moment().script() == null) {
            throw new RequestRefused(RequestRefused.Reason.NOT_FOUND, "Match " + matchId + " has no moment to play at "
                    + "innings " + innings + ", over " + over + ", delivery " + delivery);
        }
        return highlight(match, innings - 1, over - 1, delivery - 1, ball);
    }

    /**
     * Where a reel is played and what the sides wear, which the page is told once for all its moments, as the innings
     * page is with each reply.
     *
     * @param setting     the ground as the match ended, and the kits of the sides batting and fielding in its last
     *                    innings
     * @param battingTeam who batted in that innings, so the page can tell which kit is whose in an earlier one
     */
    public record Stage(MomentSetting setting, String battingTeam) {
    }

    /**
     * A career's fixture is only known as one until its week has been played, so a reel watched after that is at a
     * plain ground, with its moments unlifted.
     *
     * @throws RequestRefused if this client has no such match, or it isn't over
     */
    public Stage stage(UUID clientId, long matchId) {
        Match match = finished(clientId, matchId);
        Occasion occasion = occasions.of(clientId, match);
        Innings last = match.getLatestInnings();
        return MatchService.locked(last, () -> new Stage(occasion.setting(match), last.getBattingTeam().name()));
    }

    private Match finished(UUID clientId, long matchId) {
        Match match = matches.match(clientId, matchId);
        if (!match.isComplete()) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, "Match " + matchId + " isn't over yet");
        }
        return match;
    }

    /**
     * @return the moment each ball of the match is, if it's one, by innings, over and delivery. Each innings is read
     * under its own lock, one at a time, though nothing changes in a match that's over
     */
    private List<List<List<Optional<Moment>>>> moments(Match match, Occasion occasion) {
        return match.inningses().stream()
                .map(innings -> MatchService.locked(innings, () -> InningsView.moments(match, innings, occasion, chances)))
                .toList();
    }

    /**
     * @return each ball of the match by innings, over and delivery, as {@link #moments} lists their moments: the
     * finished overs, then the over in progress, as {@code MomentRule} reads them. Each innings is read under its own
     * lock, at another time than its moments are, which is safe only because nothing changes in a match that's over,
     * so the two lists always line up
     */
    private static List<List<List<BallResult>>> balls(Match match) {
        return match.inningses().stream().map(innings -> MatchService.locked(innings, () -> {
            List<List<BallResult>> overs = new ArrayList<>();
            innings.getOvers().forEach(over -> overs.add(List.copyOf(over.ballResults())));
            if (innings.getPartOver() != null) {
                overs.add(List.copyOf(innings.getPartOver().balls()));
            }
            return List.copyOf(overs);
        })).toList();
    }

    /**
     * @return every moment of the match that some setting would show, in the order they happened. Nothing lighter is
     * ever scripted, such as a four with the match not on the line
     */
    private static List<Pick> picks(List<List<List<Optional<Moment>>>> moments) {
        List<Pick> picks = new ArrayList<>();
        for (int i = 0; i < moments.size(); i++) {
            for (int o = 0; o < moments.get(i).size(); o++) {
                List<Optional<Moment>> over = moments.get(i).get(o);
                for (int d = 0; d < over.size(); d++) {
                    Moment moment = over.get(d).orElse(null);
                    if (moment != null && MomentThreshold.anyLets(moment.weight())) {
                        picks.add(new Pick(i, o, d, picks.size(), moment));
                    }
                }
            }
        }
        return picks;
    }

    /**
     * @return the heaviest {@code most} of the picks, the earlier of two that weigh the same, in the order they
     * happened
     */
    private static List<Pick> heaviest(List<Pick> picks, int most) {
        // The sort is stable, so picks of one weight stay in order
        return picks.stream().sorted(Comparator.comparingInt((Pick p) -> p.moment().weight()).reversed())
                .limit(most).sorted(Comparator.comparingInt(Pick::order)).toList();
    }

    /**
     * @param innings which innings, counting from 0, as {@code over} does
     * @param inOver  the moment each of the over's deliveries is
     * @return the over's balls as the innings page was sent them, each moment with its script if it has one
     */
    private List<MatchState.Ball> over(Match match, int innings, int over, List<Optional<Moment>> inOver,
                                              Occasion occasion) {
        return MatchService.locked(match.inningses().get(innings),
                () -> InningsView.overBalls(match, innings + 1, over, inOver, occasion, chances));
    }

    /**
     * @param innings which innings, counting from 0, as {@code over} and {@code delivery} do
     * @param ball    the ball there, which is a moment
     */
    private static Highlight highlight(Match match, int innings, int over, int delivery, MatchState.Ball ball) {
        MatchState.Moment moment = ball.moment();
        return new Highlight(innings + 1, over + 1, delivery + 1, inningsName(innings + 1),
                match.inningses().get(innings).getBattingTeam().name(), (ball.over() - 1) + "." + ball.ball(),
                ball.bowler(), ball.batter(), outcome(ball), ball.runs() + "/" + ball.wickets(),
                title(Moment.Kind.valueOf(moment.kind())), moment.script() != null, moment);
    }

    /**
     * @param number which innings of the match, counting from 1
     * @return the innings in words, e.g. {@code "2nd innings"}
     */
    public static String inningsName(int number) {
        return switch (number) {
            case 1 -> "1st innings";
            case 2 -> "2nd innings";
            case 3 -> "3rd innings";
            default -> number + "th innings";
        };
    }

    static String title(Moment.Kind kind) {
        return switch (kind) {
            case RESULT -> "The result";
            case RECORD -> "Record";
            case MILESTONE -> "Milestone";
            case REVIEW -> "Review";
            case WICKET -> "Wicket";
            case SIX -> "Six";
            case FOUR -> "Four";
            case DROPPED -> "Dropped";
            case SWING -> "Turning point";
        };
    }

    /**
     * @return what came of the ball, in the words the innings page puts under the scoreboard ({@code describeOutcome}
     * in {@code replay.js}), which is what a moment's caption says once the picture has shown it
     */
    static String outcome(MatchState.Ball ball) {
        String symbol = ball.symbol();
        // The symbol starts with the runs, if there were any, and ends with the kind of extra, if it was one
        String digits = symbol.replaceAll("\\D.*", "");
        int runs = digits.isEmpty() ? 0 : Integer.parseInt(digits);
        if (ball.wicket()) {
            return (runs > 0 ? count(runs, "run") + ", then " : "") + "WICKET! " + ball.dismissed() + " "
                    + ball.dismissal();
        }
        return switch (symbol.substring(digits.length())) {
            case "wd" -> runs == 1 ? "wide" : "wide, " + count(runs, "run");
            case "nb" -> "no-ball, " + count(runs, "run");
            case "b" -> count(runs, "bye");
            case "lb" -> count(runs, "leg bye");
            default -> runs == 0 ? "no run" : runs == 4 ? "FOUR" : runs == 6 ? "SIX" : count(runs, "run");
        };
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }
}
