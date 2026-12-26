package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.engine.BallChanges;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.ConcussionReplacement;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NativeRules;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.PartnershipTally;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.SituationalBattingApproachChooser;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.Injuries;
import org.merrihurst.subtletungsten.league.cricket.PlayerRole;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes what the workload, the minds and the captain say before and during every over of simulated fixtures, for the
 * Rust port's tests to be checked against ({@code tests/full_captain.rs}). Run it with the directory to write to, and
 * how many fixtures of each format to play if it's for more than the goldens hold. A fixture is played again here from
 * its overs, and each question asked of the classes that read the whole match, which the port's followers must equal.
 * <p>
 * The lines of a log are described in {@code tests/full_captain.rs}, and a change to either's belongs in both.
 */
public final class NativeCaptainHarness {

    private static final PlayerRole[] ORDER = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.ALL_ROUNDER, PlayerRole.WICKETKEEPER, PlayerRole.SPINNER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.WICKETKEEPER,
            PlayerRole.PACE_BOWLER, PlayerRole.BATTER};

    private final StringBuilder log = new StringBuilder();
    private final Map<Player, Integer> ids = new HashMap<>();
    private List<Player> cast;
    private Captain captain;
    private long home;
    private MatchFitness fitness;
    /** Rough that only the captains see, as the balls' landings aren't in the log. */
    private Footmarks footmarks = Footmarks.NONE;
    private SplittableRandom made = new SplittableRandom(1);

    private NativeCaptainHarness() {
    }

    public static void main(String[] args) throws IOException {
        Path directory = Path.of(args[0]);
        Files.createDirectories(directory);
        int fixtures = args.length > 1 ? Integer.parseInt(args[1]) : 0;
        for (CompetitionFormat format : CricketFormats.ALL) {
            boolean multiDay = format.equals(CricketFormats.FOUR_DAY);
            int count = fixtures > 0 ? fixtures : 9;
            int files = multiDay ? 2 : 1;
            for (int file = 0; file < files; file++) {
                NativeCaptainHarness harness = new NativeCaptainHarness();
                for (int i = file; i < count; i += files) {
                    harness.fixture(format, i);
                }
                Files.writeString(directory.resolve("captain_" + format.name().toLowerCase()
                        + (files > 1 ? "_" + (file + 1) : "") + ".txt"), harness.log);
            }
        }
        // Fixtures of a longer run in which rules came up that seldom do: a forfeiture if it rains, spinners holding an
        // end with a new ball due, a new ball kept for the lights, a chase given up, and a hitter nearly sent in
        NativeCaptainHarness rare = new NativeCaptainHarness();
        for (int i : new int[]{28, 76, 55, 65}) {
            rare.fixture(CricketFormats.FOUR_DAY, i);
        }
        Files.writeString(directory.resolve("captain_four_day_rare.txt"), rare.log);
        rare = new NativeCaptainHarness();
        rare.fixture(CricketFormats.T20, 17);
        Files.writeString(directory.resolve("captain_t20_rare.txt"), rare.log);
        Files.writeString(directory.resolve("captain_rules.txt"), NativeRules.madeUp());
    }

    private void fixture(CompetitionFormat format, int index) {
        SplittableRandom random = new SplittableRandom(3100 + index);
        made = new SplittableRandom(4100 + index);
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        Category category = index % 3 == 2 ? Category.WOMEN : Category.MEN;
        Set<String> taken = new HashSet<>();
        int homeId = ClubIds.sideOf(1, category);
        int awayId = ClubIds.sideOf(2, category);
        // One side much the better in some, or nobody would ever lead by enough to declare or enforce anything
        Difficulty[] levels = Difficulty.values();
        FixtureSide homeSide = side(homeId, "Home", index % 5 == 1 ? 9 : 11, 70 + index % 4 * 6, players, taken, random)
                .withCaptaincy(levels[(index + 1) % 3]);
        FixtureSide awaySide = side(awayId, "Away", index % 5 == 3 ? 8 : 11, 70, players, taken, random)
                .withCaptaincy(levels[index / 3 % 3]);
        Fixture fixture = new Fixture(index + 1, 2000, 1, format,
                category == Category.WOMEN ? CountyPyramid.WOMEN_PREMIER : CountyPyramid.ONE, 0, homeId, awayId, false);
        Map<Integer, Double> tiredness = new HashMap<>();
        Map<Integer, Double> nerves = new HashMap<>();
        Map<Integer, Double> confidence = new HashMap<>();
        List<LeaguePlayer> playing = Stream.concat(homeSide.xi().stream(), awaySide.xi().stream()).toList();
        Map<String, Map<String, Dismissals>> history = new HashMap<>();
        for (LeaguePlayer player : playing) {
            if (random.nextInt(3) == 0) {
                tiredness.put(player.id(), random.nextDouble() * 30);
            }
            if (index % 2 == 0) {
                nerves.put(player.id(), random.nextDouble());
                confidence.put(player.id(), random.nextDouble() * 2 - 1);
            }
            for (LeaguePlayer other : playing) {
                if (index % 3 != 0 && random.nextInt(6) == 0) {
                    int times = 1 + random.nextInt(5);
                    history.computeIfAbsent(player.name(), _ -> new HashMap<>())
                            .put(other.name(), new Dismissals(times, random.nextInt(times + 1)));
                }
            }
        }
        FixtureSetup setup = FixtureSetup.of(fixture, homeSide, awaySide, PitchType.values()[index % 4],
                        FixtureSimulator.seedFor(78, index + 1))
                .withInjuries(index % 2 == 0 ? Injuries.withKnockRiskTimes(100) : Injuries.withOverRiskTimes(40))
                .withTiredness(tiredness).withNerves(nerves).withConfidence(confidence)
                .withHistory(new HeadToHead(history))
                .withGround(new MatchGround("Home", Boundary.REFERENCE,
                        index % 4 == 3 ? OptionalLong.empty() : OptionalLong.of(homeId)))
                .withDayNight(format.equals(CricketFormats.FOUR_DAY) && index % 2 == 1);
        Match played = new FixtureSimulator(new RainForecast()).simulate(setup).match();
        fitness = FixtureSimulator.fitnessOf(setup);
        home = homeId;
        Difficulty homeLevel = homeSide.captaincy();
        Difficulty awayLevel = awaySide.captaincy();
        captain = new RulebookCaptain().judging(t -> t.id() == homeId ? homeLevel : awayLevel);
        Match match = new Match(played.id(), ImmutableList.of(), played.playerTeam(), played.opposingTeam(),
                played.type(), played.toss(), played.weather(), played.surface()).withReserves(played.reserves())
                .withDayNight(played.dayNight()).withCategory(played.category()).withGround(setup.ground())
                .withFitness(fitness);
        begin(match, homeLevel, awayLevel);
        if (format.equals(CricketFormats.T20)) {
            superOver(match);
        }
        for (Innings then : played.inningses()) {
            match = replay(match, then);
        }
        if (!Objects.equals(match.result(), played.result())) {
            throw new IllegalStateException("Fixture " + index + " was played again differently");
        }
        log.append("E\n");
    }

    /** How each side's first three would start a super over, setting a target and then chasing some. */
    private void superOver(Match match) {
        Workload workload = Workload.freshAtStartOf(MatchType.SUPER_OVER);
        for (Team batting : List.of(match.playerTeam(), match.opposingTeam())) {
            List<Player> three = batting.players().subList(0, 3);
            Team bowling = match.opponentOf(batting);
            PartOver stopped = new PartOver(bowling.players().getLast(), ImmutableList.of(
                    new BallResult(1, false, three.get(0), null, null, null, three.get(1), false, null)),
                    three.get(1), three.get(0));
            for (int target : new int[]{0, 5, 12, 25}) {
                Innings innings = new Innings(bowling, batting, _ -> false, MatchType.SUPER_OVER)
                        .limitedTo(3, Set.of());
                if (target > 0) {
                    innings.setRunsToWin(target);
                }
                log.append("X ").append(batting.id()).append(' ').append(target).append(' ')
                        .append(new SituationalBattingApproachChooser().choose(innings, 0).ordinal()).append(' ')
                        .append(minds(match, innings, null, workload)).append(' ')
                        .append(minds(match, innings, stopped, workload)).append('\n');
            }
        }
    }

    private static FixtureSide side(int clubId, String name, int size, int rating, PlayerGenerator players,
                                    Set<String> taken, SplittableRandom random) {
        List<LeaguePlayer> squad = new ArrayList<>();
        for (int i = 0; i < ORDER.length; i++) {
            squad.add(players.generate(clubId * 100 + i,
                    new PlayerBrief(ORDER[i], Nationality.ENGLISH, Region.SOUTH, 28, rating), taken, random));
        }
        return new FixtureSide(clubId, name, squad.subList(0, size), null, squad.subList(11, 14));
    }

    private Match replay(Match before, Innings then) {
        Team batting = before.asItStands(before.playerTeam().equals(then.getBattingTeam()) ? before.playerTeam()
                : before.opposingTeam());
        Team bowling = before.asItStands(before.opponentOf(batting));
        Innings innings = new Innings(bowling, batting, _ -> false, before.type())
                .withSubstitutes(before.reservesLeft(bowling)).offerRollers().comingAfter(before);
        before.injured().stream().filter(bowling.players()::contains).forEach(innings::injure);
        if (before.isFinalInningsNext()) {
            innings.setRunsToWin(before.type().isMultiDay()
                    ? before.runsFor(bowling) - before.runsFor(batting) + 1 : before.target());
        }
        innings.setMaxOvers(before.maxOversForNextInnings());
        if (then.isForfeited()) {
            innings.forfeit();
        }
        if (before.type().isMultiDay() && before.inningses().size() == 2) {
            rainedOn(before);
        }
        // Whether each side would forfeit, asked before the innings as the simulator asks it
        boolean follow = before.isFollowOnAvailable();
        String forfeits = bit(captain.forfeits(before, before.playerTeam()))
                + bit(captain.forfeits(before, before.opposingTeam()));
        Function<ImmutableList<Over>, Boolean> declare = captain.declare(before, batting);
        log.append("I ").append(batting.id()).append(' ').append(bit(then.isForfeited())).append(' ')
                .append(forfeits).append(' ')
                .append(follow ? bit(captain.followOn(before).enforce()) + "/" + NativeRules.followOn(before) : "-")
                .append('\n');
        Match match = before.withInnings(innings);
        List<Over> overs = then.getOvers();
        PartnershipTally tally = new PartnershipTally();
        Workload workload = Workload.of(match);
        for (int i = 0; i < overs.size(); i++) {
            Over over = overs.get(i);
            if (i % 5 == 0) {
                roughen();
            }
            for (Rolled rolled : then.getRollings()) {
                if (rolled.over() == i) {
                    log.append("R ").append(captain.chooseRoller(match).ordinal()).append(' ')
                            .append(rolled.roller().ordinal()).append('\n');
                    innings.roll(rolled.roller(), rolled.elapsed());
                }
            }
            before(match, innings, workload);
            log.append("O ").append(id(over.bowler())).append(' ').append(id(over.nextOverStriker())).append(' ')
                    .append(id(over.nextOverNonStriker()));
            over.ballResults().forEach(b -> log.append(' ').append(ball(b)));
            log.append('\n');
            during(match, innings, workload, over);
            innings.addOver(over);
            over.ballResults().forEach(tally::add);
            log.append("A ").append(innings.canDeclare() ? bit(declare.apply(innings.getOvers())) : "-");
            if (then.isDeclared() && i == overs.size() - 1) {
                innings.declare();
                log.append(" 1");
            } else {
                log.append(" 0");
            }
            if (match.type().isMultiDay()) {
                innings.cutShort(match.oversAvailableToLatestInnings());
            }
            match.applyRain();
            boolean last = overs.subList(i + 1, overs.size()).stream().noneMatch(o -> o.bowler().equals(over.bowler()));
            if (last && then.getUnfit().contains(over.bowler()) && !innings.getUnfit().contains(over.bowler())) {
                innings.injure(over.bowler());
                log.append(" 1\n");
            } else {
                log.append(" 0\n");
            }
        }
        if (innings.getRuns() != then.getRuns() || innings.getMaxOvers() != then.getMaxOvers()
                || !innings.getUnfit().equals(then.getUnfit())) {
            throw new IllegalStateException("An innings was played again differently");
        }
        log.append("S");
        tally.stands().forEach(s -> log.append(' ').append(s.wicket()).append(',').append(id(s.first())).append(',')
                .append(id(s.second())).append(',').append(s.runs()).append(',').append(bit(s.unbroken())));
        log.append('\n');
        return match;
    }

    /**
     * Whether each side would forfeit the third innings had rain taken this much of the time left, as a fixture hardly
     * ever has a side far enough ahead with so little of it.
     */
    private void rainedOn(Match match) {
        int elapsed = match.oversElapsed();
        MatchWeather weather = match.weather();
        int left = match.maxOversForNextInnings();
        for (int overs = 10; overs < left; overs += 10) {
            List<Stoppage> stoppages = new ArrayList<>(weather.stoppages().stream()
                    .filter(s -> s.end() <= elapsed).toList());
            stoppages.add(new Stoppage(Stoppage.Cause.RAIN, elapsed, overs));
            Match shorter = new Match(match.id(), match.inningses(), match.playerTeam(), match.opposingTeam(),
                    match.type(), match.toss(), new MatchWeather(weather.skies(), weather.dew(), stoppages,
                    weather.badLight(), weather.winds()), match.surface()).withDayNight(match.dayNight());
            log.append("F ").append(elapsed).append(' ').append(overs).append(' ')
                    .append(bit(captain.forfeits(shorter, shorter.playerTeam())))
                    .append(bit(captain.forfeits(shorter, shorter.opposingTeam()))).append('\n');
        }
    }

    /** New rough at each end, some of it too shallow to see. */
    private void roughen() {
        List<Footmarks.Rough> patches = new ArrayList<>();
        for (int i = made.nextInt(5); i > 0; i--) {
            patches.add(new Footmarks.Rough(End.values()[made.nextInt(2)],
                    new PitchSpot(2 + made.nextDouble() * 4, made.nextDouble() * 160 - 80), made.nextDouble() * 0.6));
        }
        footmarks = new Footmarks(patches);
        log.append("G").append(patches.stream().map(r -> " " + r.end().ordinal() + ":" + bits(r.centre().fromStumpsM())
                + ":" + bits(r.centre().lineCm()) + ":" + bits(r.depth())).collect(Collectors.joining())).append('\n');
    }

    /** The stage without what the balls' landings, which aren't in the log, have shown of the pitch. */
    private MatchStage stage(Match match, Workload workload) {
        return MatchStage.of(match, workload).withFootmarks(footmarks).withPatches(List.of());
    }

    /** Everything asked before an over: the workload, the captain's choices and the minds. */
    private void before(Match match, Innings innings, Workload workload) {
        MatchStage stage = stage(match, workload);
        int bowled = innings.getOvers().size();
        Hash tired = new Hash();
        for (Player bowler : innings.getBowlingTeam().players()) {
            Workload.Tiredness now = workload.tiredness(bowler, innings.getOvers());
            tired.add(now.spell()).add(now.workload()).add(workload.ratingCost(bowler, innings.getOvers()));
        }
        tired.add(workload.oversBeforeLatestBreak(bowled));
        int lead = match.leadOf(innings.getBattingTeam());
        NewBallRule.BallInUse ball = captain.takeNewBall(innings);
        captain.instructBatters(innings, lead);
        log.append("Q ").append(tired).append(' ').append(lead).append(' ')
                .append(new SituationalBattingApproachChooser().choose(innings, lead).ordinal())
                .append(innings.getAggression(innings.getBattingTeam().players().getFirst()).ordinal()).append(' ')
                .append(ball.age()).append('/').append(ball.earlierBalls()).append('/')
                .append(NativeRules.ballAge(match.type(), innings.getOvers())).append('/')
                .append(BallChanges.ageInPlay(match.type(), innings.getOvers(), ball.age())).append(' ')
                .append(id(captain.chooseBowler(innings, stage))).append('/')
                .append(id(new BasedOnPreviousSpellBowlerChooser().choose(innings.getBowlingTeam(),
                        innings.getOvers(), innings.getMaxOversPerBowler(), stage,
                        List.copyOf(innings.battersAtTheCrease()), innings.getUnfit(), -1))).append(' ')
                .append(minds(match, innings, null, workload)).append(' ')
                .append(juncture(Captaincy.juncture(innings, null))).append(' ')
                .append(match.type().isMultiDay() ? "" + captain.chooseRoller(match).ordinal() : "-").append(' ')
                .append(NativeRules.evening(match, match.oversElapsed())).append(' ')
                .append(field(innings, PartOver.start(innings.getBowlingTeam().players().getLast(),
                        innings.nextStriker(), innings.nextNonStriker()), stage)).append('\n');
    }

    /** Everything asked with an over stopped: once part way through it, and after each wicket. */
    private void during(Match match, Innings innings, Workload workload, Over over) {
        List<BallResult> balls = over.ballResults();
        List<Integer> stops = new ArrayList<>();
        for (int i = 0; i < balls.size(); i++) {
            if (balls.get(i).wicket() && i < balls.size() - 1 || i == balls.size() / 2 && made.nextInt(3) == 0) {
                stops.add(i + 1);
            }
        }
        for (int stop : stops) {
            BallResult latest = balls.get(stop - 1);
            Player out = latest.wicket() ? latest.dismissed() : null;
            Player striker = latest.batter().equals(out) ? null : latest.batter();
            Player partner = latest.nonStriker() == null || latest.nonStriker().equals(out) ? null : latest.nonStriker();
            PartOver stopped = new PartOver(over.bowler(), ImmutableList.copyOf(balls.subList(0, stop)), striker,
                    partner);
            // As InningsCalculator does once a replacement comes on, or the side wouldn't have them
            boolean replaced = stopped.balls().stream()
                    .anyMatch(b -> b.retired() != null && b.retired().replacement() != null);
            innings.setPartOver(replaced ? stopped : null);
            boolean waiting = out != null && !innings.yetToBat(stopped).isEmpty();
            Captaincy.Juncture juncture = Captaincy.juncture(innings, stopped);
            int doubt = 40 + made.nextInt(60);
            int left = made.nextInt(4);
            boolean lastWicket = made.nextInt(6) == 0;
            log.append("D ").append(stop).append(' ').append(id(striker)).append(' ').append(id(partner)).append(' ')
                    .append(minds(match, innings, stopped, workload)).append(' ').append(juncture(juncture)).append(' ')
                    .append(waiting ? id(made(captain.nextBatter(innings, stopped, workload))) : "-").append(' ')
                    .append(doubt).append('/').append(left).append('/').append(bit(lastWicket)).append(' ')
                    .append(review(innings.getBattingTeam(), doubt, left, lastWicket, juncture))
                    .append(review(innings.getBowlingTeam(), doubt, left, lastWicket, juncture)).append(' ')
                    .append(striker == null || partner == null ? "-"
                            : field(innings, stopped, stage(match, workload)))
                    .append('\n');
            innings.setPartOver(null);
        }
    }

    /** The field the captain sets for an over with a batter at both ends, as none is set until there is. */
    private String field(Innings innings, PartOver current, MatchStage stage) {
        captain.setField(innings, current, stage);
        FieldSetting setting = innings.getField().orElseThrow();
        Hash hash = new Hash();
        setting.field().positions().forEach(p -> hash.add(p.ordinal()));
        return hash.add(setting.preset() == null ? -1 : setting.preset().ordinal())
                .add(setting.adjusted() ? 1 : 0).toString();
    }

    private String review(Team side, int doubt, int left, boolean lastWicket, Captaincy.Juncture juncture) {
        return bit(made(captain.review(side, Appeal.pending(WicketType.LBW, null, true, true, doubt), left, lastWicket,
                juncture)));
    }

    private static <T> T made(Decision<T> decision) {
        return ((Decision.Made<T>) decision).choice();
    }

    private String minds(Match match, Innings innings, PartOver current, Workload workload) {
        MatchMinds minds = MatchMinds.of(innings, current, workload, captain, captain, match.ground().homeTeamId(),
                fitness.nerves(), fitness.confidence(), fitness.history(), null);
        Hash hash = new Hash();
        for (SideMinds side : List.of(minds.batting(), minds.bowling())) {
            for (Player player : side.team().players()) {
                PlayerMind mind = side.mind(player);
                BatterState state = state(mind);
                hash.add(mind.intent().ordinal()).add(mind.fatigue()).add(mind.bowlingRatingLost()).add(mind.nerves())
                        .add(mind.confidence()).add(mind.lift()).add(mind.roleFit()).add(state.balls)
                        .add(state.sinceBreak).add(state.runs).add(mind.bowledLately().packed())
                        .add(mind.pressure().dotBalls()).add(mind.pressure().partnershipBalls())
                        .add(mind.pressure().quickWickets());
                hash.add(mind.farm(player.equals(side.team().players().getFirst())
                                ? side.team().players().getLast() : side.team().players().getFirst(), 2,
                        innings.getRunsToWin() == null ? OptionalInt.empty()
                                : OptionalInt.of(innings.getRunsToWin() - innings.getRuns())).ordinal());
            }
        }
        return hash.toString();
    }

    private record BatterState(int balls, int sinceBreak, int runs) {
    }

    private static BatterState state(PlayerMind mind) {
        return new BatterState(mind.batterState().ballsFaced(), mind.batterState().ballsSinceBreak(),
                mind.batterState().runs());
    }

    private static String juncture(Captaincy.Juncture juncture) {
        return bit(juncture.critical()) + Long.toHexString(juncture.situation());
    }

    private void begin(Match match, Difficulty homeLevel, Difficulty awayLevel) {
        ids.clear();
        cast = Stream.of(match.playerTeam().players(), match.opposingTeam().players(),
                match.reserves().of(match.playerTeam()), match.reserves().of(match.opposingTeam()))
                .flatMap(List::stream).toList();
        cast.forEach(p -> ids.put(p, ids.size()));
        MatchType type = match.type();
        log.append("M ").append(type.tempo().ordinal()).append(' ').append(type.maxOvers()).append(' ')
                .append(type.ballsPerOver()).append(' ').append(type.powerplayOvers()).append(' ')
                .append(type.maxInningsesPerTeam()).append(' ').append(type.days()).append(' ')
                .append(type.oversPerDay()).append(' ').append(type.fewestOvers()).append(' ')
                .append(type.followOnLead()).append(' ').append(bit(match.dayNight())).append(' ')
                .append(match.category().ordinal()).append(' ').append(homeLevel.ordinal()).append(' ')
                .append(awayLevel.ordinal()).append(' ')
                .append(match.ground().homeTeamId().isPresent() ? "" + home : "-").append(' ').append(match.id())
                .append('\n');
        cast.forEach(this::player);
        for (Team team : List.of(match.playerTeam(), match.opposingTeam())) {
            log.append("T ").append(team.id()).append(' ').append(list(team.players())).append(' ')
                    .append(id(team.wicketkeeper())).append(' ').append(id(team.captain())).append(' ')
                    .append(list(match.reserves().of(team))).append('\n');
        }
        MatchWeather weather = match.weather();
        log.append("W ").append(weather.skies().stream().map(s -> "" + s.ordinal()).collect(Collectors.joining(",")))
                .append(' ').append(bit(weather.dew())).append(' ')
                .append(or(weather.stoppages().stream().map(s -> s.cause().ordinal() + ":" + s.from() + ":" + s.overs())
                        .collect(Collectors.joining(",")))).append(' ').append(bits(weather.badLight())).append(' ')
                .append(or(weather.winds().stream().map(w -> bits(w.mph()) + ":" + w.towards())
                        .collect(Collectors.joining(",")))).append('\n');
        log.append("K ").append(match.surface().type().ordinal());
        for (PitchFeature feature : match.surface().features()) {
            PitchArea area = feature.area();
            log.append(' ').append(feature instanceof PitchFeature.Crack ? 0
                            : feature instanceof PitchFeature.LowPatch ? 1 : 2).append(':')
                    .append(feature.end().ordinal()).append(':').append(bits(area.centre().fromStumpsM())).append(':')
                    .append(bits(area.centre().lineCm())).append(':').append(bits(area.lengthM())).append(':')
                    .append(bits(area.widthCm()));
        }
        log.append('\n');
        log.append("H ").append(or(fitness.history().byBatter().entrySet().stream()
                .flatMap(b -> b.getValue().entrySet().stream().map(w -> number(b.getKey()) + ":" + number(w.getKey())
                        + ":" + w.getValue().times() + ":" + w.getValue().atStumps())).sorted()
                .collect(Collectors.joining(",")))).append('\n');
        // What each side would do on winning the toss, and who'd come on for each player concussed
        log.append("V ").append(bit(captain.batFirst(match, match.playerTeam())))
                .append(bit(captain.batFirst(match, match.opposingTeam()))).append(' ');
        for (Team team : List.of(match.playerTeam(), match.opposingTeam())) {
            log.append(team.players().stream().map(p -> id(ConcussionReplacement.likeForLike(team, p,
                    match.reserves().of(team)))).collect(Collectors.joining(","))).append(' ');
        }
        log.append('\n');
    }

    private void player(Player p) {
        BattingAttributes b = p.battingAttributes();
        BowlingAttributes w = p.bowlingAttributes();
        log.append("P ");
        for (int value : new int[]{p.wicketkeeper() ? 1 : 0, p.form(), p.captaincy().management(),
                p.captaincy().tactics(), p.preference().none() ? -1 : p.preference().role().ordinal(),
                p.preference().strength(), b.overallRating(), b.seamAbility(), b.spinAbility(), b.aggressiveAbility(),
                b.defensiveAbility(), b.hand().ordinal(), b.runningAbility(), b.powerAbility(), b.shortBallAbility(), b.composure(),
                w.overallRating(), w.arm().ordinal(), w.style().ordinal(), w.speedInMph(), w.accuracy(), w.movement(),
                w.stamina(), w.death(), w.swing(), w.seam(), w.bounce(), w.flight(), w.composure(), w.variation()}) {
            log.append(value).append(' ');
        }
        String name = p.name();
        log.append(bits(fitness.carried().getOrDefault(name, 0.0))).append(' ')
                .append(bits(fitness.nerves().getOrDefault(name, 0.0))).append(' ')
                .append(bits(fitness.confidence().getOrDefault(name, 0.0))).append(' ').append(name).append('\n');
    }

    private int number(String name) {
        return cast.stream().filter(p -> p.name().equals(name)).map(ids::get).findFirst().orElseThrow();
    }

    /** Runs, batter and non-striker, and then whatever else the captains and minds go by, each after a letter. */
    private String ball(BallResult ball) {
        StringBuilder text = new StringBuilder().append(ball.runs()).append(',').append(id(ball.batter())).append(',')
                .append(id(ball.nonStriker()));
        if (ball.wicket()) {
            text.append(",w").append(ball.wicketType().ordinal());
        }
        if (ball.nonStrikerOut()) {
            text.append(",n");
        }
        if (ball.extra() != null) {
            text.append(",x").append(ball.extra().ordinal());
        }
        if (ball.trajectory() != null && ball.trajectory().variation().kind() != Variation.Kind.STOCK) {
            text.append(",v").append(ball.trajectory().variation().kind().ordinal());
        }
        // An orthodox shot shapes no captain's or mind's choice
        if (ball.shot() != null && ball.shot().kind() != ShotKind.ORTHODOX) {
            text.append(",s").append(ball.shot().kind().ordinal()).append(':').append(ball.shot().angle())
                    .append(':').append(ball.shot().reach());
        }
        if (ball.retired() != null) {
            text.append(",h").append(ball.retired().injury().ordinal()).append(':')
                    .append(id(ball.retired().replacement()));
        }
        if (ball.fumble() != null) {
            text.append(",u").append(ball.fumble().kind().ordinal()).append(':').append(id(ball.fumble().fielder()))
                    .append(':').append(ball.fumble().runs());
        }
        if (ball.rareCall() != null) {
            text.append(",c").append(ball.rareCall().ordinal());
        }
        return text.toString();
    }

    private String id(Player player) {
        return player == null ? "-" : "" + Objects.requireNonNull(ids.get(player), player.name());
    }

    private String list(List<Player> players) {
        return or(players.stream().map(this::id).collect(Collectors.joining(",")));
    }

    private static String or(String text) {
        return text.isEmpty() ? "-" : text;
    }

    private static String bit(boolean set) {
        return set ? "1" : "0";
    }

    private static String bits(double value) {
        return Long.toHexString(Double.doubleToRawLongBits(value));
    }

    /**
     * One short number for many, as only whether they're all the same matters until they aren't: with
     * {@code -Dtrace=true} it's the numbers themselves.
     */
    private static final class Hash {
        private static final boolean TRACE = Boolean.getBoolean("trace");
        private final StringBuilder trace = new StringBuilder();
        private long hash = 0xcbf29ce484222325L;

        private Hash add(long value) {
            if (TRACE) {
                trace.append(Long.toHexString(value)).append(',');
            }
            hash = (hash ^ value) * 0x100000001b3L;
            hash ^= hash >>> 29;
            return this;
        }

        private Hash add(double value) {
            return add(Double.doubleToRawLongBits(value));
        }

        @Override
        public String toString() {
            return TRACE ? trace.toString() : Long.toHexString(hash >>> 32);
        }
    }
}
