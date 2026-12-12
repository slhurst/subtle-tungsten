package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.WeatherForecast;
import org.merrihurst.subtletungsten.match.MatchService.RequestRefused;
import org.merrihurst.subtletungsten.match.MatchService.RequestRefused.Reason;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Sets the user's matches up: creates them, tosses the coin and starts each innings. Once an innings is under way,
 * {@link MatchService} plays it.
 * <p>
 * It keeps to {@link MatchService}'s locking and saving, through it. Starting an innings updates the match atomically
 * in the repository, holding the latest innings' lock ({@link MatchService#locked}) while it checks it, so two requests
 * can't both start one. Every change is saved by {@link MatchService#save} once the locks have been released.
 */
@Service
public class MatchSetup {

    private final MatchService matches;
    private final MatchRepository matchRepository;
    private final CoinToss coinToss;
    private final RainForecast rainForecast;

    /**
     * For tests: draws stoppages as the app does. Spring uses the other constructor.
     */
    public MatchSetup(MatchService matches, MatchRepository matchRepository, CoinToss coinToss) {
        this(matches, matchRepository, coinToss, new RainForecast());
    }

    @Autowired
    public MatchSetup(MatchService matches, MatchRepository matchRepository, CoinToss coinToss,
                      RainForecast rainForecast) {
        this.matches = matches;
        this.matchRepository = matchRepository;
        this.coinToss = coinToss;
        this.rainForecast = rainForecast;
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
        matches.save(clientId, match.id());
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
        // A match this call has just created already has these teams. One the form started earlier is changed here,
        // in one atomic step, so that it can't change once a toss has got in first. Like the form, its weather and
        // pitch are drawn afresh, as the format may have changed
        Match updated = matchRepository.update(clientId, match.id(),
                current -> current.toss() != null || sameFixture(current, playerTeam, oppositionTeam, type)
                        || !sameSquads(current, playerTeam, oppositionTeam) ? current
                        : new Match(current.id(), current.inningses(), formedPlayer, formedOpposition, type, null,
                        weather, surface));
        matches.save(clientId, updated.id());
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
        matches.save(clientId, match.id());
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
        return match.type() == type && sameXi(match.playerTeam(), playerTeam)
                && sameXi(match.opposingTeam(), oppositionTeam);
    }

    private static boolean sameXi(Team one, Team other) {
        return one.equals(other) && one.players().equals(other.players())
                && Objects.equals(one.wicketkeeper(), other.wicketkeeper());
    }

    /**
     * For showing the page after an innings, so a failed save of the match is retried.
     *
     * @return the match, once at least one innings has been played in it and the latest is over
     * @throws RequestRefused if there's no such match, or no innings has finished yet
     */
    public Match afterInnings(UUID clientId, long matchId) {
        Match match = matches.match(clientId, matchId);
        if (match.getLatestInnings() == null) {
            throw new RequestRefused(Reason.CONFLICT, "No innings has been played in match " + matchId);
        }
        requireLatestInningsComplete(match);
        matches.retryFailedSave(clientId, matchId);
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
            throw new RequestRefused(Reason.BAD_REQUEST, "Please call heads or tails");
        }
        matches.match(clientId, matchId);
        Match tossed;
        try {
            tossed = matchRepository.update(clientId, matchId,
                    match -> match.toss() != null ? match : match.withToss(toss(match, call,
                            matchRepository.fixedCoin(clientId, matchId).orElseGet(coinToss::flip))));
        } catch (MatchRepository.MatchNotFoundException e) {
            // Matches are never removed today, so this can't happen yet
            throw new RequestRefused(Reason.NOT_FOUND, "No match " + matchId + " for this browser");
        }
        matchRepository.clearCoin(clientId, matchId);
        matches.save(clientId, matchId);
        return tossed;
    }

    private Toss toss(Match match, Toss.Coin call, Toss.Coin landed) {
        if (call == landed) {
            return new Toss(landed, match.playerTeam(), null);
        }
        Team opposition = match.opposingTeam();
        // Nothing has been bowled, so this is the pitch as it is at the start
        boolean batsFirst = matches.captainOf(match, opposition).batFirst(match);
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
        matches.match(clientId, matchId);
        Match started;
        try {
            started = matchRepository.update(clientId, matchId, match -> {
                Innings latest = match.getLatestInnings();
                return latest == null ? withNextInnings(match, battingTeamId, bowlingTeamId)
                        : MatchService.locked(latest, () -> withNextInnings(match, battingTeamId, bowlingTeamId));
            });
        } catch (MatchRepository.MatchNotFoundException e) {
            // Matches are never removed today, so this can't happen yet
            throw new RequestRefused(Reason.NOT_FOUND, "No match " + matchId + " for this browser");
        }
        matches.save(clientId, matchId);
        return matches.view(started).withSaveWarning(matches.saveWarning(clientId, matchId));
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

    private Innings nextInnings(Match match, long battingTeamId, long bowlingTeamId) {
        if (match.isComplete()) {
            throw new RequestRefused(Reason.CONFLICT, "Match " + match.id() + " is over");
        }
        requireLatestInningsComplete(match);
        if (match.toss() == null) {
            throw new RequestRefused(Reason.CONFLICT, "The coin hasn't been tossed in match " + match.id());
        }

        Team bowlingTeam = teamInMatch(match, bowlingTeamId);
        Team battingTeam = teamInMatch(match, battingTeamId);
        if (bowlingTeam.equals(battingTeam)) {
            throw new RequestRefused(Reason.BAD_REQUEST, "A team can't bowl to itself");
        }
        Team due = match.nextBattingTeam();
        if (due != null && !due.equals(battingTeam)) {
            throw new RequestRefused(Reason.CONFLICT, match.inningses().isEmpty()
                    ? match.toss().summary()
                    : match.isFollowOnAvailable()
                    ? due.name() + " must follow on"
                    : battingTeam.name() + " batted last; it's " + due.name() + "'s turn");
        }
        Innings innings = new Innings(bowlingTeam, battingTeam,
                matches.captainOf(match, battingTeam).declare(match, battingTeam), match.type());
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
            throw new RequestRefused(Reason.CONFLICT, "An innings is still in progress in match " + match.id());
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
        throw new RequestRefused(Reason.BAD_REQUEST,
                "Team " + teamId + " isn't playing in match " + match.id());
    }
}
