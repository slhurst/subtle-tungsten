package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverOutcome;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.WeatherForecast;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.league.squad.Injuries;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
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

/**
 * What the user can do to their matches, from the HTML pages and over STOMP. Each client only ever sees its own
 * matches; the controllers take the client id from the browser's cookie, never from the request.
 * <p>
 * An {@link Innings} is mutable, so everything that reads or changes one holds its lock, here and nowhere else. That
 * way two requests can't bowl in the same innings at once, and a reply describes the innings as its request left it.
 * Starting an innings updates the match atomically in the repository, holding the latest innings' lock while it
 * checks it, so two requests can't both start one. The locks are always taken in that order: the match's, then the
 * innings'. Nothing that holds an innings' lock updates a match.
 * <p>
 * Every change to a match is saved once those locks have been released, by one of {@link MatchSaver}'s workers rather
 * than the request's thread, as writing is slow. Saving takes the match's save lock and then, while encoding it, the
 * latest innings' lock. So nothing that holds either of the other locks saves, in case the write runs at once.
 */
@Service
public class MatchService {

    private final MatchRepository matchRepository;
    private final InningsCalculator inningsCalculator;
    private final Captain captain;
    private final CoinToss coinToss;
    private final MatchSaver matchSaver;
    private final RainForecast rainForecast;

    /**
     * Draws stoppages as the app does.
     */
    public MatchService(MatchRepository matchRepository, InningsCalculator inningsCalculator, Captain captain,
                        CoinToss coinToss, MatchSaver matchSaver) {
        this(matchRepository, inningsCalculator, captain, coinToss, matchSaver, new RainForecast());
    }

    /**
     * @param captain the computer's captain, who decides for the opposition
     */
    @Autowired
    public MatchService(MatchRepository matchRepository, InningsCalculator inningsCalculator, Captain captain,
                        CoinToss coinToss, MatchSaver matchSaver, RainForecast rainForecast) {
        this.matchRepository = matchRepository;
        this.inningsCalculator = inningsCalculator;
        this.captain = captain;
        this.coinToss = coinToss;
        this.matchSaver = matchSaver;
        this.rainForecast = rainForecast;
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
     * Creates a match with each player's form and the weather, stoppages included, drawn for it. They come from
     * {@link ThreadLocalRandom}, not the ball calculator's generator, so drawing them doesn't use up numbers that decide
     * balls.
     */
    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Match match = matchRepository.createMatch(clientId, Form.drawFor(playerTeam, random),
                Form.drawFor(oppositionTeam, random), type, drawWeather(type, random),
                PitchPreparation.draw(random));
        save(clientId, match.id());
        return match;
    }

