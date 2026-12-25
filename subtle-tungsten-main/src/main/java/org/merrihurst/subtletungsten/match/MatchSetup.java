package org.merrihurst.subtletungsten.match;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.WeatherForecast;
import org.merrihurst.subtletungsten.engine.WindForecast;
import org.merrihurst.subtletungsten.match.MatchService.RequestRefused.Reason;
import org.merrihurst.subtletungsten.match.MatchService.RequestRefused;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.UnaryOperator;
import java.util.random.RandomGenerator;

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
    /**
     * More steps than playing out any match takes: playing out an innings and starting the next are a step each, and
     * a match has at most four innings
     */
    private static final int MAX_STEPS = 9;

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
        return createMatch(clientId, playerTeam, oppositionTeam, type, Venue.NEUTRAL, Category.MEN);
    }

    private Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type, Venue venue,
                              Category category) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Match match = matchRepository.createMatch(clientId, Form.drawFor(playerTeam, random),
                Form.drawFor(oppositionTeam, random), type,
                drawWeather(type, random).withWinds(WindForecast.forMatch(type, random.nextLong())), venue.prepare(random),
                MatchFitness.NONE, venue.ground(), category);
        matches.save(clientId, match.id());
        return venue.dayNight() ? makeDayNight(clientId, match.id()) : match;
    }

    /**
     * Creates a match for a form that can only start one, so that submitting it again, e.g. with a double click, or
     * after going back to it, doesn't start a second. If the form is resubmitted with different teams before the toss,
     * the match it started takes them instead. Once the coin has been tossed the match stays as it is. Its weather and
     * pitch are those {@link #conditions} showed on the form.
     * <p>
     * It also stays as it is if the squads named aren't the match's. A form only offers one pair of squads, but refers
     * to them by id, and ids follow the order the squads are loaded in. So a form left open while the app restarted with
     * different squads can come to mean another one, which the user never chose.
     *
     * @param formToken identifies the form, or {@code null} if it can start any number of matches
     * @return the match the form started
     */
    public Match createMatch(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type) {
        return createMatch(clientId, formToken, playerTeam, oppositionTeam, type, Venue.NEUTRAL);
    }

    /**
     * As {@link #createMatch(UUID, UUID, Team, Team, MatchType)}, at a ground the form chose. A form resubmitted with
     * another ground before the toss moves the match there, with the pitch that ground prepares.
     *
     * @param venue where it's played
     */
    public Match createMatch(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                             Venue venue) {
        return createMatch(clientId, formToken, playerTeam, oppositionTeam, type, venue, Category.MEN);
    }

    /**
     * As {@link #createMatch(UUID, UUID, Team, Team, MatchType, Venue)}, in the category's game.
     *
     * @param venue    where it's played, which for a women's match has the women's rope ({@link Venue#forWomen()})
     * @param category whose game it is
     */
    public Match createMatch(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                             Venue venue, Category category) {
        if (formToken == null) {
            return createMatch(clientId, playerTeam, oppositionTeam, type, venue, category);
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Team formedPlayer = Form.drawFor(playerTeam, random);
        Team formedOpposition = Form.drawFor(oppositionTeam, random);
        Conditions conditions = conditions(formToken, type, venue);
        MatchWeather weather = conditions.weather();
        PitchSurface surface = conditions.surface();
        Match match = matchRepository.createMatchOnce(clientId, formToken, formedPlayer, formedOpposition, type,
                weather, surface, MatchFitness.NONE, venue.ground(), category);
        // A match this call has just created already has these teams. One the form started earlier is changed here,
        // in one atomic step, so that it can't change once a toss has got in first. Like the form, its weather and
        // pitch are taken afresh, as the format or the ground may have changed
        Match updated = matchRepository.update(clientId, match.id(),
                current -> current.toss() != null
                        || sameFixture(current, playerTeam, oppositionTeam, type, venue, category)
                        || !sameSquads(current, playerTeam, oppositionTeam) ? current
                        : new Match(current.id(), current.inningses(), formedPlayer, formedOpposition, type, null,
                        weather, surface, current.fitness(), venue.ground(), category)
                        .withDayNight(venue.dayNight()));
        matches.save(clientId, updated.id());
        return updated;
    }

    /**
     * The weather and pitch a match will be played in.
     */
    public record Conditions(MatchWeather weather, PitchSurface surface) {
    }

    /**
     * The weather and pitch for the match a form will start, which the form shows so that the user can pick a side
     * to suit them. They're drawn from the form's token, so the match the form starts gets the very ones it showed,
     * with nothing kept in between, even across a restart. Like the form, they come from their own generator rather
     * than the ball calculator's.
     *
     * @param formToken identifies the form
     */
    public Conditions conditions(UUID formToken, MatchType type) {
        return conditions(formToken, type, Venue.NEUTRAL);
    }

    /**
     * As {@link #conditions(UUID, MatchType)}, at a ground the form chose: its pitch leans the ground's way, and at the
     * neutral ground it's drawn just as it was before a ground could be chosen. The weather is the same wherever it is.
     *
     * @param venue where the match will be played
     */
    public Conditions conditions(UUID formToken, MatchType type, Venue venue) {
        // Mixed, so that tokens that differ little still draw differently
        long seed = new SplittableRandom(formToken.getMostSignificantBits()).nextLong()
                ^ formToken.getLeastSignificantBits();
        SplittableRandom random = new SplittableRandom(seed);
        // Each from its own generator, so that drawing more of the weather doesn't change the pitch
        SplittableRandom pitch = random.split();
        return new Conditions(drawWeather(type, random.split()).withWinds(WindForecast.forMatch(type, seed)),
                venue.prepare(pitch));
    }

    /**
     * Creates the match for a league fixture, whose teams (form included), weather, pitch and coin have all been decided
     * by the career, so nothing is drawn here. Asking again with the same token gives the same match.
     *
     * @param token identifies the fixture of the career, and must differ from one career's to another's
     * @param coin    which way the coin lands when the user tosses it
     * @param fitness the players' carried tiredness and chances of injury
     * @param category whose game it is
     * @param reserves who each side can bring on for a concussed batter: the rest of its match squad
     */
    public Match createLeagueMatch(UUID clientId, UUID token, Team playerTeam, Team oppositionTeam, MatchType type,
                                   MatchWeather weather, PitchSurface surface, Toss.Coin coin, MatchFitness fitness,
                                   MatchGround ground, Category category, Reserves reserves) {
        Match match = matchRepository.createMatchOnce(clientId, token, playerTeam, oppositionTeam, type, weather,
                surface, fitness, ground, category, reserves);
        matchRepository.fixCoin(clientId, match.id(), coin);
        matches.save(clientId, match.id());
        return match;
    }

    /**
     * Sets how well the computer's captain plays in a match that hasn't been tossed for. One that has been keeps the
     * difficulty it was tossed at.
     *
     * @return the match as it now is
     */
    public Match setDifficulty(UUID clientId, long matchId, Difficulty difficulty) {
        Match updated = matchRepository.update(clientId, matchId,
                current -> current.toss() != null || current.difficulty() == difficulty ? current
                        : current.withDifficulty(difficulty));
        matches.save(clientId, updated.id());
        return updated;
    }

    /**
     * Makes a multi-day match that hasn't been tossed for a day-night one. One that has been tossed for stays as it is.
     * There's no way back, as the match no longer has the bad light it would need: a form that changes its mind has its
     * match made again, with its weather afresh ({@link #createMatch}).
     *
     * @return the match as it now is
     */
    public Match makeDayNight(UUID clientId, long matchId) {
        Match updated = matchRepository.update(clientId, matchId,
                current -> current.toss() != null || current.dayNight() ? current : current.withDayNight(true));
        matches.save(clientId, updated.id());
        return updated;
    }

    /**
     * Sets what happens if a match that hasn't been tossed for is tied, which in one of more than a day is always that
     * the tie stands. One that has been tossed for keeps the rule it was tossed under.
     *
     * @return the match as it now is
     */
    public Match setTieBreak(UUID clientId, long matchId, TieBreak.Rule rule) {
        Match updated = matchRepository.update(clientId, matchId, current -> {
            TieBreak wanted = current.type().isMultiDay() ? TieBreak.NONE : new TieBreak(rule, null);
            return current.toss() != null || current.isSuperOver() || current.tieBreak().equals(wanted) ? current
                    : current.withTieBreak(wanted);
        });
        matches.save(clientId, updated.id());
        return updated;
    }

    /**
     * Makes the next super over of a tied match ready to play, or finds the one under way, so that asking twice makes
     * one.
     *
     * @param matchId the tied match, or one of its super overs
     * @return the super over, which is a match of its own
     * @throws RequestRefused if there's no such match, or it has no super over to play
     */
    public Match superOver(UUID clientId, long matchId) {
        long tied = matches.superOvers(clientId, matchId).match().id();
        Match superOver;
        try {
            superOver = matchRepository.createSuperOver(clientId, tied);
        } catch (IllegalStateException e) {
            throw new RequestRefused(Reason.CONFLICT, "There's no super over to play in match " + tied);
        }
        matches.save(clientId, superOver.id());
        return superOver;
    }

    /**
     * Starts a super over with the batters the user has named for their side, whichever side bats first. One that has
     * started keeps the batters it started with.
     *
     * @param batters their names, in the order they go in
     * @return the super over with its first innings
     * @throws RequestRefused if there's no such super over, or those batters can't bat in it
     */
    public Match startSuperOver(UUID clientId, long matchId, List<String> batters) {
        if (!matches.match(clientId, matchId).isSuperOver()) {
            throw new RequestRefused(Reason.CONFLICT, "Match " + matchId + " isn't a super over");
        }
        Match started = matchRepository.update(clientId, matchId, match -> {
            if (match.getLatestInnings() != null) {
                return match;
            }
            SuperOver named;
            try {
                named = match.superOver().naming(match.playerTeam(), batters);
            } catch (IllegalArgumentException e) {
                throw new RequestRefused(Reason.BAD_REQUEST, e.getMessage());
            }
            Match ready = match.withTieBreak(new TieBreak(match.tieBreak().rule(), named));
            Team batting = ready.nextBattingTeam();
            return withNextInnings(ready, batting.id(), ready.opponentOf(batting).id(), null);
        });
        matches.save(clientId, matchId);
        return started;
    }

    /**
     * Plays out the super overs a tied match still needs, any under way included, with the computer's captain deciding
     * for the user's side. A match with none to play is left as it is.
     *
     * @param matchId the tied match, or one of its super overs
     * @return the match with its super overs
     * @throws RequestRefused if there's no such match
     */
    public SuperOvers playSuperOversOut(UUID clientId, long matchId) {
        SuperOvers superOvers = matches.superOvers(clientId, matchId);
        // There are never more than the most there can be, so this can't play on for ever
        for (int i = 0; i < SuperOvers.MOST && superOvers.due(); i++) {
            playOut(clientId, superOver(clientId, superOvers.match().id()).id());
            superOvers = matches.superOvers(clientId, superOvers.match().id());
        }
        return superOvers;
    }

    private MatchWeather drawWeather(MatchType type, RandomGenerator random) {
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
     * @return whether the match is between these XIs, in these batting orders and with these keepers and captains, in
     * this format
     */
    public static boolean sameFixture(Match match, Team playerTeam, Team oppositionTeam, MatchType type) {
        return match.type() == type && sameXi(match.playerTeam(), playerTeam)
                && sameXi(match.opposingTeam(), oppositionTeam);
    }

    /**
     * @return whether the match is between these XIs, in this format, at this ground, by day or into the night as it says
     */
    public static boolean sameFixture(Match match, Team playerTeam, Team oppositionTeam, MatchType type,
                                      Venue venue) {
        return sameFixture(match, playerTeam, oppositionTeam, type) && match.ground().equals(venue.ground())
                && match.dayNight() == venue.dayNight();
    }

    /**
     * @return whether the match is between these XIs, in this format, at this ground, in this category's game
     */
    public static boolean sameFixture(Match match, Team playerTeam, Team oppositionTeam, MatchType type,
                                      Venue venue, Category category) {
        return sameFixture(match, playerTeam, oppositionTeam, type, venue) && match.category() == category;
    }

    private static boolean sameXi(Team one, Team other) {
        return one.equals(other) && one.players().equals(other.players())
                && Objects.equals(one.wicketkeeper(), other.wicketkeeper())
                && Objects.equals(one.captain(), other.captain());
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
        boolean batsFirst = matches.captainOf(match, opposition).batFirst(match, opposition);
        return new Toss(landed, opposition, batsFirst ? opposition : match.playerTeam());
    }

    /**
     * Starts the next innings of the match. If that innings has already started, e.g. because the page was refreshed,
     * which posts the form again, it's left as it is.
     *
     * @return where the innings has got to, or {@code null} if the side forfeited it, so there's none to play
     * @throws RequestRefused if there's no such match, the coin hasn't been tossed, or it isn't that side's turn to bat
     */
    public InningsView startInnings(UUID clientId, long matchId, long battingTeamId, long bowlingTeamId) {
        return startInnings(clientId, matchId, battingTeamId, bowlingTeamId, null);
    }

    /**
     * As {@link #startInnings(UUID, long, long, long)}, with the roller the user chose before it.
     *
     * @param roller what the user wants on the pitch if their side is batting and may use one, or {@code null} if they
     *               didn't say, which they may still do until the first over is bowled. The computer's side chooses its
     *               own
     */
    public InningsView startInnings(UUID clientId, long matchId, long battingTeamId, long bowlingTeamId,
                                    Roller roller) {
        Match started = start(clientId, matchId, battingTeamId, bowlingTeamId, roller);
        // Read from the match it was started in, so that it's the innings asked for
        Innings innings = started.getLatestInnings();
        if (MatchService.locked(innings, innings::isForfeited)) {
            return null;
        }
        return matches.view(started).withSaveWarning(matches.saveWarning(clientId, matchId));
    }

    /**
     * The rollers the user may choose from before the next innings, on the page before it.
     *
     * @param match a match between innings, as {@link #afterInnings} gives it
     * @return the choice, or {@code null} if the user's side can't bat next, or no roller is used in the match
     */
    public PlayControls.RollerOffer rollerOffer(Match match) {
        if (!match.type().isMultiDay()) {
            return null;
        }
        // The user's side may bat again rather than enforce the follow-on, but the computer has already chosen
        Team due = matches.followOn(match).map(choice -> choice.usersChoice() ? match.playerTeam() : choice.batsNext())
                .orElseGet(match::nextBattingTeam);
        if (!match.playerTeam().equals(due)) {
            return null;
        }
        // The innings isn't started here, only enough of it for the captain to say: none has runs or wickets to go by yet
        Match next = match.withInnings(new Innings(match.asItStands(match.opposingTeam()),
                match.asItStands(match.playerTeam()), _ -> false, match.type()).offerRollers());
        return InningsView.roller(next, matches.captainOf(next, match.playerTeam()));
    }

    /**
     * Forfeits the next innings of the user's side. Asking again, e.g. because the page was refreshed, leaves the match
     * as it is.
     *
     * @return the match with the innings forfeited
     * @throws RequestRefused if there's no such match, or the side {@linkplain Match#canForfeit can't forfeit now}
     */
    public Match forfeit(UUID clientId, long matchId) {
        return update(clientId, matchId, match -> {
            Innings latest = match.getLatestInnings();
            if (latest != null && latest.isForfeited() && latest.getBattingTeam().equals(match.playerTeam())) {
                return match;
            }
            if (!match.canForfeit(match.playerTeam())) {
                throw new RequestRefused(Reason.CONFLICT, "Your side can't forfeit an innings now");
            }
            Innings innings = nextInnings(match, match.playerTeam().id(), match.opposingTeam().id());
            innings.forfeit();
            return match.withInnings(innings);
        });
    }

    /**
     * Starts the next innings, as {@link #startInnings} does, and saves the match. The computer's side may forfeit it
     * instead.
     *
     * @return the match with the innings
     */
    private Match start(UUID clientId, long matchId, long battingTeamId, long bowlingTeamId, Roller roller) {
        return update(clientId, matchId, match -> withNextInnings(match, battingTeamId, bowlingTeamId, roller));
    }

    /**
     * Changes the match between innings, holding its lock and then its latest innings', and saves it.
     */
    private Match update(UUID clientId, long matchId, UnaryOperator<Match> change) {
        // Refuses with a clear message if there's no such match. The update below can still find it gone if it's
        // removed in between
        matches.match(clientId, matchId);
        Match changed;
        try {
            changed = matchRepository.update(clientId, matchId, match -> {
                Innings latest = match.getLatestInnings();
                return latest == null ? change.apply(match)
                        : MatchService.locked(latest, () -> change.apply(match));
            });
        } catch (MatchRepository.MatchNotFoundException e) {
            // Matches are never removed today, so this can't happen yet
            throw new RequestRefused(Reason.NOT_FOUND, "No match " + matchId + " for this browser");
        }
        matches.save(clientId, matchId);
        return changed;
    }

    /**
     * Plays the rest of the match out without the user: the innings in progress, then every innings after it, the
     * computer's captain deciding for the user's side throughout ({@link MatchService#playOut}), the follow-on included.
     * <p>
     * Each innings is played holding its lock alone, and each is started as the user would start it, under the
     * match's lock and then the innings', so the locks are taken in their usual order and never together.
     *
     * @return the match, over
     * @throws RequestRefused        if there's no such match, or it hasn't started
     * @throws IllegalStateException if the match can't be brought to its end, which shouldn't happen
     */
    public Match playOut(UUID clientId, long matchId) {
        Match match = matches.match(clientId, matchId);
        if (match.getLatestInnings() == null) {
            if (!match.isSuperOver()) {
                throw new RequestRefused(Reason.CONFLICT, "Match " + matchId + " hasn't started yet");
            }
            // It needs no toss, and a side whose batters haven't been named sends in its best
            Team first = match.nextBattingTeam();
            match = start(clientId, matchId, first.id(), match.opponentOf(first).id(), null);
        }
        // No match has more than four innings, so this is only a guard against playing on for ever
        for (int step = 0; step <= MAX_STEPS; step++) {
            Match now = match;
            Innings latest = now.getLatestInnings();
            // The latest innings may be in play, so what's read of it is read holding its lock
            Progress progress = MatchService.locked(latest, () -> new Progress(now.isComplete(),
                    latest.getStatus() != InningsStatus.COMPLETE,
                    matches.followOn(now).map(FollowOn::batsNext).orElseGet(now::nextBattingTeam)));
            if (progress.over()) {
                return now;
            }
            if (progress.inPlay()) {
                matches.playOut(clientId, matchId);
            } else {
                Team batting = progress.due();
                Team bowling = batting.equals(now.playerTeam()) ? now.opposingTeam() : now.playerTeam();
                start(clientId, matchId, batting.id(), bowling.id(), null);
            }
            match = matches.match(clientId, matchId);
        }
        throw new IllegalStateException("Match " + matchId + " didn't end after " + MAX_STEPS + " steps");
    }

    /**
     * Where a match being played out has got to.
     *
     * @param over   whether the match is over
     * @param inPlay whether its latest innings is still to finish
     * @param due    the side due to bat next, if the latest innings is over: as the computer's captain judges when the
     *               follow-on is available
     */
    private record Progress(boolean over, boolean inPlay, Team due) {
    }

    /**
     * @return the match as it is if that innings is already in play, otherwise with the innings added
     */
    private Match withNextInnings(Match match, long battingTeamId, long bowlingTeamId, Roller roller) {
        Innings latest = match.getLatestInnings();
        boolean asked = latest != null && latest.getBattingTeam().id() == battingTeamId
                && latest.getBowlingTeam().id() == bowlingTeamId;
        // The opposition may have forfeited it when it was first asked for. The user's side never forfeits here, and may
        // have to follow on after an innings it forfeited, which is a new one
        boolean started = asked && (latest.getStatus() != InningsStatus.COMPLETE
                || latest.isForfeited() && !latest.getBattingTeam().equals(match.playerTeam()));
        if (started) {
            return match;
        }
        Innings innings = nextInnings(match, battingTeamId, bowlingTeamId);
        // Asked of the match before the innings, as only a side yet to begin can forfeit. The user's captain never does
        if (matches.captainOf(match, innings.getBattingTeam()).forfeits(match, innings.getBattingTeam())) {
            innings.forfeit();
        }
        Match next = match.withInnings(innings);
        // Nothing is on offer to a side that has just forfeited, so the pitch is left to whichever side does bat
        if (!innings.getBattingTeam().equals(next.playerTeam())) {
            matches.captainOf(next, innings.getBattingTeam()).rollIfDue(next);
        } else if (roller != null && next.isRollerOnOffer()) {
            innings.roll(roller, next.oversElapsed());
        }
        return next;
    }

    private Innings nextInnings(Match match, long battingTeamId, long bowlingTeamId) {
        if (match.isComplete()) {
            throw new RequestRefused(Reason.CONFLICT, "Match " + match.id() + " is over");
        }
        requireLatestInningsComplete(match);
        if (match.toss() == null && !match.isSuperOver()) {
            throw new RequestRefused(Reason.CONFLICT, "The coin hasn't been tossed in match " + match.id());
        }

        // As the sides now stand, with anyone concussed earlier in the match replaced
        Team bowlingTeam = match.asItStands(teamInMatch(match, bowlingTeamId));
        Team battingTeam = match.battingSide(teamInMatch(match, battingTeamId));
        if (bowlingTeam.equals(battingTeam)) {
            throw new RequestRefused(Reason.BAD_REQUEST, "A team can't bowl to itself");
        }
        Optional<FollowOn> followOn = matches.followOn(match).filter(choice -> !choice.usersChoice());
        Team due = followOn.map(FollowOn::batsNext).orElseGet(match::nextBattingTeam);
        if (due != null && !due.equals(battingTeam)) {
            throw new RequestRefused(Reason.CONFLICT, match.inningses().isEmpty()
                    ? match.isSuperOver() ? due.name() + " bat first in this super over" : match.toss().summary()
                    : followOn.isPresent()
                    ? due.name() + (followOn.get().judgement().enforce() ? " must follow on"
                    : " have chosen to bat again")
                    : battingTeam.name() + " batted last; it's " + due.name() + "'s turn");
        }
        Innings innings = match.keepingToItsRules(new Innings(bowlingTeam, battingTeam,
                matches.captainOf(match, battingTeam).declare(match, battingTeam), match.type())
                .withSubstitutes(match.reservesLeft(bowlingTeam)).offerRollers()).comingAfter(match);
        if (match.isFinalInningsNext()) {
            // Only the last innings of a match can end early, as soon as the batting side has passed the target
            innings.setRunsToWin(match.type().isMultiDay()
                    ? match.runsFor(bowlingTeam) - match.runsFor(battingTeam) + 1 : match.target());
        }
        // The innings can't outlast the match
        innings.setMaxOvers(match.maxOversForNextInnings());
        // The user takes their side's new balls when they choose, rather than the computer's rule
        if (bowlingTeam.equals(match.playerTeam()) && match.type().isMultiDay()) {
            innings.chooseNewBalls();
        }
        // Anyone hurt earlier in the match bowls no more in it, and a substitute fields for them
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
