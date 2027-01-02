package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.OverOutcome;
import org.merrihurst.subtletungsten.engine.OverRate;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.league.cricket.Injuries;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What the user can do in their matches once they're under way, from the HTML pages and over STOMP: play the innings
 * in progress, and see where it has got to. Setting a match up (creating it, the toss and starting each innings) is
 * {@link MatchSetup}'s. Each client only ever sees its own matches; the controllers take the client id from the
 * browser's cookie, never from the request.
 * <p>
 * An {@link Innings} is mutable, so everything that reads or changes one holds its lock, taken by {@link #locked} and
 * nowhere else. That way two requests can't bowl in the same innings at once, and a reply describes the innings as its
 * request left it. {@link MatchSetup} takes it too, when it starts an innings. The locks are always taken in that
 * order: the match's, then the innings'. Nothing that holds an innings' lock updates a match.
 * <p>
 * Every change to a match is saved once those locks have been released, by one of {@link MatchSaver}'s workers rather
 * than the request's thread, as writing is slow. Saving takes the match's save lock and then, while encoding it, the
 * latest innings' lock. So nothing that holds either of the other locks saves, in case the write runs at once.
 */
@Service
public class MatchService {

    private static final Logger logger = LoggerFactory.getLogger(MatchService.class);

    private final MatchRepository matchRepository;
    private final InningsCalculator inningsCalculator;
    private final Captain captain;
    private final MatchSaver matchSaver;
    private final Occasions occasions;
    private final WinChances chances;

    /**
     * The occasion of the match a request is about, for whatever describes the innings while answering it. It's looked
     * up before the innings' lock is taken, as that may take a career's, and bound for the length of the request
     * rather than handed down through everything that can end in a reply.
     */
    private static final ScopedValue<Occasion> OCCASION = ScopedValue.newInstance();

    /**
     * A service whose matches are all played for themselves at a plain ground.
     *
     * @param captain the computer's captain, who decides for the opposition
     */
    public MatchService(MatchRepository matchRepository, InningsCalculator inningsCalculator, Captain captain,
                        MatchSaver matchSaver) {
        this(matchRepository, inningsCalculator, captain, matchSaver, Occasions.NONE, WinChances.NONE);
    }

    /**
     * A service that says nothing of the chances of the result.
     */
    public MatchService(MatchRepository matchRepository, InningsCalculator inningsCalculator, Captain captain,
                        MatchSaver matchSaver, Occasions occasions) {
        this(matchRepository, inningsCalculator, captain, matchSaver, occasions, WinChances.NONE);
    }

    /**
     * @param captain   the computer's captain, who decides for the opposition
     * @param occasions says where each match is played and what rides on it
     */
    @Autowired
    public MatchService(MatchRepository matchRepository, InningsCalculator inningsCalculator, Captain captain,
                        MatchSaver matchSaver, Occasions occasions, WinChances chances) {
        this.chances = chances;
        this.matchRepository = matchRepository;
        this.inningsCalculator = inningsCalculator;
        this.captain = captain;
        this.matchSaver = matchSaver;
        this.occasions = occasions;
    }

    /**
     * A request from a page that can't be carried out. The controller turns it into an HTTP error.
     */
    public static final class RequestRefused extends RuntimeException {
        public enum Reason {
            NOT_FOUND, BAD_REQUEST, CONFLICT
        }

        private final Reason reason;

        RequestRefused(Reason reason, String message) {
            super(message);
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }

    static final String PLAYED_ELSEWHERE =
            "Another tab is playing this match, so nothing was done. This is where it has got to";

    /**
     * The answer to a request about the innings in progress.
     */
    public sealed interface Reply {
        /**
         * The request can't be carried out, e.g. because there's no such match, it's for the other side, or the
         * innings won't allow it, such as a bowler bowling two overs running. The innings is left as it was.
         */
        record Refused(String reason) implements Reply {
        }

        /**
         * The innings is over, whether it ended just now or already had.
         *
         * @param balls the last over, for the page to replay, if this request ended the innings by bowling; otherwise
         *              empty, as nothing has been bowled that the page could be waiting for
         */
        record InningsComplete(long matchId, List<MatchState.Ball> balls) implements Reply {
        }

        /**
         * The page that asked is showing an innings that has since finished, e.g. because another tab played it out.
         */
        record MovedOn(long matchId) implements Reply {
        }

        /**
         * Where the innings has got to.
         */
        record InPlay(InningsView view) implements Reply {
        }
    }

    public List<Match> matches(UUID clientId) {
        return matchRepository.getMatches(clientId);
    }

    /**
     * @param clientId the browser whose match it is
     * @param matchId  a match, or one of its super overs
     * @return the match with its super overs, if it has had any
     * @throws RequestRefused if this client has no such match
     */
    public SuperOvers superOvers(UUID clientId, long matchId) {
        Match match = match(clientId, matchId);
        Match settled = match.isSuperOver() ? match(clientId, match.superOver().matchId()) : match;
        return SuperOvers.of(settled, matches(clientId));
    }

    /**
     * For showing the innings page, so if there's an innings to show, a failed save of the match is retried.
     *
     * @return where the latest innings of the match has got to, or {@code null} if no innings is in progress
     * @throws RequestRefused if this client has no such match
     */
    public InningsView inningsInPlay(UUID clientId, long matchId) {
        Match match = match(clientId, matchId);
        Innings latest = match.getLatestInnings();
        // Before the innings' lock, as it may take the career's
        Occasion occasion = latest == null ? Occasion.plain(match) : occasions.of(clientId, match);
        InningsView view = latest == null ? null : locked(latest,
                () -> latest.getStatus() == InningsStatus.COMPLETE ? null : InningsView.of(match, captain, occasion, chances));
        if (view == null) {
            return null;
        }
        retryFailedSave(clientId, matchId);
        return view.withSaveWarning(saveWarning(clientId, matchId));
    }

    /**
     * @return what to tell the user if the match isn't being saved, otherwise {@code null}
     */
    public String saveWarning(UUID clientId, long matchId) {
        return matchSaver.warning(clientId, matchId);
    }

    /**
     * @throws RequestRefused if this client has no such match
     */
    public Match match(UUID clientId, long matchId) {
        Match match = matchRepository.getMatch(clientId, matchId);
        if (match == null) {
            throw new RequestRefused(RequestRefused.Reason.NOT_FOUND, "No match " + matchId + " for this browser");
        }
        return match;
    }

    /**
     * @return where the latest innings of the match has got to. Never call it while holding the match's lock
     */
    InningsView view(Match match) {
        return locked(match.getLatestInnings(), () -> InningsView.of(match, captain, Occasion.plain(match), chances));
    }

    /**
     * Carries out the user's request in the latest innings of their match.
     *
     * @param clientId {@code null} if the browser sent none, so has no matches
     * @param matchId  {@code null} if the page sent none
     * @param position what the page is showing. A request to play on is refused unless it matches, as the user has
     *                 chosen without seeing where the match has got to. Asking for the state needs none, or
     *                 {@code null} if it doesn't matter
     */
    public Reply handle(UUID clientId, Long matchId, Position position, MatchCommand command) {
        return handle(clientId, matchId, position, command, MomentThreshold.DEFAULT);
    }

    /**
     * Carries out the user's request, as {@link #handle(UUID, Long, Position, MatchCommand)} does, for a page that has
     * said which moments it plays.
     *
     * @param moments the user's setting. The reply's balls carry a script only for the moments it lets through, and
     *                only on balls bowled since {@code position}, as the page has shown the others
     */
    public Reply handle(UUID clientId, Long matchId, Position position, MatchCommand command,
                        MomentThreshold moments) {
        Objects.requireNonNull(moments, "moments");
        Objects.requireNonNull(command, "command");
        // Before any lock is taken, as it may take the career's, which comes before a match's
        return ScopedValue.where(OCCASION, occasion(clientId, matchId)).call(() -> switch (command) {
            case MatchCommand.State _ -> withSaveWarning(clientId, inInnings(clientId, matchId, position,
                    (match, innings) -> scriptsWanted(match, position, moments,
                            innings.getStatus() == InningsStatus.COMPLETE ? alreadyComplete(match) : inPlay(match))));
            case MatchCommand.PlayOn playOn -> play(clientId, matchId, position, (match, innings) -> {
                boolean awaitingReview = awaitingReview(innings);
                Reply reply = playOn(match, innings, playOn);
                boolean settled = awaitingReview && !awaitingReview(innings);
                // A request to play on is only carried out from a page that is up to date, so its position is known
                // and its last ball is the appeal's
                return scriptsWanted(match, settled ? beforeLastBall(position) : position, moments, reply);
            });
        });
    }

    /**
     * Makes the new-ball call the computer's captain advises for the user's side, if it's bowling and makes its own
     * calls, as it does while the rest of the match is played out for it. The innings keeps the call, so the ball is
     * the one the user's side bowled with whenever the innings is read again.
     */
    private void takeNewBallForTheUser(Match match, Innings innings) {
        if (innings.getNewBallCalls() != null && !isPlayerBatting(match, innings) && !innings.getOvers().isEmpty()
                && NewBallRule.advises(innings, captainOf(match, innings.getBowlingTeam()).takeNewBall(innings))) {
            innings.takeNewBall();
        }
    }

    /**
     * Never call it while holding a match's lock or an innings'.
     *
     * @return the occasion of the client's match, which is a plain one if there's no such match
     */
    private Occasion occasion(UUID clientId, Long matchId) {
        Match match = clientId == null || matchId == null ? null : matchRepository.getMatch(clientId, matchId);
        return match == null ? Occasion.PLAIN : occasions.of(clientId, match);
    }

    /**
     * @return the occasion of the match the request being answered is about, or a plain one outside a request
     */
    private static Occasion occasion() {
        return OCCASION.orElse(Occasion.PLAIN);
    }

    private static boolean awaitingReview(Innings innings) {
        PartOver partOver = innings.getPartOver();
        return partOver != null && partOver.awaitingReview();
    }

    /**
     * A page showing an appeal that play is waiting on has shown its ball only as the umpire gave it, and without its
     * moment, which is {@linkplain InningsView#overBalls held back} until the decision is settled. Once it is, by a
     * review or by letting the decision stand, the ball is one the page hasn't shown: it may have become a review,
     * with a verdict the page has yet to play.
     *
     * @param shown what a page waiting on an appeal was showing, the appeal's ball being its last
     * @return what it counts as having shown, now that the appeal is settled
     */
    private static Position beforeLastBall(Position shown) {
        return new Position(shown.innings(), shown.ball() - 1);
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param shown what the page was showing when it asked, or {@code null} if it didn't say, in which case it's
     *              taken to have shown nothing
     * @return the reply, without the scripts of moments the page won't play
     */
    private static Reply scriptsWanted(Match match, Position shown, MomentThreshold moments, Reply reply) {
        return switch (reply) {
            case Reply.InPlay(InningsView view) ->
                    new Reply.InPlay(view.withBalls(scriptsWanted(match, shown, moments, view.balls())));
            case Reply.InningsComplete(long matchId, List<MatchState.Ball> balls) ->
                    new Reply.InningsComplete(matchId, scriptsWanted(match, shown, moments, balls));
            case Reply.Refused _, Reply.MovedOn _ -> reply;
        };
    }

    private static List<MatchState.Ball> scriptsWanted(Match match, Position shown, MomentThreshold moments,
                                                       List<MatchState.Ball> balls) {
        // The balls are the latest over's, so those bowled since the page's position are its last ones
        int bowledSince = shown == null ? balls.size() : InningsView.position(match).ball() - shown.ball();
        // A page further behind than this over has shown none of it, and one that claims to be ahead is sent nothing
        return MomentScripts.wanted(balls, Math.clamp(balls.size() - bowledSince, 0, balls.size()), moments);
    }

    /**
     * Call it while holding the innings' lock.
     */
    private Reply playOn(Match match, Innings innings, MatchCommand.PlayOn command) {
        return switch (command) {
            case MatchCommand.Bowl(String bowlerName) -> bowl(match, innings, bowlerName);
            case MatchCommand.NextOver _ -> nextOver(match, innings);
            case MatchCommand.NextBatter(String batterName, BattingAggression aggression) ->
                    nextBatter(match, innings, batterName, aggression);
            case MatchCommand.Review(Boolean review) -> review(match, innings, review);
            case MatchCommand.Replace(String playerName) -> replace(match, innings, playerName);
            case MatchCommand.CaptainDecides _ ->
                    bowled(match, innings, () -> calculator(match).captainDecides(innings, captains(match, innings),
                            captain, match.pitch(), Workload.of(match), match.weatherNow()));
            case MatchCommand.SetAggression(String batterName, BattingAggression aggression) ->
                    setAggression(match, innings, batterName, aggression);
            case MatchCommand.Declare _ -> declare(match, innings);
            case MatchCommand.TakeNewBall _ -> takeNewBall(match, innings);
            case MatchCommand.UseRoller(Roller roller) -> useRoller(match, innings, roller);
            case MatchCommand.OnTheField field -> onTheField(match, innings, field);
        };
    }

    private Reply bowl(Match match, Innings innings, String bowlerName) {
        if (isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side is batting! The bowlers are chosen for you");
        }
        if (bowlerName == null) {
            return new Reply.Refused("Please choose a bowler");
        }
        Player bowler = inXi(innings.getBowlingTeam(), bowlerName);
        if (bowler == null) {
            return new Reply.Refused(bowlerName + " isn't in the " + innings.getBowlingTeam().name()
                    + " XI! Please choose someone else");
        }
        if (innings.isTooHurtToBowl(bowler)) {
            return new Reply.Refused(bowlerName + " is injured and can't bowl again in this match");
        }
        if (innings.isBarred(bowler)) {
            return new Reply.Refused(bowlerName + " bowled an earlier super over, so can't bowl this one");
        }
        // The approach depends only on the innings, so if the over is refused, the next one gets the same
        computerCaptain(match, innings.getBattingTeam())
                .instructBatters(innings, match.leadOf(innings.getBattingTeam()));
        return bowled(match, innings, () -> calculator(match).calculateNextOver(innings, bowler, captains(match, innings),
                match.pitch(), Workload.of(match), match.weatherNow()));
    }

    private Reply nextOver(Match match, Innings innings) {
        if (!isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side is bowling! Please choose a bowler");
        }
        // The user may play on without choosing a roller, which leaves it to their captain
        captainOf(match, innings.getBattingTeam()).rollIfDue(match);
        MatchStage stage = MatchStage.of(match);
        Player bowler = computerCaptain(match, innings.getBowlingTeam()).chooseBowler(innings, stage);
        return bowled(match, innings, () -> calculator(match).calculateNextOver(innings, bowler, captains(match, innings),
                match.pitch(), stage.workload(), match.weatherNow()));
    }

    private Reply nextBatter(Match match, Innings innings, String batterName, BattingAggression aggression) {
        if (!isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't batting");
        }
        if (batterName == null) {
            return new Reply.Refused("Please choose who goes in next");
        }
        Player batter = inXi(innings.getBattingTeam(), batterName);
        if (batter == null) {
            return new Reply.Refused(batterName + " isn't in the " + innings.getBattingTeam().name()
                    + " XI! Please choose someone still to bat");
        }
        return bowled(match, innings, () -> calculator(match).sendInBatter(innings, batter, aggression,
                captains(match, innings), match.pitch(), Workload.of(match), match.weatherNow()));
    }

    private Reply replace(Match match, Innings innings, String playerName) {
        if (!isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't batting");
        }
        if (playerName == null) {
            return new Reply.Refused("Please choose who comes on");
        }
        Player replacement = match.reservesLeft(innings.getBattingTeam()).stream()
                .filter(p -> p.name().equals(playerName)).findFirst().orElse(null);
        if (replacement == null) {
            return new Reply.Refused(playerName + " isn't one of your reserves! Please choose someone else");
        }
        return bowled(match, innings, () -> calculator(match).replaceConcussed(innings, replacement,
                captains(match, innings), match.pitch(), Workload.of(match), match.weatherNow()));
    }

    private Reply review(Match match, Innings innings, Boolean review) {
        if (review == null) {
            return new Reply.Refused("Please say whether to review");
        }
        return bowled(match, innings, () -> calculator(match).decideReview(innings, review, captains(match, innings),
                match.pitch(), Workload.of(match), match.weatherNow()));
    }

    private Reply setAggression(Match match, Innings innings, String batterName, BattingAggression aggression) {
        if (!isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't batting");
        }
        if (aggression == null) {
            return new Reply.Refused("Please choose attack, neutral or defend");
        }
        if (batterName == null) {
            return new Reply.Refused("Please say which batter");
        }
        Player batter = inXi(innings.getBattingTeam(), batterName);
        if (batter == null || !(batter.equals(innings.nextStriker()) || batter.equals(innings.nextNonStriker()))) {
            return new Reply.Refused(batterName + " isn't at the crease");
        }
        innings.setAggression(batter, aggression);
        return inPlay(match);
    }

    private Reply declare(Match match, Innings innings) {
        if (!isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't batting");
        }
        OverOutcome outcome = inningsCalculator.declare(innings);
        // Declaring bowls nothing, so there's nothing to replay: the last over has been seen already
        return outcome instanceof OverOutcome.Complete ? alreadyComplete(match) : reply(match, innings, outcome);
    }

    private Reply takeNewBall(Match match, Innings innings) {
        if (isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't bowling");
        }
        if (!match.type().isMultiDay()) {
            return new Reply.Refused("Only a multi-day match has a new ball to take");
        }
        if (innings.getPartOver() != null) {
            return new Reply.Refused("A new ball can only be taken between overs");
        }
        // An innings saved before the user's side made its own calls leaves them to the rule, as it always did
        if (innings.getNewBallCalls() == null) {
            return new Reply.Refused("Your captain is taking the new ball in this innings");
        }
        int age = captainOf(match, innings.getBowlingTeam()).takeNewBall(innings).age();
        if (age < MatchType.OVERS_PER_TEST_BALL) {
            return new Reply.Refused("A new ball isn't due until the old one has bowled "
                    + MatchType.OVERS_PER_TEST_BALL + " overs");
        }
        innings.takeNewBall();
        return inPlay(match);
    }

    private Reply useRoller(Match match, Innings innings, Roller roller) {
        if (!isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't batting");
        }
        if (!match.isRollerOnOffer()) {
            return new Reply.Refused("The pitch is only rolled before an innings or a day's play");
        }
        if (roller == null) {
            return new Reply.Refused("Please choose a roller, or none");
        }
        innings.roll(roller, match.oversElapsed());
        return inPlay(match);
    }

    /**
     * Changes the field of the user's side, for the bowler of the over in progress, or else the one named.
     */
    private Reply onTheField(Match match, Innings innings, MatchCommand.OnTheField command) {
        if (isPlayerBatting(match, innings)) {
            return new Reply.Refused("Your side isn't bowling");
        }
        PartOver partOver = innings.getPartOver();
        Player bowler = partOver != null ? partOver.bowler() : inXi(innings.getBowlingTeam(), command.bowlerName());
        if (bowler == null) {
            return new Reply.Refused("Please choose a bowler");
        }
        return switch (command) {
            // These are type patterns, not record patterns, because SpotBugs takes a record pattern's unused bowler
            // name for a dead store (DLS_DEAD_LOCAL_STORE).
            case MatchCommand.SetField set -> setField(match, innings, bowler, set.preset());
            case MatchCommand.SetCustomField custom ->
                    setCustomField(match, innings, bowler, custom.positions(), custom.adjustedFrom());
            case MatchCommand.KeepField keeping -> keepField(match, innings, bowler, keeping.keep());
        };
    }

    private Reply setField(Match match, Innings innings, Player bowler, FieldPreset preset) {
        if (preset == null) {
            return new Reply.Refused("Please choose a field");
        }
        BowlingStyle style = bowler.bowlingAttributes().style();
        InningsPhase phase = innings.phase();
        int fielders = innings.getBowlingTeam().fielders();
        Field field = preset.field(phase, style).thinnedTo(fielders);
        // The innings takes any field, so the rules are checked here
        Optional<String> broken = FieldRestrictions.check(field, innings.getMatchType(), phase);
        if (broken.isPresent()) {
            return new Reply.Refused(broken.get());
        }
        if (!preset.suits(innings.getMatchType(), phase, style)) {
            return new Reply.Refused("The " + preset.label() + " field doesn't suit " + bowler.name() + " now");
        }
        // A side behind the over rate has the preset with a fielder brought in, as the engine would bring one in
        if (FieldRestrictions.check(field, innings.getMatchType(), phase, OverRate.behind(innings)).isPresent()) {
            return setFieldFor(match, innings, bowler, new FieldSetting(OverRate.broughtIn(field), preset, true));
        }
        return setFieldFor(match, innings, bowler, new FieldSetting(field, preset));
    }

    private Reply setCustomField(Match match, Innings innings, Player bowler,
                                 List<org.merrihurst.subtletungsten.model.field.Position> positions,
                                 FieldPreset adjustedFrom) {
        int fielders = innings.getBowlingTeam().fielders();
        if (positions.size() != fielders || positions.stream().anyMatch(Objects::isNull)
                || positions.stream().distinct().count() != fielders) {
            return new Reply.Refused("A field needs " + fielders + " fielders in different positions");
        }
        Field field = new Field(positions);
        InningsPhase phase = innings.phase();
        Optional<String> broken = FieldRestrictions.check(field, innings.getMatchType(), phase,
                OverRate.behind(innings));
        if (broken.isPresent()) {
            return new Reply.Refused(broken.get());
        }
        // Fielders put back where the preset has them leave it as it was, free to follow the phase and bowler
        boolean adjusted = adjustedFrom == null
                || !adjustedFrom.field(phase, bowler.bowlingAttributes().style()).thinnedTo(fielders).equals(field);
        return setFieldFor(match, innings, bowler, new FieldSetting(field, adjustedFrom, adjusted));
    }

    private Reply keepField(Match match, Innings innings, Player bowler, boolean keep) {
        FieldSetting current = FieldViews.next(innings, bowler);
        if (keep) {
            innings.keepField(bowler, current);
        } else {
            // So the bowler's coming over still has the field the page shows
            innings.setField(current);
            innings.forgetField(bowler);
        }
        return inPlay(match);
    }

    private Reply setFieldFor(Match match, Innings innings, Player bowler, FieldSetting setting) {
        innings.setField(setting);
        if (innings.getKeptFields().containsKey(bowler)) {
            innings.keepField(bowler, setting);
        }
        return inPlay(match);
    }

    /**
     * Runs a request to play on, but only if the page that sent it is up to date. Otherwise the user has chosen
     * without seeing where the match has got to, so nothing is done. The match is saved if the request was carried out.
     * Unlike asking for the state ({@link MatchCommand.State}), it needs a position: a request without one can't show that it's up to date.
     */
    private Reply play(UUID clientId, Long matchId, Position position, BiFunction<Match, Innings, Reply> action) {
        Reply reply = inInnings(clientId, matchId, position, (match, innings) -> {
            // A page only asks to play on in an innings it believes is in progress
            if (innings.getStatus() == InningsStatus.COMPLETE) {
                return new Reply.MovedOn(match.id());
            }
            return InningsView.position(match).equals(position) ? action.apply(match, innings)
                    : new Reply.Refused(PLAYED_ELSEWHERE);
        });
        // The innings' lock has been released by now
        if (reply instanceof Reply.InPlay || reply instanceof Reply.InningsComplete) {
            save(clientId, matchId);
            // So that the chart of the chances has less to work out when it's asked for, most of all at the end
            Match played = matchRepository.getMatch(clientId, matchId);
            if (played != null) {
                chances.warm(played);
            }
        }
        return withSaveWarning(clientId, reply);
    }

    /**
     * @return every row of the match as it is now, to put in a file, or empty if the client has no such match
     */
    public Optional<MatchStore.StoredMatch> export(UUID clientId, long matchId) {
        return Optional.ofNullable(snapshot(clientId, matchId, MatchStore.Progress.NOTHING));
    }

    /**
     * Gives the client a match from a file, under an id none of theirs has, and saves it.
     *
     * @param token identifies what the match is to the client, as a career's fixture's does, or {@code null}
     * @return its id
     */
    public long restore(UUID clientId, Match match, UUID token) {
        long id = matchRepository.adopt(clientId, match, token).id();
        save(clientId, id);
        return id;
    }

    /**
     * Deletes the client's matches that have one of these ids or were started with one of these tokens, and the super
     * overs that settled them. Never call it while holding a match's or an innings' lock.
     */
    public void delete(UUID clientId, Set<Long> ids, Set<UUID> tokens) {
        List<Match> all = matchRepository.getMatches(clientId);
        Set<Long> going = all.stream().map(Match::id).filter(id -> {
            UUID token = matchRepository.formToken(clientId, id);
            return ids.contains(id) || token != null && tokens.contains(token);
        }).collect(Collectors.toSet());
        all.stream().filter(m -> going.contains(m.id())
                || m.isSuperOver() && going.contains(m.superOver().matchId())).forEach(match -> {
                    matchRepository.remove(clientId, match.id());
                    try {
                        matchSaver.delete(clientId, match.id());
                    } catch (MatchStore.MatchStoreException e) {
                        // The rest can still go. This one is listed again once the client's matches are next loaded
                        logger.warn("Couldn't delete match {}", match.id(), e);
                    }
                });
    }

    /**
     * Saves the match as it is when its turn to be saved comes, which may be after this returns. Never call it while
     * holding the match's or an innings' lock.
     */
    void save(UUID clientId, long matchId) {
        matchSaver.save(clientId, matchId, stored -> snapshot(clientId, matchId, stored));
    }

    /**
     * Saves the match again if its last save failed. It's for when the user looks at the match, as a finished one has
     * no more changes to save it. Never call it while holding the match's or an innings' lock.
     */
    public void retryFailedSave(UUID clientId, long matchId) {
        matchSaver.retry(clientId, matchId, stored -> snapshot(clientId, matchId, stored));
    }

    /**
     * @param stored how much of the match is stored already
     * @return the rows to write to store the match as it is now, or {@code null} if it has been deleted. Call it while holding the match's save lock
     */
    private MatchStore.StoredMatch snapshot(UUID clientId, long matchId, MatchStore.Progress stored) {
        Match match = matchRepository.getMatch(clientId, matchId);
        if (match == null) {
            return null;
        }
        UUID formToken = matchRepository.formToken(clientId, matchId);
        String token = formToken == null ? null : formToken.toString();
        // Only the latest innings can still change
        Innings latest = match.getLatestInnings();
        Supplier<MatchStore.StoredMatch> encode = () -> MatchMapper.encode(clientId.toString(), token, match, stored);
        return latest == null ? encode.get() : locked(latest, encode);
    }

    /**
     * @return the reply, saying if the match isn't being saved. Its view was taken before any save, so this is added
     * afterwards
     */
    private Reply withSaveWarning(UUID clientId, Reply reply) {
        return reply instanceof Reply.InPlay(InningsView view)
                ? new Reply.InPlay(view.withSaveWarning(saveWarning(clientId, view.matchId()))) : reply;
    }

    /**
     * Runs {@code action} on the latest innings of the client's match, holding the innings' lock throughout. If the
     * page is showing a different innings, the action isn't run: the reply says the match has moved on.
     */
    private Reply inInnings(UUID clientId, Long matchId, Position position,
                            BiFunction<Match, Innings, Reply> action) {
        if (clientId == null || matchId == null) {
            return new Reply.Refused("No match in progress. Please start a match from the home page");
        }
        Match match = matchRepository.getMatch(clientId, matchId);
        Innings innings = match == null ? null : match.getLatestInnings();
        if (innings == null) {
            return new Reply.Refused("No innings in progress for match " + matchId);
        }
        if (position != null && position.innings() != match.inningses().size()) {
            return new Reply.MovedOn(match.id());
        }
        // A new innings may have started since the match was looked up. If so, this one is over, so its status is
        // checked once the lock is held
        return locked(innings, () -> action.apply(match, innings));
    }

    /**
     * The one place an innings is locked, for {@link MatchSetup} too, which starts innings. {@code action} must never
     * update a match, as the match's lock is always taken before the innings'.
     */
    static <T> T locked(Innings innings, Supplier<T> action) {
        synchronized (innings) {
            return action.get();
        }
    }

    private static Reply alreadyComplete(Match match) {
        return new Reply.InningsComplete(match.id(), List.of());
    }

    /**
     * Plays the latest innings of the client's match to its end without stopping, the computer's captain deciding
     * everything for both sides that the user would otherwise decide: who bowls, how the batters play, who goes in, the
     * field, reviews and whether to declare. It's for the user who would rather see how the match ends than play it.
     * <p>
     * The user's own decisions are only ever asked of the computer's captain here, which works from the scorecard
     * alone, so the balls are drawn just as they would have been had the user chosen the same. Nothing that holds the
     * innings' lock updates the match, so the next innings is left to {@link MatchSetup}. The match is saved once the
     * lock is released.
     *
     * @throws RequestRefused if there's no such match or no innings has started
     */
    void playOut(UUID clientId, long matchId) {
        Match match = match(clientId, matchId);
        Innings innings = match.getLatestInnings();
        if (innings == null) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, "No innings has started in match " + matchId);
        }
        try {
            locked(innings, () -> playOut(match, innings));
        } finally {
            // Whatever was played is kept, even if something went wrong part of the way through
            save(clientId, matchId);
        }
    }

    /**
     * Plays the innings out, as {@link #playOut(UUID, long)} does. Call it while holding the innings' lock.
     *
     * @return nothing, for {@link #locked}
     */
    private Void playOut(Match match, Innings innings) {
        InningsCalculator.Captains both = new InningsCalculator.Captains(
                computerCaptain(match, innings.getBattingTeam()), computerCaptain(match, innings.getBowlingTeam()));
        // The user's side was given a captain who never declares, as the user declares when they choose. The
        // computer's side has its captain's rule already
        Function<ImmutableList<Over>, Boolean> userDeclares = isPlayerBatting(match, innings)
                ? declarationFor(match, innings.getBattingTeam()) : null;
        while (innings.getStatus() != InningsStatus.COMPLETE) {
            OverOutcome outcome;
            if (innings.getPartOver() != null) {
                outcome = bowl(match, innings, () -> calculator(match).captainDecides(innings, both, captain,
                        match.pitch(), Workload.of(match), match.weatherNow()));
            } else if (userDeclares != null && innings.canDeclare() && userDeclares.apply(innings.getOvers())) {
                outcome = inningsCalculator.declare(innings);
            } else {
                computerCaptain(match, innings.getBattingTeam())
                        .instructBatters(innings, match.leadOf(innings.getBattingTeam()));
                takeNewBallForTheUser(match, innings);
                captainOf(match, innings.getBattingTeam()).rollIfDue(match);
                MatchStage stage = MatchStage.of(match);
                Player bowler = computerCaptain(match, innings.getBowlingTeam()).chooseBowler(innings, stage);
                outcome = bowl(match, innings, () -> calculator(match).calculateNextOver(innings, bowler, both,
                        match.pitch(), stage.workload(), match.weatherNow()));
            }
            // The computer's captain never asks the user, so only a mistake can stop play here
            if (outcome instanceof OverOutcome.Rejected(String reason)) {
                throw new IllegalStateException("Playing out match " + match.id() + ": " + reason);
            }
        }
        return null;
    }

    /**
     * @return when the computer's captain would have had the side declare in the latest innings, had it been theirs,
     * with the side's own captain making the call, as they do whenever the computer decides for the user. It's worked
     * out from the match as it stood before that innings began, as it is for the computer's side
     */
    private Function<ImmutableList<Over>, Boolean> declarationFor(Match match, Team battingTeam) {
        return captain.declare(match.beforeLatestInnings(), battingTeam);
    }

    /**
     * Bowls, as {@link #bowl} does, and replies.
     */
    private Reply bowled(Match match, Innings innings, Supplier<OverOutcome> bowling) {
        return reply(match, innings, bowl(match, innings, bowling));
    }

    /**
     * Bowls, and then, if that finished an over, sees whether it hurt the bowler, as a simulated league fixture does
     * ({@code FixtureSimulator}). The chance is the match's ({@link Match#fitness()}), drawn from
     * {@link ThreadLocalRandom}, not the ball calculator's generator. Call it while holding the innings' lock.
     *
     * @return what came of it, which is that the innings is complete if the weather has since ended it
     */
    private OverOutcome bowl(Match match, Innings innings, Supplier<OverOutcome> bowling) {
        int before = innings.getOvers().size();
        OverOutcome outcome = bowling.get();
        if (innings.getOvers().size() > before) {
            Player bowler = innings.getOvers().getLast().bowler();
            Double risk = match.fitness().overRisk().get(bowler.name());
            Set<Player> unfit = innings.getUnfit();
            // Counting the over just bowled, which is the effort that may have hurt them
            if (risk != null && !unfit.contains(bowler)
                    && Injuries.injuredBowling(risk, Workload.of(match).tiredness(bowler, innings.getOvers()),
                    ThreadLocalRandom.current())
                    && Injuries.canSpareABowler(innings.getBowlingTeam(), unfit)) {
                innings.injure(bowler);
            }
        }
        OverOutcome after = afterTimeLost(match, innings, outcome);
        // The computer's captain chooses as the day before ends, so the user sees the pitch they'll bowl on
        if (!isPlayerBatting(match, innings)) {
            captainOf(match, innings.getBattingTeam()).rollIfDue(match);
        }
        return after;
    }

    /**
     * @return the reply to a request that bowled, or tried to. Call it while holding the innings' lock
     */
    private Reply reply(Match match, Innings innings, OverOutcome outcome) {
        return switch (outcome) {
            case OverOutcome.Complete _ -> new Reply.InningsComplete(match.id(), Commentator.annotate(
                    InningsView.replayBalls(match, occasion(), chances),
                    Commentator.commentary(match)));
            case OverOutcome.Rejected rejected -> new Reply.Refused(rejected.reason());
            case OverOutcome.Bowled _, OverOutcome.NeedsBatter _, OverOutcome.NeedsReview _,
                 OverOutcome.NeedsReplacement _ -> inPlay(match);
        };
    }

    /**
     * Takes from a multi-day match's innings any time the weather has cost since the over just bowled, which may end it,
     * and the match with it. Call it while holding the innings' lock.
     *
     * @return the outcome, which is that the innings is complete if the weather has ended it
     */
    private static OverOutcome afterTimeLost(Match match, Innings innings, OverOutcome outcome) {
        if (!(outcome instanceof OverOutcome.Bowled)) {
            return outcome;
        }
        if (match.type().isMultiDay()) {
            innings.cutShort(match.oversAvailableToLatestInnings());
        } else {
            match.applyRain();
        }
        return innings.getStatus() == InningsStatus.COMPLETE ? OverOutcome.COMPLETE : outcome;
    }

    private Reply inPlay(Match match) {
        return new Reply.InPlay(InningsView.of(match, captain, occasion(), chances));
    }

    /**
     * Looks the name up in the XI playing this match, rather than among every player, so the player used is the one
     * in the match, and a namesake on another side can't be picked by mistake.
     *
     * @return the player, or {@code null} if nobody in the XI has that name
     */
    private static Player inXi(Team team, String name) {
        return name == null ? null : team.players().stream().filter(p -> p.name().equals(name)).findFirst().orElse(null);
    }

    private static boolean isPlayerBatting(Match match, Innings innings) {
        return innings.getBattingTeam().equals(match.playerTeam());
    }

    /**
     * Whether a side is to follow on, as the captain of the side ahead sees it. It's the same however often it's asked,
     * so the page between innings can say what the computer has chosen before that innings starts.
     *
     * @return the choice there is now, or empty if the follow-on isn't available
     */
    public Optional<FollowOn> followOn(Match match) {
        if (!match.isFollowOnAvailable()) {
            return Optional.empty();
        }
        Innings second = match.getLatestInnings();
        Team ahead = second.getBowlingTeam();
        return Optional.of(new FollowOn(ahead, second.getBattingTeam(), ahead.equals(match.playerTeam()),
                captainOf(match, ahead).followOn(match)));
    }

    /**
     * @return the captain of the side in the match: one who leaves the decisions that stop play to the user, for
     * the user's side, advised by the computer's captain, or the computer's captain for the opposition
     */
    Captain captainOf(Match match, Team team) {
        return team.equals(match.playerTeam()) ? new UserCaptain(captain) : computerCaptain(match, team);
    }

    /**
     * @return the computer's captain deciding for the side: as well as the match's difficulty says for the
     * opposition, and as well as ever for the user's side, whom they only advise or stand in for
     */
    private Captain computerCaptain(Match match, Team team) {
        return team.equals(match.playerTeam()) || match.difficulty() == Difficulty.NORMAL ? captain
                : captain.at(match.difficulty());
    }

    /**
     * Call it while holding the latest innings' lock.
     */
    private InningsCalculator calculator(Match match) {
        return inningsCalculator.on(PitchInPlay.of(match)).settingFields(MatchStage.of(match)).at(match.ground())
                .feeling(match.fitness().nerves()).confident(match.fitness().confidence()).remembering(match.fitness().history())
                .playing(match.category())
                .knocking(match.fitness().knockRisk()).replacingFrom(match.reservesLeft());
    }

    private InningsCalculator.Captains captains(Match match, Innings innings) {
        return new InningsCalculator.Captains(captainOf(match, innings.getBattingTeam()),
                captainOf(match, innings.getBowlingTeam()));
    }
}