    /**
     * Creates a match for a form that can only start one, so that submitting it again, e.g. with a double click, or
     * after going back to it, doesn't start a second. If the form is resubmitted with different teams before the toss,
     * the match it started takes them instead. Once the coin has been tossed the match stays as it is.
     * <p>
     * It also stays as it is if the squads named aren't the match's. A form only offers one pair of squads, but refers
     * to them by id, and ids follow the order the squads are loaded in. So a form left open while the app restarted with
     * different squads can come to mean another one, which the user never chose.
     *
     * @param formToken identifies the form, or {@code null} if it can start any number of matches
     * @return the match the form started
     */
    public Match createMatch(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type) {
        if (formToken == null) {
            return createMatch(clientId, playerTeam, oppositionTeam, type);
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Team formedPlayer = Form.drawFor(playerTeam, random);
        Team formedOpposition = Form.drawFor(oppositionTeam, random);
        MatchWeather weather = drawWeather(type, random);
        PitchSurface surface = PitchPreparation.draw(random);
        Match match = matchRepository.createMatchOnce(clientId, formToken, formedPlayer, formedOpposition, type,
                weather, surface);
        // A match this call has just created already has these teams. One the form started earlier is changed here, in
        // one atomic step, so that it can't change once a toss has got in first. Like the form, its weather and pitch are
        // drawn afresh, as the format may have changed
        Match updated = matchRepository.update(clientId, match.id(),
                current -> current.toss() != null || sameFixture(current, playerTeam, oppositionTeam, type)
                        || !sameSquads(current, playerTeam, oppositionTeam) ? current
                        : new Match(current.id(), current.inningses(), formedPlayer, formedOpposition, type, null,
                        weather, surface));
        save(clientId, updated.id());
        return updated;
    }

    /**
     * Creates the match for a league fixture, whose teams (form included), weather, pitch and coin have all been decided
     * by the career, so nothing is drawn here. Asking again with the same token gives the same match.
     *
     * @param token identifies the fixture of the career, and must differ from one career's to another's
     * @param coin    which way the coin lands when the user tosses it
     * @param fitness the players' carried tiredness and chances of injury
     */
    public Match createLeagueMatch(UUID clientId, UUID token, Team playerTeam, Team oppositionTeam, MatchType type,
                                   MatchWeather weather, PitchSurface surface, Toss.Coin coin, MatchFitness fitness) {
        Match match = matchRepository.createMatchOnce(clientId, token, playerTeam, oppositionTeam, type, weather,
                surface, fitness);
        matchRepository.fixCoin(clientId, match.id(), coin);
        save(clientId, match.id());
        return match;
    }

    private MatchWeather drawWeather(MatchType type, ThreadLocalRandom random) {
        return rainForecast.addTo(WeatherForecast.draw(type, random), type, random);
    }

    /**
     * Judged by name, as a squad's id can change when the app restarts.
     */
    private static boolean sameSquads(Match match, Team playerTeam, Team oppositionTeam) {
        return match.playerTeam().name().equals(playerTeam.name())
                && match.opposingTeam().name().equals(oppositionTeam.name());
    }

    /**
     * @return whether the match is between these XIs, in these batting orders and with these keepers, in this format
     */
    public static boolean sameFixture(Match match, Team playerTeam, Team oppositionTeam, MatchType type) {
        return match.type() == type && sameXi(match.playerTeam(), playerTeam) && sameXi(match.opposingTeam(), oppositionTeam);
    }

    private static boolean sameXi(Team one, Team other) {
        return one.equals(other) && one.players().equals(other.players())
                && Objects.equals(one.wicketkeeper(), other.wicketkeeper());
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
        InningsView view = latest == null ? null : locked(latest,
                () -> latest.getStatus() == InningsStatus.COMPLETE ? null : InningsView.of(match, captain));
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
     * For showing the page after an innings, so a failed save of the match is retried.
     *
     * @return the match, once at least one innings has been played in it and the latest is over
     * @throws RequestRefused if there's no such match, or no innings has finished yet
     */
    public Match afterInnings(UUID clientId, long matchId) {
        Match match = match(clientId, matchId);
        if (match.getLatestInnings() == null) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, "No innings has been played in match " + matchId);
        }
        requireLatestInningsComplete(match);
        retryFailedSave(clientId, matchId);
        return match;
    }

    /**
     * Tosses the coin for the match, with the user's call. If the opposition wins, it chooses straight away whether to
     * bat or bowl; if the user wins, they choose by starting the first innings. A match is only tossed for once, so
     * asking again, e.g. because the page was refreshed, leaves the toss as it was, whatever the call.
     *
     * @return the match with its toss
     * @throws RequestRefused if there's no such match, or there's no call
     */
    public Match toss(UUID clientId, long matchId, Toss.Coin call) {
        if (call == null) {
            throw new RequestRefused(RequestRefused.Reason.BAD_REQUEST, "Please call heads or tails");
        }
        match(clientId, matchId);
        Match tossed;
        try {
            tossed = matchRepository.update(clientId, matchId,
                    match -> match.toss() != null ? match : match.withToss(toss(match, call,
                            matchRepository.fixedCoin(clientId, matchId).orElseGet(coinToss::flip))));
        } catch (MatchRepository.MatchNotFoundException e) {
            // Matches are never removed today, so this can't happen yet
            throw new RequestRefused(RequestRefused.Reason.NOT_FOUND, "No match " + matchId + " for this browser");
        }
        matchRepository.clearCoin(clientId, matchId);
        save(clientId, matchId);
        return tossed;
    }

    private Toss toss(Match match, Toss.Coin call, Toss.Coin landed) {
        if (call == landed) {
            return new Toss(landed, match.playerTeam(), null);
        }
        Team opposition = match.opposingTeam();
        // Nothing has been bowled, so this is the pitch as it is at the start
        boolean batsFirst = captain.batFirst(match);
        return new Toss(landed, opposition, batsFirst ? opposition : match.playerTeam());
    }

