package org.merrihurst.subtletungsten.match;

import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.FieldControls;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchInsight;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.PitchMap;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.api.dto.toclient.ReviewState;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.ball.RollerCondition;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.MomentDirector;
import org.merrihurst.subtletungsten.engine.moment.MomentRule;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.RecordBreaks;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.BreakInPlay;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Where the latest innings of a match has got to, as the user sees it, both on the innings page when it loads and in
 * each {@link MatchState} reply after that. Build it while holding the innings' lock, so it doesn't catch the innings
 * part way through a change. It's a snapshot: it holds no reference to the mutable {@link Innings}, so it can be read
 * after the lock is released, and still describes the innings as it was.
 *
 * @param position       how far the match has been played
 * @param oversBowled    the overs finished so far, not counting one stopped part way through
 * @param summary        where the match stands, as {@link Match#situation()} puts it
 * @param requiredRunRate while a side is chasing, the runs it needs per remaining over, or {@code null} otherwise
 * @param day            the day the next over will be bowled on, or 0 if the match isn't split into days
 * @param nextBreak      the next break and how far off it is, or an empty string if the match isn't split into days
 * @param striker        who faces the next ball, or {@code null} if a new batter is needed
 * @param nextBowler     when the user's side is batting, who will bowl the next over, or who is bowling the over in
 *                       progress; otherwise {@code null}
 * @param defaultBowler  when the user's side is bowling, who bowled the last over from this end, to offer first,
 *                       unless they've bowled all their overs; otherwise {@code null}
 * @param thisOver       the balls of the over just bowled, or bowled so far, e.g. {@code [".", "4", "1", "W"]}
 * @param balls          the same balls as {@code thisOver} in detail, for the page to replay
 * @param commentary     the commentary on the latest overs, oldest first, for the page to start its feed with
 * @param batterChoices  who could go in next, in batting order; empty unless a wicket has stopped the over
 * @param wicket         the batter just out and how, e.g. {@code "AN Cook b Rabada 23"}, or {@code null} unless a
 *                       wicket has stopped the over
 * @param declareWarning what declaring now would cost the batting side, or {@code null} if it can't declare or isn't
 *                       behind
 * @param breakInPlay    the break or stoppage the over just bowled has brought about, or {@code null} if play goes
 *                       straight on
 * @param insight        the partnership, recent overs, charts and conditions
 * @param controls       what helps the user choose a bowler, or play several overs in a row
 * @param saveWarning    what to tell the user if the match isn't being saved, otherwise {@code null}. Matches are saved
 *                       after the innings' lock is released, so it's {@linkplain #withSaveWarning added} afterwards
 * @param reviews        the reviews left, any decision waiting for the user, and the latest verdict
 * @param pitch          what can be seen on the pitch
 * @param fieldControls  what the user can set the field to, or {@code null} while their side is batting
 * @param field          where the fielders stand for the next ball
 * @param setting        where the match's moments are played and what the sides wear
 * @param battingXi      the side batting, as it plays this match (in its form for it), for the page to describe its players
 * @param bowlingXi      the side bowling, likewise
 * @param replacement    the user's batter just concussed and who could replace them, or {@code null} unless play is
 *                       waiting for the user to choose
 * @param confidence     by player name, how sure of themselves the players brought into the match from the ones before
 *                       (see {@code MatchFitness.confidence}), for the page to describe them; empty outside a career
 * @param history        who has got whom out before the match, likewise
 */
public record InningsView(long matchId, String battingTeam, String bowlingTeam, int runs, int wickets, int oversBowled,
                          boolean canDeclare, String summary, String requiredRunRate, MatchType format,
                          boolean multiDay, boolean dayNight, int day,
                          String nextBreak,
                          boolean playerBatting, Batter striker, Batter nonStriker,
                          Player nextBowler, Player defaultBowler, Scorecard scorecard,
                          List<String> thisOver, List<MatchState.Ball> balls, List<Player> batterChoices, String wicket,
                          String declareWarning, BreakInPlay breakInPlay, List<CommentaryLine> commentary,
                          MatchInsight insight, PlayControls controls, Position position, String saveWarning,
                          ReviewState reviews, PitchMap pitch, FieldControls fieldControls,
                          MatchState.FieldView field, MomentScript.MomentSetting setting,
                          Team battingXi, Team bowlingXi, MatchState.Replacement replacement,
                          Map<String, Double> confidence, HeadToHead history) {

    /**
     * A batter at the crease.
     *
     * @param score      the runs they've scored so far this innings
     * @param aggression how they've been told to play
     */
    public record Batter(Player player, int score, BattingAggression aggression) {
        public String name() {
            return player.name();
        }

        /**
         * @return e.g. "Left-handed"
         */
        public String hand() {
            return player.battingAttributes().hand().description();
        }
    }

    /**
     * @param captain the computer's captain, who picks the opposition's bowler when the user's side is batting,
     *                suggests one when it's bowling, and says which ball is in use
     */
    public static InningsView of(Match match, Captain captain) {
        return of(match, captain, Occasion.plain(match));
    }

    /**
     * @param captain  as for {@link #of(Match, Captain)}
     * @param occasion where the match is played and what rides on it
     */
    public static InningsView of(Match match, Captain captain, Occasion occasion) {
        return of(match, captain, occasion, WinChances.NONE);
    }

    /**
     * {@link #of(Match, Captain, Occasion)} with the chances of the result, for the moments to show.
     */
    static InningsView of(Match match, Captain captain, Occasion occasion, WinChances chances) {
        Innings innings = match.getLatestInnings();
        Team bowlingTeam = innings.getBowlingTeam();
        boolean playerBatting = innings.getBattingTeam().equals(match.playerTeam());
        PartOver partOver = innings.getPartOver();

        // The computer's side plays as well as the match's difficulty says, and its captain takes the new ball; the
        // user's side is advised, and has its new ball taken, as at normal
        Captain bowlingCaptain = playerBatting && match.difficulty() != Difficulty.NORMAL
                ? captain.at(match.difficulty()) : captain;
        Player nextBowler = null;
        Player defaultBowler = null;
        Player suggestedBowler = null;
        List<PlayControls.BowlerOption> options = List.of();
        Scorecard scorecard = Scorecard.of(innings);
        if (playerBatting) {
            nextBowler = partOver != null ? partOver.bowler()
                    : bowlingCaptain.chooseBowler(innings, MatchStage.of(match));
        } else {
            // Offering a bowler who has bowled out would only get the user's choice refused
            Player lastFromThisEnd = innings.bowlerTwoOversAgo();
            if (lastFromThisEnd != null && !innings.hasBowledOutAllowance(lastFromThisEnd)) {
                defaultBowler = lastFromThisEnd;
            }
            List<Player> bowlers = bowlingTeam.players().stream()
                    .filter(p -> !p.equals(bowlingTeam.wicketkeeper())).toList();
            MatchStage stage = MatchStage.of(match);
            suggestedBowler = captain.chooseBowler(innings, stage);
            options = BowlerOptions.of(innings, bowlers, stage.workload(), scorecard,
                    defaultBowler != null ? defaultBowler : suggestedBowler, suggestedBowler);
        }

        List<BallResult> balls = partOver != null ? partOver.balls()
                : innings.getOvers().isEmpty() ? List.of() : innings.getOvers().getLast().ballResults();
        List<String> thisOver = balls.stream().map(InningsView::symbol).toList();

        List<Player> batterChoices = List.of();
        String wicket = null;
        // A batter given out leaves nobody to choose until any review is decided
        MatchState.Replacement replacement = null;
        if (partOver != null && partOver.needsBatter() && !partOver.awaitingReview()) {
            batterChoices = innings.yetToBat();
            BallResult out = partOver.balls().getLast();
            Player gone = out.retired() != null ? out.batter() : out.dismissed();
            String how = out.retired() != null ? Scorecard.retiredHurt(out.retired())
                    : Scorecard.dismissal(out, partOver.bowler(), innings.getBowlingTeam());
            wicket = gone.name() + " " + how + " " + runsScored(innings, gone);
            List<Player> bench = playerBatting && partOver.awaitingReplacement() != null
                    ? innings.bench(match.reservesLeft(innings.getBattingTeam()), partOver) : List.of();
            // With one reserve, or none, there's nobody to choose: the engine brings on the one there is
            if (bench.size() > 1) {
                replacement = new MatchState.Replacement(gone.name(), bench.stream().map(InningsView::candidate)
                        .toList());
            }
        }

        Player overBowler = partOver != null ? partOver.bowler()
                : innings.getOvers().isEmpty() ? null : innings.getOvers().getLast().bowler();

        // A break can only come at the end of an over. One that fell between innings was shown before this one began
        BreakInPlay breakInPlay = partOver == null && !innings.getOvers().isEmpty() ? match.currentBreak() : null;

        List<CommentaryLine> commentary = Commentator.commentary(match);

        // The wind blows the other way across the picture from the other end, so it goes with the over
        MatchState.WindArrow wind = FieldViews.wind(match.weatherNow().wind(),
                End.of(innings.getOvers().size()).opposite());

        return new InningsView(match.id(), innings.getBattingTeam().name(), bowlingTeam.name(), innings.getRuns(),
                innings.getWickets(), innings.getOvers().size(), innings.canDeclare(), match.situation(),
                match.requiredRunRate(), match.type(), match.type().isMultiDay(), match.dayNight(), match.day(),
                match.nextBreakSummary(),
                playerBatting, batter(innings, innings.nextStriker()),
                batter(innings, innings.nextNonStriker()), nextBowler, defaultBowler, scorecard,
                thisOver,
                Commentator.annotate(replayBalls(match, occasion, chances), commentary),
                batterChoices, wicket,
                innings.canDeclare() ? declareWarning(match) : null, breakInPlay, Commentator.recent(commentary),
                MatchInsights.of(match, bowlingCaptain),
                new PlayControls(options, suggestedBowler == null ? null : suggestedBowler.name(),
                        Milestones.reached(innings),
                        PlayAlerts.bowlingChange(innings, playerBatting ? nextBowler : suggestedBowler),
                        PlayAlerts.expensiveOver(innings), playerBatting ? null : newBall(innings, bowlingCaptain),
                        playerBatting ? roller(match, captain) : null),
                position(match), null, Reviews.of(innings, balls, overBowler),
                PitchMaps.of(match), playerBatting ? null : FieldOptions.of(innings, wind),
                nextField(innings, wind, playerBatting,
                        Stream.of(partOver == null ? null : partOver.bowler(), nextBowler, defaultBowler,
                                suggestedBowler, overBowler).filter(Objects::nonNull).findFirst().orElse(null)),
                occasion.setting(match), innings.getBattingTeam(), bowlingTeam, replacement,
                match.fitness().confidence(), match.fitness().history());
    }

    /**
     * @param captain the captain of the user's side, which is bowling
     * @return the new ball the user's side may take before the next over, if one is due and it makes its own calls,
     * with the computer's captain's advice; otherwise {@code null}. A side whose innings was saved before it made its
     * own calls leaves them to the engine's rule, as it always did
     */
    static PlayControls.NewBall newBall(Innings innings, Captain captain) {
        if (innings.getNewBallCalls() == null || innings.getPartOver() != null
                || innings.getStatus() == InningsStatus.COMPLETE || !innings.getMatchType().isMultiDay()) {
            return null;
        }
        NewBallRule.BallInUse ball = captain.takeNewBall(innings);
        if (ball.age() < MatchType.OVERS_PER_TEST_BALL) {
            return null;
        }
        boolean advised = NewBallRule.advises(innings, ball);
        String advice = advised ? "Your captain would take it now."
                : NewBallRule.waitsForLights(innings) ? "Your captain would wait for the lights to come on."
                : "Your captain would keep the old one while it's working.";
        return new PlayControls.NewBall(ball.age(), advice, advised);
    }

    /**
     * @param captain the computer's captain, who advises the user's side, which is batting
     * @return the rollers the user's side may use before the next over, or {@code null} if it can't use one then
     */
    static PlayControls.RollerOffer roller(Match match, Captain captain) {
        if (!match.isRollerOnOffer()) {
            return null;
        }
        Roller advised = captain.chooseRoller(match);
        Roller chosen = match.getLatestInnings().getRollerForNextOver().orElse(advised);
        PitchSurface seen = match.surface().visible();
        return new PlayControls.RollerOffer(Stream.of(Roller.values())
                .map(roller -> new PlayControls.RollerOption(roller, roller.label(),
                        RollerCondition.expected(roller, seen, match.progress()), roller == chosen))
                .toList(), advised == Roller.NONE ? "Your captain would leave the pitch as it is."
                : "Your captain would use the " + advised.label().toLowerCase(Locale.ROOT) + ".");
    }

    private static MatchState.Candidate candidate(Player player) {
        return new MatchState.Candidate(player.name(), player.battingAttributes().hand().description());
    }

    /**
     * @return this view with the over's balls replaced, e.g. by the same balls without the scripts the page won't play
     */
    InningsView withBalls(List<MatchState.Ball> replaced) {
        return new InningsView(matchId, battingTeam, bowlingTeam, runs, wickets, oversBowled, canDeclare, summary,
                requiredRunRate, format, multiDay, dayNight, day, nextBreak, playerBatting, striker, nonStriker, nextBowler,
                defaultBowler, scorecard, thisOver, replaced, batterChoices, wicket, declareWarning, breakInPlay,
                commentary, insight, controls, position, saveWarning, reviews, pitch, fieldControls, field, setting,
                battingXi, bowlingXi, replacement, confidence, history);
    }

    InningsView withSaveWarning(String warning) {
        return new InningsView(matchId, battingTeam, bowlingTeam, runs, wickets, oversBowled, canDeclare, summary,
                requiredRunRate, format, multiDay, dayNight, day, nextBreak, playerBatting, striker, nonStriker, nextBowler,
                defaultBowler, scorecard, thisOver, balls, batterChoices, wicket, declareWarning, breakInPlay, commentary,
                insight, controls, position, warning, reviews, pitch, fieldControls, field, setting,
                battingXi, bowlingXi, replacement, confidence, history);
    }

    /**
     * @param wind   the wind it will be bowled in, or {@code null} in a calm
     * @param bowler who is bowling or expected to, or {@code null} if nobody can be said to
     * @return the field as it stands for the next ball, or {@code null} without a bowler to set it for
     */
    private static MatchState.FieldView nextField(Innings innings, MatchState.WindArrow wind, boolean playerBatting,
                                                  Player bowler) {
        if (bowler == null) {
            return null;
        }
        // The computer's captain only chooses once the over starts, but the user's side's field can be told now
        FieldSetting setting = playerBatting
                ? FieldViews.setting(innings, innings.ballsBowled(innings.getPartOver()), innings.getOvers().size(),
                bowler)
                : FieldViews.next(innings, bowler);
        return view(innings, setting, bowler).withWind(wind);
    }

    static MatchState.FieldView view(Innings innings, FieldSetting setting, Player bowler) {
        Player striker = innings.nextStriker();
        return FieldViews.view(setting, FieldPlacement.of(setting.field(), innings.getFieldingTeam(), bowler),
                striker == null ? BattingHand.RIGHT : striker.battingAttributes().hand(),
                FieldViews.reading(innings, setting, bowler, striker));
    }

    /**
     * @return how far the match has been played. Call it while holding the latest innings' lock
     */
    static Position position(Match match) {
        Innings innings = match.getLatestInnings();
        int balls = innings.getOvers().stream().mapToInt(o -> o.ballResults().size()).sum();
        if (innings.getPartOver() != null) {
            balls += innings.getPartOver().balls().size();
        }
        return new Position(match.inningses().size(), balls);
    }

    /**
     * Describes each delivery of the over just bowled, or bowled so far, along with how things stood after it. Call it
     * while holding the innings' lock.
     *
     * @param match the match, whose latest innings it describes. The match's id and how many inningses it has had
     *              help decide where each ball goes, and how the match stands says how much each ball matters
     * @return the over's balls from its first, or an empty list if nothing has been bowled. Every moment that some
     * setting would show and that can be scripted has its script, for {@link MomentScripts#wanted} to cut down to what
     * the page asking will play
     */
    static List<MatchState.Ball> replayBalls(Match match) {
        return replayBalls(match, Occasion.plain(match));
    }

    /**
     * {@link #replayBalls(Match)} for a match that is an occasion.
     *
     * @param occasion its ground, whose rope the scripts are made for, and its stakes, which lift every moment
     */
    static List<MatchState.Ball> replayBalls(Match match, Occasion occasion) {
        return replayBalls(match, occasion, WinChances.NONE);
    }

    static List<MatchState.Ball> replayBalls(Match match, Occasion occasion, WinChances chances) {
        Innings innings = match.getLatestInnings();
        // Only the latest over is shown, so only its balls are asked whether they swung the match
        int last = innings.getOvers().size() - (innings.getPartOver() == null ? 1 : 0);
        MomentRule.Swings swings = chances.swings(match, match.inningses().size() - 1);
        List<List<Optional<Moment>>> moments = MomentRule.of(match, innings, occasion.stakes(),
                occasion.records(), (over, ball) -> over == last && swings.swung(over, ball));
        return moments.isEmpty() ? List.of()
                : overBalls(match, match.inningses().size(), moments.size() - 1, moments.getLast(), occasion, chances);
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param occasion the match's, whose stakes lift every moment
     * @return the moment each ball of the innings is, if it's one, as {@link MomentRule#of(Match, Innings, Stakes)}
     * lists them. Everything that shows a moment asks here, so a ball weighs the same wherever it's shown
     */
    static List<List<Optional<Moment>>> moments(Match match, Innings innings, Occasion occasion, WinChances chances) {
        return MomentRule.of(match, innings, occasion.stakes(), occasion.records(),
                chances.swings(match, match.inningses().indexOf(innings)));
    }

    /**
     * Describes each delivery of one over of any innings of the match, as {@link #replayBalls} does for the latest, so
     * a ball shown again later (the highlights) is the ball that was shown as it was bowled. Call it while holding the
     * innings' lock.
     *
     * @param inningsNumber which innings of the match, counting from 1
     * @param overIndex     which of its overs, counting from 0. The over in progress comes after the finished ones
     * @param moments       the moment each of the over's deliveries is, from {@link #moments}
     * @param occasion      the match's, whose rope the scripts are made for
     */
    static List<MatchState.Ball> overBalls(Match match, int inningsNumber, int overIndex,
                                           List<Optional<Moment>> moments, Occasion occasion, WinChances chances) {
        long matchId = match.id();
        Innings innings = match.inningses().get(inningsNumber - 1);
        List<Over> overs = innings.getOvers();
        // Only the over in progress comes after the finished ones
        PartOver partOver = overIndex == overs.size() ? innings.getPartOver() : null;
        Over last = partOver == null ? overs.get(overIndex) : null;
        List<Over> earlier = overs.subList(0, overIndex);
        List<BallResult> balls = partOver == null ? last.ballResults() : partOver.balls();
        Player bowler = partOver == null ? last.bowler() : partOver.bowler();

        Boundary boundary = occasion.boundary();
        int overNumber = earlier.size() + 1;
        End towards = End.of(earlier.size()).opposite();
        MatchState.WindArrow wind = FieldViews.wind(match.windFor(inningsNumber - 1, overIndex), towards);
        Player keeper = innings.getBowlingTeam().wicketkeeper();
        Tally tally = new Tally(innings);
        earlier.forEach(o -> o.ballResults().forEach(tally::add));
        List<MatchState.Ball> replay = new ArrayList<>();
        int bowledBefore = earlier.stream().mapToInt(o -> o.ballResults().size()).sum();
        int legalBalls = 0;
        Scorelines scorelines = Scorelines.of(match, inningsNumber);
        List<List<String>> records = occasion.reaches().isEmpty() ? List.of()
                : RecordBreaks.of(match, innings, occasion.reaches()).get(overIndex);
        for (int i = 0; i < balls.size(); i++) {
            BallResult ball = balls.get(i);
            int number = legalBalls + 1;
            if (ball.isLegal()) {
                legalBalls++;
            }
            int runsBefore = tally.runs;
            int wicketsBefore = tally.wickets;
            int ballsBefore = tally.legalBalls;
            tally.add(ball);
            Ends after;
            if (i + 1 < balls.size()) {
                // Whoever was there for the next delivery, which takes in any new batter
                after = new Ends(balls.get(i + 1).batter(), balls.get(i + 1).nonStriker());
            } else if (partOver != null) {
                after = new Ends(partOver.striker(), partOver.nonStriker());
            } else {
                after = endsAfterLastBall(last);
            }
            FieldSetting setting = FieldViews.setting(innings, bowledBefore + i, earlier.size(), bowler);
            FieldPlacement placement = FieldPlacement.of(setting.field(), innings.fieldingSide(earlier.size()),
                    bowler);
            Player dismissed = ball.dismissed();
            // The same numbers the shot is made up from, so the script and the ground picture show the same ball
            int delivery = i + 1;
            MatchState.Ball described = new MatchState.Ball(overNumber, number, bowler.name(),
                    ball.batter().name(), symbol(ball),
                    ball.wicket(), dismissed == null ? null : dismissed.name(),
                    dismissed == null ? null : Scorecard.dismissal(ball, bowler, innings.getBowlingTeam()),
                    dismissed == null || ball.fielder() == null ? null : ball.fielder().name(),
                    tally.runs, tally.wickets, Scorecard.formatOvers(tally.legalBalls, innings.getMatchType().ballsPerOver()),
                    tally.atCrease(innings, after.striker()), tally.atCrease(innings, after.nonStriker()),
                    ShotDirection.of(matchId, inningsNumber, overNumber, delivery, ball, bowler,
                            keeper, ball.trajectory(), placement));
            int position = bowledBefore + i;
            replay.add(described.withLanding(landing(towards, ball.trajectory(), bowler))
                    .withMoment(moments.get(i).map(m -> moment(m, ball.awaitingReview(),
                            () -> new MomentBall(ball, bowler, keeper,
                            placement, towards, boundary, matchId, inningsNumber, overNumber, delivery)
                            .withCategory(match.category()))
                            .withScoreline(scorelines.either(runsBefore, wicketsBefore, ballsBefore,
                                    tally.runs, tally.wickets, tally.legalBalls)))
                            .map(told -> ball.awaitingReview() || !MomentThreshold.anyLets(told.weight()) ? told
                                    : told.withChance(chances.moved(match, inningsNumber - 1, position)))
                            .orElse(null))
                    .withField(FieldViews.view(setting, placement,
                            ball.batter().battingAttributes().hand()).withWind(wind))
                    // A wicket that may yet be taken back on review would give the verdict away
                    .withRecords(records.isEmpty() || ball.awaitingReview() ? null : records.get(i)));
        }
        return List.copyOf(replay);
    }

    /**
     * @param held whether play is waiting on the ball's appeal. Its script waits too, until the appeal is settled: a
     *             batter given out may yet be reprieved on review, and the picture never shows a dismissal that
     *             didn't stand without the review that took it back
     * @param ball the ball to script, only built if the moment is worth scripting
     * @return the moment as the page is told it, with its script if it has one. A moment no setting would show, such
     * as a four with the match not on the line, has none: a script is the biggest thing in a reply
     */
    private static MatchState.Moment moment(Moment moment, boolean held, Supplier<MomentBall> ball) {
        MatchState.Moment described = new MatchState.Moment(moment.kind().name(), moment.weight());
        return !held && MomentThreshold.anyLets(moment.weight())
                ? described.withScript(MomentDirector.script(ball.get().withMoment(moment)).orElse(null))
                : described;
    }

    private static MatchState.Landing landing(End towards, Trajectory trajectory, Player bowler) {
        return trajectory == null ? null : new MatchState.Landing(towards, trajectory.landed().fromStumpsM(),
                trajectory.landed().lineCm(), trajectory.bounce(),
                lengthInWords(Length.of(trajectory.landed(), bowler.bowlingAttributes().speedInMph())),
                trajectory.variation().kind() == Variation.Kind.STOCK ? null
                        : trajectory.variation().kind().description());
    }

    /**
     * @return the length as the pitch map's caption says it, which {@code LENGTH_ORDER} in {@code pitchMap.js} lists in
     * the same words
     */
    static String lengthInWords(Length length) {
        return switch (length) {
            case FULL_TOSS -> "full toss";
            case YORKER -> "yorker";
            case FULL -> "full";
            case GOOD -> "good length";
            case BACK_OF_LENGTH -> "back of a length";
            case SHORT -> "short";
        };
    }

    private record Ends(Player striker, Player nonStriker) {
    }

    /**
     * A finished over only records where the batters were once they had changed ends for the next one, so where they
     * were straight after its last ball has to be worked out from the ball itself.
     */
    private static Ends endsAfterLastBall(Over over) {
        BallResult ball = over.ballResults().getLast();
        boolean crossed = ball.runsRun() % 2 != 0;
        Player striker = crossed ? ball.nonStriker() : ball.batter();
        Player nonStriker = crossed ? ball.batter() : ball.nonStriker();
        Player out = ball.dismissed();
        if (out == null) {
            return new Ends(striker, nonStriker);
        }
        boolean strikerOut = out.equals(striker);
        Player survivor = strikerOut ? nonStriker : striker;
        // Anyone else there for the next over came in for the batter out. If the side is all out, nobody did
        Player newcomer = Stream.of(over.nextOverStriker(), over.nextOverNonStriker())
                .filter(p -> p != null && !p.equals(survivor))
                .findFirst().orElse(null);
        return strikerOut ? new Ends(newcomer, survivor) : new Ends(survivor, newcomer);
    }

    /**
     * Running totals for the innings as its balls are gone through in order.
     */
    private static final class Tally {
        private int runs;
        private int wickets;
        private int legalBalls;
        private final Map<Player, Integer> scores = new HashMap<>();
        private final Map<Player, Integer> faced = new HashMap<>();

        Tally(Innings innings) {
            runs = innings.getOpeningPenalties();
        }

        void add(BallResult ball) {
            runs += ball.runs();
            if (ball.wicket()) {
                wickets++;
            }
            if (ball.isLegal()) {
                legalBalls++;
            }
            scores.merge(ball.batter(), ball.batterRuns(), Integer::sum);
            if (ball.faced()) {
                faced.merge(ball.batter(), 1, Integer::sum);
            }
        }

        MatchState.AtCrease atCrease(Innings innings, Player player) {
            return player == null ? null : new MatchState.AtCrease(player.name(),
                    player.battingAttributes().hand().description(), scores.getOrDefault(player, 0),
                    faced.getOrDefault(player, 0), innings.getAggression(player));
        }
    }

    private static Batter batter(Innings innings, Player player) {
        return player == null ? null : new Batter(player, runsScored(innings, player), innings.getAggression(player));
    }

    /**
     * @return the runs the batter has scored so far this innings, counting an over stopped part way through, but not
     * extras
     */
    static int runsScored(Innings innings, Player batter) {
        List<BallResult> balls = new ArrayList<>();
        innings.getOvers().forEach(o -> balls.addAll(o.ballResults()));
        if (innings.getPartOver() != null) {
            balls.addAll(innings.getPartOver().balls());
        }
        return balls.stream().filter(b -> b.batter().equals(batter)).mapToInt(BallResult::batterRuns).sum();
    }

    /**
     * Warns the batting side if declaring now would leave it behind: in its second innings that loses the match by an
     * innings straight away; in its first, it hands the other side a lead, which may be big enough to make it follow on.
     *
     * @return the warning, or {@code null} if the batting side is level or ahead
     */
    static String declareWarning(Match match) {
        Innings innings = match.getLatestInnings();
        Team batting = innings.getBattingTeam();
        Team other = batting.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        int behind = match.runsFor(other) - match.runsFor(batting);
        if (behind <= 0) {
            return null;
        }
        String runs = behind + (behind == 1 ? " run" : " runs");
        boolean secondInnings = match.inningses().stream().filter(i -> i.getBattingTeam().equals(batting)).count() > 1;
        if (secondInnings) {
            return "You're " + runs + " behind. Declaring now loses the match: " + other.name()
                    + " win by an innings and " + runs + ".";
        }
        int followOnLead = match.type().getFollowOnLead();
        if (followOnLead > 0 && behind >= followOnLead) {
            return "You're " + runs + " behind on first innings. If you declare now, " + other.name()
                    + " can make you follow on.";
        }
        return "You're " + runs + " behind on first innings. If you declare now, " + other.name()
                + " will start their second innings " + runs + " ahead.";
    }

    /**
     * @return e.g. {@code .} for a dot ball, {@code 4}, {@code W}, or for an extra the runs and its kind, e.g.
     * {@code 1wd} or {@code 5nb}, or {@code 5p} for penalty runs, as the runs alone would hide that the ball was bowled
     * again or not off the bat
     */
    static String symbol(BallResult ball) {
        if (ball.wicket()) {
            // Runs completed before a run out still count, so they're shown too, e.g. 1W
            return ball.runs() == 0 ? "W" : ball.runs() + "W";
        }
        if (ball.extra() != null) {
            return ball.runs() + ball.extra().symbol();
        }
        if (ball.penaltyRuns() > 0) {
            return ball.runs() + "p";
        }
        return ball.runs() == 0 ? "." : Integer.toString(ball.runs());
    }

    /**
     * @return the reply describing this view to the page
     */
    public MatchState toMatchState() {
        MatchState.Builder state = MatchState.builder()
                .matchId(matchId)
                .runs(runs)
                .wickets(wickets)
                .overs(oversBowled)
                .scorecard(scorecard)
                .summary(summary)
                .requiredRunRate(requiredRunRate)
                .thisOver(thisOver)
                .balls(balls)
                .insight(insight)
                .canDeclare(canDeclare)
                .declareWarning(declareWarning)
                .day(day)
                .nextBreak(nextBreak)
                .controls(controls)
                .position(position)
                .saveWarning(saveWarning)
                .reviews(reviews)
                .pitch(pitch)
                .fieldControls(fieldControls)
                .field(field)
                .setting(setting)
                .replacement(replacement);
        if (striker != null) {
            state.striker(striker.name())
                    .strikerHand(striker.hand())
                    .strikerScore(striker.score())
                    .strikerAggression(striker.aggression());
        }
        if (nonStriker != null) {
            state.nonStriker(nonStriker.name())
                    .nonStrikerHand(nonStriker.hand())
                    .nonStrikerScore(nonStriker.score())
                    .nonStrikerAggression(nonStriker.aggression());
        }
        if (nextBowler != null) {
            state.nextBowler(nextBowler.name()).nextBowlerType(nextBowler.bowlingAttributes().bowlingType())
                    .nextBowlerAbility(nextBowler.bowlingAttributes().overallRating());
        }
        if (defaultBowler != null) {
            state.defaultBowler(defaultBowler.name());
        }
        if (wicket != null) {
            state.needsBatter(true)
                    .batterChoices(batterChoices.stream().map(InningsView::candidate).toList())
                    .wicket(wicket);
        }
        if (breakInPlay != null) {
            state.intervalTitle(breakInPlay.title()).breakDetail(breakInPlay.detail())
                    .resumeLabel(breakInPlay.resumeLabel());
        }
        return state.build();
    }
}
