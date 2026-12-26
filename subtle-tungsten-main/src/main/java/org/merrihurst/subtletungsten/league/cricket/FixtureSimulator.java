package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.event.PlayedFixture;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.Fumbling;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.Improvising;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.OverRate;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.engine.RareLaws;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.Variations;
import org.merrihurst.subtletungsten.engine.WeatherForecast;
import org.merrihurst.subtletungsten.engine.WindForecast;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Plays league and cup fixtures between two computer sides, ball by ball and in detail, and sums each up in a
 * {@link FixtureResult}. A fixture the user plays is an ordinary {@link Match} instead, and {@link #resultOf} sums
 * that up the same way.
 * <p>
 * It's the batch simulator's {@code playMatch}, with the toss, the weather, the follow-on, the ground's pitch and
 * injuries added. Form, fielding, umpiring, where balls land, the pitch and where shots go draw from the same
 * generators, split in the same order, as there. Each influence added here has a generator of its own split after
 * those, in this order: the toss, the weather, the ground's pitch, injuries, the cup's tie-break and the knocks that
 * make batters retire hurt. All are split whether or not they're used, so switching one on or off moves none of the
 * others, and with all of them off a fixture is the simulator's match, ball for ball.
 * <p>
 * It keeps nothing from one fixture to the next, so any number can be played at once.
 */
@Component
public class FixtureSimulator implements FixturePlayer {
    /**
     * The chance that a cup tie washed out on both its days can still be settled by a super over.
     */
    static final double SUPER_OVER_AFTER_A_WASHOUT = 0.5;

    /**
     * How the summary of a cup tie settled after the match starts, which tells it from one won in the match itself.
     */
    public static final String SETTLED_AFTERWARDS = "Match ";

    private static final Logger LOG = LoggerFactory.getLogger(FixtureSimulator.class);

    private final RainForecast rainForecast;
    private final Optional<NativeFixtureSimulator> nativePort;

    /**
     * @param nativePort the Rust port of the engine, where the app is given it, which plays the matches this would, ball
     *                   for ball. What it can't play is played here
     */
    @Autowired
    public FixtureSimulator(RainForecast rainForecast, Optional<NativeFixtureSimulator> nativePort) {
        this.rainForecast = rainForecast;
        this.nativePort = nativePort;
    }

    /**
     * Plays every match in this engine.
     */
    public FixtureSimulator(RainForecast rainForecast) {
        this(rainForecast, Optional.empty());
    }

    /**
     * @return the seed for a fixture of a career, which differs from fixture to fixture
     */
    public static int seedFor(long careerSeed, long fixtureId) {
        return new SplittableRandom(careerSeed ^ new SplittableRandom(fixtureId).nextLong()).nextInt();
    }

    /**
     * A fixture as it was played.
     *
     * @param match the match, for anyone wanting its scorecards. A cup tie washed out and replayed has the replay's.
     *              Its player team is the home side, though neither is the user's
     */
    public record Simulation(Match match, PlayedFixture played) {
    }

    /**
     * The generators after the match's own draws of form, which every fixture splits in the same order whether it's
     * simulated or played by the user, so that both find the same weather, pitch and coin.
     */
    record Splits(SplittableRandom toss, SplittableRandom weather, SplittableRandom ground, SplittableRandom injury,
                  SplittableRandom tie) {
        static Splits of(int seed) {
            SplittableRandom formRandom = new SplittableRandom(seed);
            // The form of the two XIs, one draw a player
            for (int i = 0; i < 22; i++) {
                Form.draw(formRandom);
            }
            // Fielding, umpiring, delivering, the neutral pitch and strokeplay
            for (int i = 0; i < 5; i++) {
                Objects.requireNonNull(formRandom.split());
            }
            return new Splits(formRandom.split(), formRandom.split(), formRandom.split(), formRandom.split(),
                    formRandom.split());
        }
    }

    /**
     * @return the weather of a fixture of this format and seed, as {@link #play} draws it (on its first day, for a cup
     * tie)
     */
    public MatchWeather weatherOf(MatchType type, int seed) {
        return weatherOf(type, Groundkeeping.STANDARD, TimeOfYear.UNKNOWN, seed);
    }

    /**
     * @return the weather of a fixture of this format and seed at a ground kept this well, at this time of year, as
     * {@link #play} has it
     */
    public MatchWeather weatherOf(MatchType type, Groundkeeping keeping, TimeOfYear time, int seed) {
        return draw(type, keeping, time, Splits.of(seed).weather()).withWinds(WindForecast.forMatch(type, seed));
    }

    private MatchWeather draw(MatchType type, Groundkeeping keeping, TimeOfYear time, SplittableRandom random) {
        MatchWeather delayed = rainForecast.addTo(WeatherForecast.draw(type, time, random), type, time, random);
        return keeping.weather(rainForecast.addInPlay(delayed, type, random));
    }

    /**
     * @return the weather of a cup tie's reserve day, as {@link #play} draws it when the first day is washed out
     */
    public MatchWeather reserveDayWeatherOf(MatchType type, Groundkeeping keeping, TimeOfYear time, int seed) {
        SplittableRandom weather = Splits.of(seed).weather();
        draw(type, keeping, time, weather);
        return draw(type, keeping, time, weather).withWinds(WindForecast.forAttempt(type, seed, 1));
    }

    /**
     * @return which way the coin lands on a cup tie's reserve day, as {@link #play} flips it
     */
    public static Toss.Coin reserveDayCoinOf(int seed) {
        SplittableRandom toss = Splits.of(seed).toss();
        toss.nextBoolean();
        return toss.nextBoolean() ? Toss.Coin.HEADS : Toss.Coin.TAILS;
    }

    /**
     * @return which way the coin lands for a fixture of this seed, as {@link #play} flips it
     */
    public static Toss.Coin coinOf(int seed) {
        return Splits.of(seed).toss().nextBoolean() ? Toss.Coin.HEADS : Toss.Coin.TAILS;
    }

    /**
     * @return the pitch a ground of this leaning prepares for a fixture of this seed, as {@link #play} draws it
     */
    public static PitchSurface surfaceOf(PitchType leaning, int seed) {
        return surfaceOf(leaning, Groundkeeping.STANDARD, seed);
    }

    /**
     * @return the pitch a ground of this leaning, kept this well, prepares for a fixture of this seed, as
     * {@link #play} draws it
     */
    public static PitchSurface surfaceOf(PitchType leaning, Groundkeeping keeping, int seed) {
        return surfaceOf(leaning, keeping, PitchRequest.AS_IT_COMES, null, TimeOfYear.UNKNOWN, seed);
    }

    /**
     * @return the pitch a groundsperson prepares at a ground of this leaning when asked for one at this time of year,
     * as {@link #play} draws it
     * @param groundsperson who prepares it, or {@code null} for no one
     */
    public static PitchSurface surfaceOf(PitchType leaning, Groundkeeping keeping, PitchRequest request,
                                         Groundsperson groundsperson, TimeOfYear time, int seed) {
        return PitchPreparation.draw(leaning, request, groundsperson, keeping, time, Splits.of(seed).ground());
    }

    /**
     * Draws the match's own form onto two sides that carry what they have from earlier matches, as {@link #play} does.
     *
     * @return the home side first, then the away side
     */
    public static List<Team> formed(Team home, Team away, int seed) {
        SplittableRandom formRandom = new SplittableRandom(seed);
        // The away side is drawn first, as in the simulator
        Team formedAway = Form.drawOnto(away, formRandom);
        return List.of(Form.drawOnto(home, formRandom), formedAway);
    }

    @Override
    public PlayedFixture play(FixtureSetup setup) {
        return simulate(setup).played();
    }

    /**
     * Plays fixtures in parallel. Each is seeded by its own setup, so the outcome doesn't depend on which finished
     * first.
     *
     * @return what came of each, in the order given
     */
    @Override
    public List<PlayedFixture> playAll(List<FixtureSetup> setups) {
        return setups.parallelStream().map(this::play).toList();
    }

    public Simulation simulate(FixtureSetup setup) {
        if (nativePort.isPresent()) {
            try (NativeFixtureSimulator.Game game = nativePort.get().start(setup)) {
                return simulate(setup, game);
            } catch (RuntimeException e) {
                LOG.warn("The native engine couldn't play fixture {}, so the Java one will", setup.fixture().id(), e);
            }
        }
        return simulate(setup, new Game(setup));
    }

    /**
     * A fixture an engine is playing.
     */
    interface Playing {
        /**
         * @return the sides with the form the match drew
         */
        Team home();

        Team away();

        /**
         * @return the match, which is complete. Asked again, it's the cup tie's reserve day, drawn from the same
         * generators as they were left
         */
        Match play();

        /**
         * @return everyone hurt so far, on either day
         */
        Set<Player> unfit();

        /**
         * @return the generator the cup's tie-break draws from, which no match does
         */
        SplittableRandom tieRandom();
    }

    static Simulation simulate(FixtureSetup setup, Playing game) {
        Match match = game.play();
        int daysPlayed = Scoring.daysPlayed(match);
        Verdict verdict = Verdict.of(match, game.home());
        // A cup tie washed out is played again on the reserve day
        if (setup.fixture().isCup() && isWashedOut(verdict.outcome())) {
            match = game.play();
            daysPlayed += Scoring.daysPlayed(match);
            verdict = Verdict.of(match, game.home());
        }
        if (setup.fixture().isCup()) {
            boolean playable = !isWashedOut(verdict.outcome())
                    || game.tieRandom().nextDouble() < SUPER_OVER_AFTER_A_WASHOUT;
            verdict = settleCupTie(setup, match, game.home(), game.away(), verdict, playable,
                    new TieBreaker(game.tieRandom(), game.unfit(), match.weatherAfterPlay()));
        }
        Set<Integer> injured = Stream.concat(setup.home().xi().stream(), setup.away().xi().stream())
                .filter(p -> game.unfit().contains(Cricketer.player(p)))
                .map(LeaguePlayer::id)
                .collect(Collectors.toSet());
        return new Simulation(match, new PlayedFixture(result(setup, match, game.home(), game.away(), verdict, daysPlayed),
                injured));
    }

    /**
     * Sums up a fixture the user has played as an ordinary {@link Match}, just as a simulated one is. Either side may
     * be the match's player team; they're told apart by their players' names. A cup tie the match left level is
     * settled here, by a super over played from the setup's seed.
     * <p>
     * The setup's influences, tiredness and injury chances only affect how a fixture is simulated, so don't count. The
     * match was played with its own ({@link #fitnessOf}).
     *
     * @param match the fixture's match, complete, between the setup's two XIs
     * @throws IllegalArgumentException if it isn't over, or isn't between those sides
     */
    public FixtureResult resultOf(FixtureSetup setup, Match match) {
        return playedOf(setup, match).result();
    }

    /**
     * As {@link #resultOf}, with who the match injured, as {@link #play} gives them.
     */
    public PlayedFixture playedOf(FixtureSetup setup, Match match) {
        return playedOf(setup, new SuperOvers(match, List.of()));
    }

    /**
     * As {@link #playedOf(FixtureSetup, Match)}, for a match whose super overs the user may have played. The side that
     * won them has won the tie; if every one was tied it goes to a bowl-out; and if there were none, it's settled as
     * any other match's is. Nothing in them counts towards the fixture's figures.
     */
    public PlayedFixture playedOf(FixtureSetup setup, SuperOvers superOvers) {
        return played(setup, superOvers, true, 0, Set.of());
    }

    /**
     * As {@link #playedOf}, for a cup tie played again on its reserve day. If that's washed out too, a super over may
     * not be possible, as when simulated.
     *
     * @param daysBefore the days the washed-out attempt was played on
     * @param hurtBefore the ids of the players it injured
     */
    public PlayedFixture playedOnReserveDay(FixtureSetup setup, Match match, int daysBefore, Set<Integer> hurtBefore) {
        return playedOnReserveDay(setup, new SuperOvers(match, List.of()), daysBefore, hurtBefore);
    }

    /**
     * As {@link #playedOnReserveDay(FixtureSetup, Match, int, Set)}, for a match whose super overs the user may have
     * played.
     */
    public PlayedFixture playedOnReserveDay(FixtureSetup setup, SuperOvers superOvers, int daysBefore,
                                            Set<Integer> hurtBefore) {
        Match match = superOvers.match();
        boolean superOverPlayable = !match.isComplete() || !match.result().noResult()
                || new SplittableRandom(setup.seed()).nextDouble() < SUPER_OVER_AFTER_A_WASHOUT;
        return played(setup, superOvers, superOverPlayable, daysBefore, hurtBefore);
    }

    private PlayedFixture played(FixtureSetup setup, SuperOvers superOvers, boolean superOverPlayable,
                                 int daysBefore, Set<Integer> hurtBefore) {
        Match match = superOvers.match();
        if (!match.isComplete()) {
            throw new IllegalArgumentException("The match isn't over yet");
        }
        Team home = teamOf(match, setup.home());
        Team away = teamOf(match, setup.away());
        Verdict verdict = Verdict.of(match, home);
        if (setup.fixture().isCup() && superOvers.winner().isPresent()) {
            verdict = settled(verdict, home, new TieBreaker.Won(superOvers.winner().get(), "won the super over"));
        } else if (setup.fixture().isCup()) {
            verdict = settleCupTie(setup, match, home, away, verdict, superOverPlayable && !superOvers.allTied(),
                    new TieBreaker(new SplittableRandom(setup.seed()), match.injured(),
                            match.weatherAfterPlay()));
        }
        Set<String> hurt = match.injured().stream().map(Player::name).collect(Collectors.toSet());
        Set<Integer> injured = Stream.concat(setup.home().xi().stream(), setup.away().xi().stream())
                .filter(p -> hurt.contains(p.name()) || hurtBefore.contains(p.id()))
                .map(LeaguePlayer::id)
                .collect(Collectors.toSet());
        return new PlayedFixture(result(setup, match, home, away, verdict,
                daysBefore + Scoring.daysPlayed(match)), injured);
    }

    /**
     * What the setup's players bring into a match the user plays it as: their carried tiredness, their chances of
     * being hurt bowling, or by a ball while batting, if injuries are on, their nerves, their confidence and the history between them, so that
     * it plays as {@link #play} would.
     */
    public static MatchFitness fitnessOf(FixtureSetup setup) {
        Map<String, Double> carried = new HashMap<>();
        Map<String, Double> overRisk = new HashMap<>();
        Map<String, Double> nerves = nervesOf(setup);
        for (LeaguePlayer player : Stream.concat(setup.home().xi().stream(), setup.away().xi().stream()).toList()) {
            Double load = setup.tiredness().get(player.id());
            if (load != null && load > 0) {
                carried.put(player.name(), load);
            }
            if (setup.injuries().enabled()) {
                overRisk.put(player.name(), setup.injuries().overRisk(player));
            }
        }
        return new MatchFitness(carried, overRisk, nerves, setup.injuries().knockRisk(), confidenceOf(setup),
                setup.history());
    }

    /**
     * @return who each of the setup's sides can bring on for a concussed batter: the rest of its match squad, leaving
     * out anyone who shares a name with a player in either XI, as the engine tells players apart by name
     */
    public static Reserves reservesOf(FixtureSetup setup) {
        Set<String> names = Stream.concat(setup.home().xi().stream(), setup.away().xi().stream())
                .map(LeaguePlayer::name).collect(Collectors.toSet());
        Map<Long, List<Player>> sides = new HashMap<>();
        for (FixtureSide side : List.of(setup.home(), setup.away())) {
            sides.put((long) side.clubId(), side.reservePlayers().stream().filter(p -> !names.contains(p.name()))
                    .toList());
        }
        return new Reserves(sides);
    }

    /**
     * @return by player name, how much the occasion weighs on each of the setup's players who feels it
     */
    static Map<String, Double> nervesOf(FixtureSetup setup) {
        Map<String, Double> nerves = new HashMap<>();
        for (LeaguePlayer player : Stream.concat(setup.home().xi().stream(), setup.away().xi().stream()).toList()) {
            Double felt = setup.nerves().get(player.id());
            if (felt != null && felt > 0) {
                nerves.put(player.name(), felt);
            }
        }
        return nerves;
    }

    /**
     * @return by player name, how sure of themselves each of the setup's players is who brings any confidence either
     * way from the matches before. Only the XIs are listed, as for nerves: a reserve who comes on for a concussed
     * batter comes in cold, with none either way
     */
    static Map<String, Double> confidenceOf(FixtureSetup setup) {
        Map<String, Double> confidence = new HashMap<>();
        for (LeaguePlayer player : Stream.concat(setup.home().xi().stream(), setup.away().xi().stream()).toList()) {
            Double felt = setup.confidence().get(player.id());
            if (felt != null && felt != 0) {
                confidence.put(player.name(), felt);
            }
        }
        return confidence;
    }

    private static Team teamOf(Match match, FixtureSide side) {
        Set<String> names = side.xi().stream().map(LeaguePlayer::name).collect(Collectors.toSet());
        return Stream.of(match.playerTeam(), match.opposingTeam())
                .filter(team -> team.players().size() == names.size()
                        && team.players().stream().allMatch(p -> names.contains(p.name())))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(side.name() + "'s XI didn't play in this match"));
    }

    private static boolean isWashedOut(Outcome outcome) {
        return outcome == Outcome.NO_RESULT || outcome == Outcome.ABANDONED;
    }

    private static Verdict settleCupTie(FixtureSetup setup, Match match, Team home, Team away, Verdict verdict,
                                        boolean superOverPlayable, TieBreaker tieBreaker) {
        if (verdict.outcome() == Outcome.HOME_WIN || verdict.outcome() == Outcome.AWAY_WIN) {
            return verdict;
        }
        // The side that batted second in the match bats first in a super over
        Team first = match.inningses().size() > 1 ? match.inningses().get(1).getBattingTeam() : away;
        TieBreaker.Won won = tieBreaker.settle(first, first.equals(home) ? away : home, superOverPlayable);
        return settled(verdict, home, won);
    }

    private static Verdict settled(Verdict verdict, Team home, TieBreaker.Won won) {
        String level = switch (verdict.outcome()) {
            case TIE -> SETTLED_AFTERWARDS + "tied";
            case DRAW -> SETTLED_AFTERWARDS + "drawn";
            default -> SETTLED_AFTERWARDS + "washed out";
        };
        return new Verdict(won.winner().equals(home) ? Outcome.HOME_WIN : Outcome.AWAY_WIN,
                level + ": " + won.winner().name() + " " + won.how());
    }

    private static FixtureResult result(FixtureSetup setup, Match match, Team home, Team away, Verdict verdict,
                                        int daysPlayed) {
        List<PlayerPerformance> performances = Scoring.performances(match, setup.home(), setup.away());
        boolean championship = CricketFormats.FOUR_DAY.equals(setup.fixture().format()) && !setup.fixture().isCup();
        ScoreSummary card = new ScoreSummary(Scoring.score(match, home), Scoring.score(match, away),
                Scoring.innings(match, setup.home(), setup.away()),
                championship ? oversShort(match, home) : 0, championship ? oversShort(match, away) : 0);
        return new FixtureResult(setup.fixture().id(), verdict.outcome().classify(setup.fixture()), performances,
                verdict.summary(), daysPlayed, card);
    }

    /**
     * @return how many overs short of the Championship's over rate {@code side} was over every over it bowled in the
     * match (see {@link OverRate#oversShort})
     */
    static int oversShort(Match match, Team side) {
        List<Over> bowled = new ArrayList<>();
        for (Innings innings : match.inningses()) {
            if (innings.getBowlingTeam().equals(side)) {
                bowled.addAll(innings.getOvers());
            }
        }
        return OverRate.oversShort(bowled);
    }

    /**
     * @return the fixture's match before its toss
     */
    static Match matchOf(FixtureSetup setup, Team home, Team away, MatchWeather weather, PitchSurface surface) {
        // Whose game it is follows from whose sides play it
        return new Match(setup.fixture().id(), ImmutableList.of(), home, away, setup.matchType(), null, weather, surface)
                .withGround(setup.ground())
                .withReserves(reservesOf(setup))
                .withDayNight(setup.dayNight())
                .withCategory(ClubIds.categoryOf(setup.fixture().entrants().getFirst()));
    }

    /**
     * One fixture's generators and the players' state, which carry on into a cup tie's reserve day.
     */
    private final class Game implements Playing {
        private final FixtureSetup setup;
        private final MatchType type;
        private final Team home;
        private final Team away;
        private final InningsCalculator inningsCalculator;
        private final PitchSurface surface;
        private final SplittableRandom tossRandom;
        private final SplittableRandom weatherRandom;
        private final SplittableRandom injuryRandom;
        private final SplittableRandom tieRandom;
        /** The chance of a knock (see {@code MatchFitness.knockRisk}), which only a fixture with injuries has. */
        private final double knockRisk;
        /**
         * The computer's captain for both sides, never the user's, who would never declare: neither side is the
         * user's here, and a {@code UserCaptain} would leave them batting on.
         */
        private final RulebookCaptain captain;
        /**
         * Chooses when someone is unfit, which the captain doesn't allow for. It follows the bowlers' tiredness by
         * itself, apart from the captain's chooser: each is asked only some of the time, and a follower is for one
         * caller's run of questions.
         */
        private final BasedOnPreviousSpellBowlerChooser bowlerChooser =
                new BasedOnPreviousSpellBowlerChooser(new Workload.Following());
        private final Map<Player, Workload.Tiredness> tiredness = new HashMap<>();
        private final Map<Player, LeaguePlayer> leaguePlayers = new HashMap<>();
        private final Set<Player> unfit = new HashSet<>();
        /**
         * The fielding side's workload in the innings being played, and the match it was worked out for. It only
         * depends on the inningses before the latest, so it's the same for every over of an innings, and a match is a
         * new one each time an innings is added.
         */
        private Workload workload;
        private Match workloadOf;
        /** Follows the innings being played, so that the minds needn't read every ball of it before each over. */
        private final MatchMinds.Following minds = new MatchMinds.Following();
        /** By player name, how much the occasion weighs on each player who feels it. */
        private final Map<String, Double> nerves;
        /** By player name, how sure of themselves each player is who brings any confidence from the matches before. */
        private final Map<String, Double> confidence;
        /** How many times the fixture has been started: a cup tie washed out is played again. */
        private int attempt;

        private Game(FixtureSetup setup) {
            this.setup = Objects.requireNonNull(setup, "setup");
            this.captain = RulebookCaptain.followingTheInnings().judging(team -> team.id() == setup.home().clubId()
                    ? setup.home().captaincy() : setup.away().captaincy());
            this.type = setup.matchType();
            this.nerves = nervesOf(setup);
            this.confidence = confidenceOf(setup);
            SplittableRandom formRandom = new SplittableRandom(setup.seed());
            // The side that bats first without a toss has its form drawn second, as in the simulator
            this.away = Form.drawOnto(setup.away().team(), formRandom);
            this.home = Form.drawOnto(setup.home().team(), formRandom);
            // The order of these splits is what keeps each draw where it was, so a new one only ever goes last
            Fielding fielding = Fielding.seeded(formRandom.split());
            Umpiring umpiring = Umpiring.seeded(formRandom.split());
            Delivering delivering = Delivering.seeded(formRandom.split());
            SplittableRandom pitchRandom = formRandom.split();
            Strokeplay strokeplay = Strokeplay.seeded(formRandom.split());
            this.tossRandom = formRandom.split();
            this.weatherRandom = formRandom.split();
            SplittableRandom groundRandom = formRandom.split();
            this.injuryRandom = formRandom.split();
            this.tieRandom = formRandom.split();
            Knocks knocks = Knocks.seeded(formRandom.split());
            Fumbling fumbling = Fumbling.forMatch(setup.seed());
            this.inningsCalculator = new InningsCalculator(new OverCalculator(
                    new AttributeBasedBallCalculator(setup.seed()),
                    fielding, umpiring, delivering, strokeplay, knocks, fumbling, Variations.forMatch(setup.seed()),
                    Improvising.forMatch(setup.seed()), RareLaws.forMatch(setup.seed())));
            this.knockRisk = setup.injuries().knockRisk();
            this.surface = setup.influences().pitch()
                    ? PitchPreparation.draw(setup.pitchLeaning(), setup.pitchRequest(), setup.groundsperson(),
                            setup.groundkeeping(), setup.time(), groundRandom)
                    : PitchPreparation.draw(pitchRandom);
            for (LeaguePlayer player : Stream.concat(setup.home().xi().stream(), setup.away().xi().stream()).toList()) {
                Double carried = setup.tiredness().get(player.id());
                if (carried != null && carried > 0) {
                    tiredness.put(Cricketer.player(player), new Workload.Tiredness(0, carried));
                }
                leaguePlayers.put(Cricketer.player(player), player);
            }
            // A reserve who comes on for a concussed batter may bowl, and be hurt doing it
            Stream.concat(setup.home().reserves().stream(), setup.away().reserves().stream())
                    .forEach(player -> leaguePlayers.putIfAbsent(Cricketer.player(player), player));
        }

        @Override
        public Team home() {
            return home;
        }

        @Override
        public Team away() {
            return away;
        }

        @Override
        public Set<Player> unfit() {
            return unfit;
        }

        @Override
        public SplittableRandom tieRandom() {
            return tieRandom;
        }

        @Override
        public Match play() {
            boolean weatherCounts = setup.influences().weather();
            // The wind comes from the seed alone, so that it moves nothing drawn from the generators above
            MatchWeather weather = weatherCounts ? draw(type, setup.groundkeeping(), setup.time(), weatherRandom)
                    .withWinds(WindForecast.forAttempt(type, setup.seed(), attempt++)) : MatchWeather.NEUTRAL;
            Match match = matchOf(setup, home, away, weather, surface);
            Team battingFirst = home;
            if (setup.influences().toss()) {
                Toss.Coin landed = tossRandom.nextBoolean() ? Toss.Coin.HEADS : Toss.Coin.TAILS;
                // The away side calls heads
                Team winner = landed == Toss.Coin.HEADS ? away : home;
                battingFirst = captain.batFirst(match, winner) ? winner : other(winner);
                match = match.withToss(new Toss(landed, winner, battingFirst));
            }
            // Follows the pitch's wear over by over, rather than working it out from the whole match before each one
            PitchWear.Tracker wear = new PitchWear.Tracker(surface);
            while (!match.isComplete()) {
                Innings innings = nextInnings(match, battingFirst);
                match = match.withInnings(innings);
                while (innings.getStatus() != InningsStatus.COMPLETE) {
                    bowlOver(match, innings, wear);
                }
            }
            return match;
        }

        private Team other(Team team) {
            return team.equals(home) ? away : home;
        }

        private Innings nextInnings(Match match, Team battingFirst) {
            Innings latest = match.getLatestInnings();
            Team batting = latest == null ? battingFirst
                    : setup.influences().followOn() && enforcesFollowOn(match) ? latest.getBattingTeam()
                    : latest.getBowlingTeam();
            // As the sides now stand, with anyone concussed earlier in the match replaced
            batting = match.asItStands(batting);
            Team bowling = match.asItStands(other(batting));
            // The computer's captain declares for either side, as neither is the user's here
            Innings innings = new Innings(bowling, batting, captain.declare(match, batting), type)
                    .withSubstitutes(match.reservesLeft(bowling)).offerRollers().comingAfter(match);
            // Anyone hurt earlier in the match is fielded for, as the app has it. The bowlers are chosen from this
            // simulator's own list of the unfit, which has them already
            match.injured().stream().filter(bowling.players()::contains).forEach(innings::injure);
            if (match.isFinalInningsNext()) {
                innings.setRunsToWin(type.isMultiDay() ? match.runsFor(bowling) - match.runsFor(batting) + 1
                        : match.target());
            }
            innings.setMaxOvers(match.maxOversForNextInnings());
            if (captain.forfeits(match, batting)) {
                innings.forfeit();
            }
            return innings;
        }

        private boolean enforcesFollowOn(Match match) {
            // The tiredness the players brought is kept apart from the match here, but the captain weighs it, as they
            // do in the same fixture played by the user
            return match.isFollowOnAvailable() && captain.followOn(match.withFitness(fitnessOf(setup))).enforce();
        }

        private void bowlOver(Match match, Innings innings, PitchWear.Tracker wear) {
            if (match != workloadOf) {
                workload = tiredness.isEmpty() ? Workload.of(match) : Workload.of(match, tiredness);
                workloadOf = match;
            }
            captain.rollIfDue(match);
            MatchStage stage = MatchStage.of(match, workload, wear).withHistory(setup.history());
            Team bowling = innings.getBowlingTeam();
            Player bowler = unfit.isEmpty() || bowling.players().stream().noneMatch(unfit::contains)
                    ? captain.chooseBowler(innings, stage)
                    : bowlerChooser.choose(bowling, innings.getOvers(), innings.getMaxOversPerBowler(), stage,
                    innings.battersAtTheCrease(), unfit,
                    // The rule's own call, which knows nothing of a day-night match's evenings, unless it's one
                    match.dayNight() ? captain.takeNewBall(innings).age() : -1);
            captain.instructBatters(innings, match.leadOf(innings.getBattingTeam()));
            int before = innings.getOvers().size();
            PitchInPlay pitch = PitchInPlay.of(match, stage);
            inningsCalculator.on(pitch)
                    .settingFields(stage)
                    .at(match.ground())
                    .feeling(nerves)
                    .confident(confidence)
                    .remembering(setup.history())
                    .following(minds)
                    .playing(match.category())
                    .knocking(knockRisk)
                    .replacingFrom(match.reservesLeft())
                    .calculateNextOver(innings, bowler, InningsCalculator.Captains.both(captain), pitch.overall(),
                            stage.workload(), match.weatherNow());
            // Otherwise the match would never end
            if (innings.getOvers().size() == before) {
                throw new IllegalStateException("Fixture " + setup.fixture().id() + " has stopped going on");
            }
            if (setup.influences().weather() && type.isMultiDay()) {
                // Takes away any time the weather has cost since the over, as the app does
                innings.cutShort(match.oversAvailableToLatestInnings());
            }
            match.applyRain();
            injure(bowling, bowler, stage, innings);
            // A batter hurt too badly to come back bowls no more in the match either
            unfit.addAll(innings.getHurt());
        }

        /**
         * @param stage the match as it stood before the over, whose workload says how tired the bowler was
         */
        private void injure(Team bowling, Player bowler, MatchStage stage, Innings innings) {
            if (unfit.contains(bowler) || !setup.injuries().enabled()) {
                return;
            }
            // Counting the over just bowled, which is the effort that may have hurt them
            Workload.Tiredness tiredness = stage.workload().tiredness(bowler, innings.getOvers());
            if (!setup.injuries().injuredBowling(leaguePlayers.get(bowler), tiredness, injuryRandom)) {
                return;
            }
            if (Injuries.canSpareABowler(bowling, unfit)) {
                unfit.add(bowler);
                // Kept on the innings too, for its scorecard and commentary, though the captain asks this one
                innings.injure(bowler);
            }
        }
    }
}