    /**
     * Starts the next innings of the match. If that innings has already started, e.g. because the page was refreshed,
     * which posts the form again, it's left as it is.
     *
     * @return where the innings has got to
     * @throws RequestRefused if there's no such match, the coin hasn't been tossed, or it isn't that side's turn to bat
     */
    public InningsView startInnings(UUID clientId, long matchId, long battingTeamId, long bowlingTeamId) {
        // Refuses with a clear message if there's no such match. The update below can still find it gone if it's
        // removed in between
        match(clientId, matchId);
        Match started;
        try {
            started = matchRepository.update(clientId, matchId, match -> {
                Innings latest = match.getLatestInnings();
                return latest == null ? withNextInnings(match, battingTeamId, bowlingTeamId)
                        : locked(latest, () -> withNextInnings(match, battingTeamId, bowlingTeamId));
            });
        } catch (MatchRepository.MatchNotFoundException e) {
            // Matches are never removed today, so this can't happen yet
            throw new RequestRefused(RequestRefused.Reason.NOT_FOUND, "No match " + matchId + " for this browser");
        }
        save(clientId, matchId);
        return view(started).withSaveWarning(saveWarning(clientId, matchId));
    }

    /**
     * @return the match as it is if that innings is already in play, otherwise with the innings added
     */
    private Match withNextInnings(Match match, long battingTeamId, long bowlingTeamId) {
        Innings latest = match.getLatestInnings();
        boolean inPlay = latest != null && latest.getStatus() != InningsStatus.COMPLETE
                && latest.getBattingTeam().id() == battingTeamId && latest.getBowlingTeam().id() == bowlingTeamId;
        return inPlay ? match : match.withInnings(nextInnings(match, battingTeamId, bowlingTeamId));
    }

    private InningsView view(Match match) {
        return locked(match.getLatestInnings(), () -> InningsView.of(match, captain));
    }

    private Innings nextInnings(Match match, long battingTeamId, long bowlingTeamId) {
        if (match.isComplete()) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, "Match " + match.id() + " is over");
        }
        requireLatestInningsComplete(match);
        if (match.toss() == null) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, "The coin hasn't been tossed in match " + match.id());
        }

        Team bowlingTeam = teamInMatch(match, bowlingTeamId);
        Team battingTeam = teamInMatch(match, battingTeamId);
        if (bowlingTeam.equals(battingTeam)) {
            throw new RequestRefused(RequestRefused.Reason.BAD_REQUEST, "A team can't bowl to itself");
        }
        Team due = match.nextBattingTeam();
        if (due != null && !due.equals(battingTeam)) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, match.inningses().isEmpty()
                    ? match.toss().summary()
                    : match.isFollowOnAvailable()
                    ? due.name() + " must follow on"
                    : battingTeam.name() + " batted last; it's " + due.name() + "'s turn");
        }
        Innings innings = new Innings(bowlingTeam, battingTeam,
                captainOf(match, battingTeam).declare(match, battingTeam), match.type());
        if (match.isFinalInningsNext()) {
            // Only the last innings of a match can end early, as soon as the batting side has passed the target
            innings.setRunsToWin(match.runsFor(bowlingTeam) - match.runsFor(battingTeam) + 1);
        }
        // The innings can't outlast the match
        innings.setMaxOvers(match.maxOversForNextInnings());
        // Anyone hurt earlier in the match bowls no more in it
        match.injured().stream().filter(bowlingTeam.players()::contains).forEach(innings::injure);
        return innings;
    }

    private static void requireLatestInningsComplete(Match match) {
        Innings latest = match.getLatestInnings();
        if (latest != null && latest.getStatus() != InningsStatus.COMPLETE) {
            throw new RequestRefused(RequestRefused.Reason.CONFLICT, "An innings is still in progress in match " + match.id());
        }
    }

    /**
     * @return the XI the side is playing in this match, which can differ from the squad's default XI
     */
    private static Team teamInMatch(Match match, long teamId) {
        if (match.playerTeam().id() == teamId) {
            return match.playerTeam();
        }
        if (match.opposingTeam().id() == teamId) {
            return match.opposingTeam();
        }
        throw new RequestRefused(RequestRefused.Reason.BAD_REQUEST,
                "Team " + teamId + " isn't playing in match " + match.id());
    }

    /**
     * Bowls the next over, with the bowler the user has chosen for their side. The opposition's batters play it as the
     * situation suggests, judged afresh each over.
     *
     * @param clientId {@code null} if the browser sent none, so has no matches
     */
    public Reply bowl(UUID clientId, Long matchId, Position position, String bowlerName) {
        return play(clientId, matchId, position, (match, innings) -> {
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
            if (innings.getUnfit().contains(bowler)) {
                return new Reply.Refused(bowlerName + " is injured and can't bowl again in this match");
            }
            // The approach depends only on the innings, so if the over is refused, the next one gets the same
            captain.instructBatters(innings);
            return bowled(match, innings, () -> calculator(match).calculateNextOver(innings, bowler, captains(match, innings),
                    match.pitch(), Workload.of(match), match.weatherNow()));
        });
    }

    /**
     * Bowls the next over at the user's side, with the bowler chosen for the opposition. It stops when a wicket falls,
     * so the user can choose who goes in next.
     */
    public Reply nextOver(UUID clientId, Long matchId, Position position) {
        return play(clientId, matchId, position, (match, innings) -> {
            if (!isPlayerBatting(match, innings)) {
                return new Reply.Refused("Your side is bowling! Please choose a bowler");
            }
            MatchStage stage = MatchStage.of(match);
            Player bowler = captain.chooseBowler(innings, stage);
            return bowled(match, innings, () -> calculator(match).calculateNextOver(innings, bowler, captains(match, innings),
                    match.pitch(), stage.workload(), match.weatherNow()));
        });
    }

    /**
     * Sends in the user's choice of batter after a wicket, then bowls the rest of the over.
     *
     * @param aggression how the new batter should play, or {@code null} to leave it as it was
     */
    public Reply nextBatter(UUID clientId, Long matchId, Position position, String batterName,
                            BattingAggression aggression) {
        return play(clientId, matchId, position, (match, innings) -> {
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
        });
    }

    /**
     * Reviews or accepts the decision play is waiting on, then bowls the rest of the over. Play only ever waits for
     * the user's side, as the computer's captain decides for the other as the balls are bowled.
     */
    public Reply review(UUID clientId, Long matchId, Position position, Boolean review) {
        return play(clientId, matchId, position, (match, innings) -> {
            if (review == null) {
                return new Reply.Refused("Please say whether to review");
            }
            return bowled(match, innings, () -> calculator(match).decideReview(innings, review, captains(match, innings),
                    match.pitch(), Workload.of(match), match.weatherNow()));
        });
    }

    /**
     * Lets the computer's captain make the decision play is waiting on for the user's side, the next batter or whether
     * to review, then bowls the rest of the over, exactly as if the user had chosen the same. It's for playing on
     * without stopping for every decision. Only that decision is the computer's: the user is asked for the next one.
     */
    public Reply captainDecides(UUID clientId, Long matchId, Position position) {
        return play(clientId, matchId, position, (match, innings) ->
                bowled(match, innings, () -> calculator(match).captainDecides(innings, captains(match, innings), captain,
                        match.pitch(), Workload.of(match), match.weatherNow())));
    }

    /**
     * Tells one of the user's batters at the crease how to play, from the next ball on.
     */
    public Reply setAggression(UUID clientId, Long matchId, Position position, String batterName,
                               BattingAggression aggression) {
        return play(clientId, matchId, position, (match, innings) -> {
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
        });
    }

    /**
     * Sets the field of the user's side to a preset, from the next ball on.
     *
     * @param bowlerName who is to bowl the next over, as some presets differ with the bowler; ignored during an over,
     *                   whose bowler is already known
     */
    public Reply setField(UUID clientId, Long matchId, Position position, FieldPreset preset, String bowlerName) {
        return onTheField(clientId, matchId, position, bowlerName, (match, innings, bowler) -> {
            if (preset == null) {
                return new Reply.Refused("Please choose a field");
            }
            BowlingStyle style = bowler.bowlingAttributes().style();
            InningsPhase phase = innings.phase();
            Field field = preset.field(phase, style);
            // The innings takes any field, so the rules are checked here
            Optional<String> broken = FieldRestrictions.check(field, innings.getMatchType(), phase);
            if (broken.isPresent()) {
                return new Reply.Refused(broken.get());
            }
            if (!preset.suits(innings.getMatchType(), phase, style)) {
                return new Reply.Refused("The " + preset.label() + " field doesn't suit " + bowler.name() + " now");
            }
            return setFieldFor(match, innings, bowler, new FieldSetting(field, preset));
        });
    }

    /**
     * Sets the field of the user's side to one they've placed themselves, from the next ball on.
     *
     * @param adjustedFrom the preset they started from, or {@code null} if none
     * @param bowlerName   as for {@link #setField}
     */
    public Reply setCustomField(UUID clientId, Long matchId, Position position,
                                List<org.merrihurst.subtletungsten.model.field.Position> positions,
                                FieldPreset adjustedFrom, String bowlerName) {
        return onTheField(clientId, matchId, position, bowlerName, (match, innings, bowler) -> {
            if (positions.size() != Field.SIZE || positions.stream().anyMatch(Objects::isNull)
                    || positions.stream().distinct().count() != Field.SIZE) {
                return new Reply.Refused("A field needs " + Field.SIZE + " fielders in different positions");
            }
            Field field = new Field(positions);
            InningsPhase phase = innings.phase();
            Optional<String> broken = FieldRestrictions.check(field, innings.getMatchType(), phase);
            if (broken.isPresent()) {
                return new Reply.Refused(broken.get());
            }
            // Fielders put back where the preset has them leave it as it was, free to follow the phase and bowler
            boolean adjusted = adjustedFrom == null
                    || !adjustedFrom.field(phase, bowler.bowlingAttributes().style()).equals(field);
            return setFieldFor(match, innings, bowler, new FieldSetting(field, adjustedFrom, adjusted));
        });
    }

    /**
     * Keeps the field a bowler has now, to be set again whenever they bowl, or stops keeping it. While one is kept,
     * changing the bowler's field changes what's kept.
     *
     * @param bowlerName as for {@link #setField}
     */
    public Reply keepField(UUID clientId, Long matchId, Position position, String bowlerName, boolean keep) {
        return onTheField(clientId, matchId, position, bowlerName, (match, innings, bowler) -> {
            FieldSetting current = FieldViews.next(innings, bowler);
            if (keep) {
                innings.keepField(bowler, current);
            } else {
                // So the bowler's coming over still has the field the page shows
                innings.setField(current);
                innings.forgetField(bowler);
            }
            return inPlay(match);
        });
    }

    private Reply setFieldFor(Match match, Innings innings, Player bowler, FieldSetting setting) {
        innings.setField(setting);
        if (innings.getKeptFields().containsKey(bowler)) {
            innings.keepField(bowler, setting);
        }
        return inPlay(match);
    }

    private interface FieldAction {
        Reply apply(Match match, Innings innings, Player bowler);
    }

    private Reply onTheField(UUID clientId, Long matchId, Position position, String bowlerName, FieldAction action) {
        return play(clientId, matchId, position, (match, innings) -> {
            if (isPlayerBatting(match, innings)) {
                return new Reply.Refused("Your side isn't bowling");
            }
            PartOver partOver = innings.getPartOver();
            Player bowler = partOver != null ? partOver.bowler() : inXi(innings.getBowlingTeam(), bowlerName);
            if (bowler == null) {
                return new Reply.Refused("Please choose a bowler");
            }
            return action.apply(match, innings, bowler);
        });
    }

    /**
     * Declares the user's innings closed.
     */
    public Reply declare(UUID clientId, Long matchId, Position position) {
        return play(clientId, matchId, position, (match, innings) -> {
            if (!isPlayerBatting(match, innings)) {
                return new Reply.Refused("Your side isn't batting");
            }
            OverOutcome outcome = inningsCalculator.declare(innings);
            // Declaring bowls nothing, so there's nothing to replay: the last over has been seen already
            return outcome instanceof OverOutcome.Complete ? alreadyComplete(match) : reply(match, innings, outcome);
        });
    }

    /**
     * Says where the innings has got to, without changing it.
     *
     * @param position what the page is showing, or {@code null} if it doesn't matter
     */
    public Reply state(UUID clientId, Long matchId, Position position) {
        return withSaveWarning(clientId, inInnings(clientId, matchId, position, (match, innings) ->
                innings.getStatus() == InningsStatus.COMPLETE ? alreadyComplete(match) : inPlay(match)));
    }

    /**
     * Runs a request to play on, but only if the page that sent it is up to date. Otherwise the user has chosen
     * without seeing where the match has got to, so nothing is done. The match is saved if the request was carried out.
     * Unlike {@link #state}, it needs a position: a request without one can't show that it's up to date.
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
        }
        return withSaveWarning(clientId, reply);
    }

    /**
     * Saves the match as it is when its turn to be saved comes, which may be after this returns. Never call it while
     * holding the match's or an innings' lock.
     */
    private void save(UUID clientId, long matchId) {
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
     * @return the rows to write to store the match as it is now. Call it while holding the match's save lock
     */
    private MatchStore.StoredMatch snapshot(UUID clientId, long matchId, MatchStore.Progress stored) {
        Match match = matchRepository.getMatch(clientId, matchId);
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
     * The one place an innings is locked. {@code action} must never update a match, as the match's lock is always
     * taken before the innings'.
     */
    private static <T> T locked(Innings innings, Supplier<T> action) {
        synchronized (innings) {
            return action.get();
        }
    }

    private static Reply alreadyComplete(Match match) {
        return new Reply.InningsComplete(match.id(), List.of());
    }

    /**
     * Bowls, and then, if that finished an over, sees whether it hurt the bowler, as a simulated league fixture does
     * ({@code FixtureSimulator}). The chance is the match's ({@link Match#fitness()}), drawn from
     * {@link ThreadLocalRandom}, not the ball calculator's generator. Call it while holding the innings' lock.
     */
    private Reply bowled(Match match, Innings innings, Supplier<OverOutcome> bowling) {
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
        return reply(match, innings, outcome);
    }

    /**
     * @return the reply to a request that bowled, or tried to. Call it while holding the innings' lock
     */
    private Reply reply(Match match, Innings innings, OverOutcome outcome) {
        return switch (afterTimeLost(match, innings, outcome)) {
            case OverOutcome.Complete _ -> new Reply.InningsComplete(match.id(), Commentator.annotate(
                    InningsView.replayBalls(match.id(), match.inningses().size(), innings),
                    Commentator.commentary(match)));
            case OverOutcome.Rejected rejected -> new Reply.Refused(rejected.reason());
            case OverOutcome.Bowled _, OverOutcome.NeedsBatter _, OverOutcome.NeedsReview _ -> inPlay(match);
        };
    }

    /**
     * Takes from a multi-day match's innings any time the weather has cost since the over just bowled, which may end it,
     * and the match with it. Call it while holding the innings' lock.
     *
     * @return the outcome, which is that the innings is complete if the weather has ended it
     */
    private static OverOutcome afterTimeLost(Match match, Innings innings, OverOutcome outcome) {
        if (!(outcome instanceof OverOutcome.Bowled) || !match.type().isMultiDay()) {
            return outcome;
        }
        innings.cutShort(match.oversAvailableToLatestInnings());
        return innings.getStatus() == InningsStatus.COMPLETE ? OverOutcome.COMPLETE : outcome;
    }

    private Reply inPlay(Match match) {
        return new Reply.InPlay(InningsView.of(match, captain));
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
     * @return the captain of the side in the match: one who leaves the decisions that stop play to the user, for
     * the user's side, advised by the computer's captain, or the computer's captain for the opposition
     */
    private Captain captainOf(Match match, Team team) {
        return team.equals(match.playerTeam()) ? new UserCaptain(captain) : captain;
    }

    /**
     * Call it while holding the latest innings' lock.
     */
    private InningsCalculator calculator(Match match) {
        return inningsCalculator.on(PitchInPlay.of(match)).settingFields(MatchStage.of(match));
    }

    private InningsCalculator.Captains captains(Match match, Innings innings) {
        return new InningsCalculator.Captains(captainOf(match, innings.getBattingTeam()),
                captainOf(match, innings.getBowlingTeam()));
    }
}
