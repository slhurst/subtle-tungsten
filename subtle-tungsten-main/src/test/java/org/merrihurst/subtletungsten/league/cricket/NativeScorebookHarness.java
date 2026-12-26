package org.merrihurst.subtletungsten.league.cricket;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.engine.OverRate;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.RandomMatch;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.FreeHit;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.RainRule;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Writes what a scorebook and its match say after every over, for the Rust port's tests to be checked against
 * ({@code tests/full_scorebook.rs}). Run it with the directory to write to, and how many random matches and fixtures of
 * each format to play if it's for more than the goldens hold. A file is a log: what was done, a line at a
 * time, each followed by whatever has changed in what the methods say.
 * <p>
 * Random matches, which stop for every decision, have the wildest scorebooks; simulated fixtures have the captains,
 * rollers, evenings and rain a career's have. A fixture is played again here from its overs, as nothing sees inside it
 * while it's simulated, and must come out the same.
 */
public final class NativeScorebookHarness {

    private static final PlayerRole[] ORDER = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.ALL_ROUNDER, PlayerRole.WICKETKEEPER, PlayerRole.SPINNER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.WICKETKEEPER,
            PlayerRole.PACE_BOWLER, PlayerRole.BATTER};

    private final StringBuilder log = new StringBuilder();
    private final Map<Player, Integer> ids = new HashMap<>();
    private Map<String, String> said = new HashMap<>();

    private NativeScorebookHarness() {
    }

    public static void main(String[] args) throws IOException {
        Path directory = Path.of(args[0]);
        Files.createDirectories(directory);
        int matches = args.length > 1 ? Integer.parseInt(args[1]) : 22;
        int fixtures = args.length > 2 ? Integer.parseInt(args[2]) : 0;
        for (int file = 1; file <= 2; file++) {
            NativeScorebookHarness harness = new NativeScorebookHarness();
            for (int seed = file; seed <= matches; seed += 2) {
                harness.random(seed);
            }
            if (file == 1) {
                // One that rain leaves without a result
                harness.random(299);
            }
            Files.writeString(directory.resolve("scorebook_random_" + file + ".txt"), harness.log);
        }
        for (CompetitionFormat format : CricketFormats.ALL) {
            NativeScorebookHarness harness = new NativeScorebookHarness();
            for (int i = 0; i < (fixtures > 0 ? fixtures : format.equals(CricketFormats.FOUR_DAY) ? 3 : 10);
                 i++) {
                harness.fixture(format, i);
            }
            Files.writeString(directory.resolve("scorebook_" + format.name().toLowerCase() + ".txt"), harness.log);
        }
        Files.writeString(directory.resolve("scorebook_rules.txt"), rules());
    }

    private void random(int seed) {
        RandomMatch random = new RandomMatch(seed);
        begin(random.match());
        int inningses = 0;
        int overs = 0;
        int changes = 0;
        Set<Player> unfit = Set.of();
        while (true) {
            Innings before = random.match().getLatestInnings();
            PartOver partBefore = before == null ? null : before.getPartOver();
            boolean declaredBefore = before != null && before.isDeclared();
            if (!random.step()) {
                break;
            }
            Match match = random.match();
            Innings innings = match.getLatestInnings();
            if (match.inningses().size() > inningses) {
                inningses++;
                overs = 0;
                changes = 0;
                unfit = innings.getUnfit();
                innings(innings);
            } else {
                boolean overDone = innings.getOvers().size() > overs;
                List<BallResult> balls = overDone ? innings.getOvers().getLast().ballResults()
                        : innings.getPartOver() == null ? List.of() : innings.getPartOver().balls();
                int bowled = innings.ballsBowled(innings.getPartOver()) - balls.size();
                Player bowler = overDone ? innings.getOvers().getLast().bowler()
                        : innings.getPartOver() == null ? null : innings.getPartOver().bowler();
                // Fields set part way through an over are told before it's added, by how many of its balls came first
                for (FieldChange change : innings.getFieldChanges().subList(changes, innings.getFieldChanges().size())) {
                    field(change, bowler, balls.subList(0, change.ball() - bowled));
                }
                changes = innings.getFieldChanges().size();
                if (overDone) {
                    over(innings.getOvers().getLast());
                    tallies(balls);
                    overs++;
                } else if (innings.isDeclared() && !declaredBefore) {
                    log.append("D\n");
                } else if (innings.getPartOver() != partBefore) {
                    partOver(match, innings);
                }
                for (Player hurt : innings.getUnfit()) {
                    if (!unfit.contains(hurt)) {
                        log.append("J ").append(id(hurt)).append('\n');
                    }
                }
                unfit = innings.getUnfit();
                if (overDone) {
                    log.append("W\n");
                }
            }
            check(match);
        }
        end(random.match());
    }

    private void fixture(CompetitionFormat format, int index) {
        SplittableRandom random = new SplittableRandom(900 + index);
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        Category category = index % 3 == 2 ? Category.WOMEN : Category.MEN;
        Set<String> taken = new HashSet<>();
        int home = ClubIds.sideOf(1, category);
        int away = ClubIds.sideOf(2, category);
        FixtureSide homeSide = side(home, "Home", index % 4 == 1 ? 9 : 11, players, taken, random);
        FixtureSide awaySide = side(away, "Away", index % 4 == 3 ? 8 : 11, players, taken, random);
        Fixture fixture = new Fixture(index + 1, 2000, 1, format,
                category == Category.WOMEN ? CountyPyramid.WOMEN_PREMIER : CountyPyramid.ONE, 0, home, away, false);
        FixtureSetup setup = FixtureSetup.of(fixture, homeSide, awaySide, PitchType.values()[index % 4],
                        FixtureSimulator.seedFor(77, index + 1))
                .withInjuries(index % 2 == 0 ? Injuries.withKnockRiskTimes(150) : Injuries.withOverRiskTimes(60))
                .withDayNight(format.equals(CricketFormats.FOUR_DAY) && index % 2 == 1);
        Match played = new FixtureSimulator(new RainForecast()).simulate(setup).match();
        Match match = new Match(played.id(), ImmutableList.of(), played.playerTeam(), played.opposingTeam(),
                played.type(), played.toss(), played.weather(), played.surface()).withReserves(played.reserves())
                .withDayNight(played.dayNight()).withCategory(played.category());
        begin(match);
        for (Innings then : played.inningses()) {
            match = replay(match, then);
        }
        if (!Objects.equals(match.result(), played.result())
                || match.oversElapsed() != played.oversElapsed() || !match.injured().equals(played.injured())) {
            throw new IllegalStateException("Fixture " + index + " was played again differently: " + match.result()
                    + " for " + played.result());
        }
        end(match);
    }

    /**
     * Plays an innings of a simulated fixture again from its overs, as {@code FixtureSimulator.Game} did.
     */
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
        Match match = before.withInnings(innings);
        innings(innings);
        check(match);
        List<Over> overs = then.getOvers();
        int bowled = 0;
        for (int i = 0; i < overs.size(); i++) {
            Over over = overs.get(i);
            for (Rolled rolled : then.getRollings()) {
                if (rolled.over() == i) {
                    innings.roll(rolled.roller(), rolled.elapsed());
                    log.append("R ").append(rolled.roller().ordinal()).append(' ').append(rolled.elapsed()).append('\n');
                    check(match);
                }
            }
            // A field set after an over's last ball is the next over's, unless there isn't one
            int upTo = bowled + over.ballResults().size() + (i == overs.size() - 1 ? 1 : 0);
            for (FieldChange change : then.getFieldChanges()) {
                if (change.ball() >= bowled && change.ball() < upTo) {
                    List<BallResult> sofar = over.ballResults().subList(0, change.ball() - bowled);
                    innings.setField(change.setting(), new PartOver(over.bowler(), ImmutableList.copyOf(sofar),
                            null, null));
                    field(change, over.bowler(), sofar);
                }
            }
            bowled += over.ballResults().size();
            innings.addOver(over);
            over(over);
            if (then.isDeclared() && i == overs.size() - 1) {
                innings.declare();
                log.append("D\n");
            }
            if (match.type().isMultiDay()) {
                innings.cutShort(match.oversAvailableToLatestInnings());
            }
            match.applyRain();
            boolean last = overs.subList(i + 1, overs.size()).stream().noneMatch(o -> o.bowler().equals(over.bowler()));
            if (last && then.getUnfit().contains(over.bowler()) && !innings.getUnfit().contains(over.bowler())) {
                innings.injure(over.bowler());
                log.append("J ").append(id(over.bowler())).append('\n');
            }
            log.append("W\n");
            check(match);
        }
        if (innings.getStatus() != InningsStatus.COMPLETE || innings.getRuns() != then.getRuns()
                || innings.getMaxOvers() != then.getMaxOvers()
                || !Objects.equals(innings.getRunsToWin(), then.getRunsToWin())
                || !innings.getFieldChanges().equals(then.getFieldChanges())
                || !innings.getUnfit().equals(then.getUnfit())) {
            throw new IllegalStateException("An innings was played again differently: " + innings.getStatus() + " "
                    + innings.getRuns() + "/" + innings.getMaxOvers() + "/" + innings.getRunsToWin() + "/"
                    + innings.getUnfit().size() + "/" + innings.getFieldChanges().size() + " for " + then.getRuns()
                    + "/" + then.getMaxOvers() + "/" + then.getRunsToWin() + "/" + then.getUnfit().size() + "/"
                    + then.getFieldChanges().size());
        }
        return match;
    }

    private static FixtureSide side(int clubId, String name, int size, PlayerGenerator players, Set<String> taken,
                                    SplittableRandom random) {
        List<LeaguePlayer> squad = new ArrayList<>();
        for (int i = 0; i < ORDER.length; i++) {
            squad.add(players.generate(clubId * 100 + i,
                    new PlayerBrief(ORDER[i], Nationality.ENGLISH, Region.SOUTH, 28, 70), taken, random));
        }
        return new FixtureSide(clubId, name, squad.subList(0, size), null, squad.subList(11, 14));
    }

    private void begin(Match match) {
        ids.clear();
        said = new HashMap<>();
        Reserves reserves = match.reserves();
        Stream.of(match.playerTeam().players(), match.opposingTeam().players(), reserves.of(match.playerTeam()),
                reserves.of(match.opposingTeam())).flatMap(List::stream).forEach(p -> ids.put(p, ids.size()));
        MatchType type = match.type();
        log.append("M ").append(type.tempo().ordinal()).append(' ').append(type.maxOvers()).append(' ')
                .append(type.ballsPerOver()).append(' ').append(type.powerplayOvers()).append(' ')
                .append(type.maxInningsesPerTeam()).append(' ').append(type.days()).append(' ')
                .append(type.oversPerDay()).append(' ').append(type.fewestOvers()).append(' ')
                .append(type.followOnLead()).append(' ').append(bit(match.dayNight())).append(' ')
                .append(match.category().ordinal()).append('\n');
        ids.entrySet().stream().sorted(Map.Entry.comparingByValue()).map(Map.Entry::getKey).forEach(p -> log
                .append("P ").append(bit(p.wicketkeeper())).append(' ')
                .append(p.battingAttributes().overallRating()).append(' ').append(p.battingAttributes().composure())
                .append(' ').append(p.captaincy().management()).append(' ').append(p.captaincy().tactics()).append(' ')
                .append(p.bowlingAttributes().style().ordinal()).append('\n'));
        for (Team team : List.of(match.playerTeam(), match.opposingTeam())) {
            log.append("T ").append(team.id()).append(' ').append(team.name()).append(' ').append(team(team))
                    .append(' ').append(list(reserves.of(team))).append('\n');
        }
        MatchWeather weather = match.weather();
        log.append("A ").append(weather.skies().stream().map(s -> "" + s.ordinal()).collect(Collectors.joining(",")))
                .append(' ').append(bit(weather.dew())).append(' ')
                .append(or(weather.stoppages().stream().map(s -> s.cause().ordinal() + ":" + s.from() + ":" + s.overs())
                        .collect(Collectors.joining(",")))).append(' ').append(bits(weather.badLight())).append(' ')
                .append(or(weather.winds().stream().map(NativeScorebookHarness::wind)
                        .collect(Collectors.joining(",")))).append('\n');
        log.append("S ").append(match.surface().type().ordinal());
        for (PitchFeature feature : match.surface().features()) {
            PitchArea area = feature.area();
            log.append(' ').append(switch (feature) {
                case PitchFeature.Crack _ -> 0;
                case PitchFeature.LowPatch _ -> 1;
                case PitchFeature.HighSpot _ -> 2;
            }).append(':').append(feature.end().ordinal()).append(':').append(bits(area.centre().fromStumpsM()))
                    .append(':').append(bits(area.centre().lineCm())).append(':').append(bits(area.lengthM()))
                    .append(':').append(bits(area.widthCm()));
        }
        log.append('\n');
        check(match);
    }

    private void end(Match match) {
        for (Innings innings : match.inningses()) {
            int overs = innings.getOvers().size();
            for (int at : new int[]{0, overs / 3, overs}) {
                copy(match, innings, at, null);
            }
            for (int at : new int[]{overs / 2, overs - 1}) {
                // As a win chance's position is part way through an over, once a ball of it has been bowled
                if (at >= 0 && at < overs && innings.getOvers().get(at).ballResults().size() > 1) {
                    Over over = innings.getOvers().get(at);
                    int bowled = at == overs - 1 ? over.ballResults().size() - 1 : (over.ballResults().size() + 1) / 2;
                    BallResult next = over.ballResults().get(bowled);
                    copy(match, innings, at, new PartOver(over.bowler(), over.ballResults().subList(0, bowled),
                            next.batter(), next.nonStriker()));
                }
            }
        }
        log.append("E\n");
    }

    /** What a copy says, which is of the balls before {@code part}'s next where there's a part-over. */
    private void copy(Match match, Innings innings, int overs, PartOver part) {
        Map<String, String> copy = new LinkedHashMap<>();
        describe(copy, innings.copyAt(overs, part, _ -> false));
        log.append("C ").append(match.inningses().indexOf(innings)).append(' ').append(overs)
                .append(part == null ? "" : ":" + part.balls().size());
        copy.forEach((key, value) -> log.append(' ').append(key).append('=').append(value));
        log.append('\n');
    }

    private void innings(Innings innings) {
        log.append("I ").append(innings.getBattingTeam().id()).append(' ').append(bit(innings.isForfeited()))
                .append(' ').append(bit(innings.isRollable())).append('\n');
    }

    private void field(FieldChange change, Player bowler, List<BallResult> sofar) {
        FieldSetting setting = change.setting();
        log.append("F ").append(id(bowler)).append(' ').append(positions(setting.field())).append(' ')
                .append(setting.preset() == null ? "-" : "" + setting.preset().ordinal()).append(' ')
                .append(bit(setting.adjusted())).append(balls(sofar)).append('\n');
    }

    private void over(Over over) {
        log.append("O ").append(id(over.bowler())).append(' ').append(id(over.nextOverStriker())).append(' ')
                .append(id(over.nextOverNonStriker())).append(balls(over.ballResults())).append('\n');
    }

    private void partOver(Match match, Innings innings) {
        PartOver part = innings.getPartOver();
        log.append("U ").append(part(part)).append('\n');
        tallies(part.balls());
        if (part.awaitingReview() || part.awaitingReplacement() != null) {
            // The innings as it is, whose own over is waiting
            copy(match, innings, innings.getOvers().size(), part);
        }
        if (part.awaitingReview()) {
            log.append("V ").append(part(part.decideReview(true))).append('\n');
            log.append("X ").append(part(part.decideReview(false))).append('\n');
        }
        List<Player> bench = innings.bench(match.reservesLeft().of(innings.battingSide(part)), part);
        log.append("B ").append(id(part.awaitingReplacement())).append(' ').append(list(bench)).append(' ')
                .append(bit(part.needsBatter())).append(' ').append(part.legalBalls()).append('\n');
        if (part.awaitingReplacement() != null && !bench.isEmpty()) {
            log.append("Y ").append(part(part.withReplacement(bench.getLast()))).append('\n');
        }
    }

    /** What the balls' own methods make of them, added up: of random matches' alone, which have every kind of ball. */
    private void tallies(List<BallResult> balls) {
        int batter = 0;
        int extras = 0;
        int bowler = 0;
        int run = 0;
        int faced = 0;
        StringBuilder out = new StringBuilder();
        StringBuilder free = new StringBuilder();
        for (int i = 0; i < balls.size(); i++) {
            BallResult ball = balls.get(i);
            batter += ball.batterRuns();
            extras += ball.extraRuns();
            bowler += ball.bowlerRuns();
            run += ball.runsRun();
            faced += ball.faced() ? 1 : 0;
            out.append(ball.dismissed() == null ? "" : "," + id(ball.dismissed()));
            free.append(bit(FreeHit.isNext(MatchType.TWENTY_OVER, balls.subList(0, i + 1))));
        }
        log.append("Z ").append(batter).append(' ').append(extras).append(' ').append(bowler).append(' ').append(run)
                .append(' ').append(faced).append(' ').append(Over.legalBalls(balls)).append(' ').append(or(free.toString()))
                .append(' ').append(or(out.toString())).append('\n');
    }

    /** Writes whatever has changed in what the match and its latest innings say. */
    private void check(Match match) {
        Map<String, String> now = new LinkedHashMap<>();
        describe(now, match);
        if (match.getLatestInnings() != null) {
            describe(now, match.getLatestInnings());
        }
        log.append('=');
        now.forEach((key, value) -> {
            if (!value.equals(said.get(key))) {
                log.append(' ').append(key).append('=').append(value);
            }
        });
        log.append('\n');
        said = now;
    }

    private void describe(Map<String, String> now, Innings innings) {
        PartOver part = innings.getPartOver();
        now.put("runs", innings.getRuns() + "/" + innings.getWickets() + "/" + innings.getRunsInFinishedOvers());
        now.put("status", innings.getStatus().ordinal() + "" + bit(innings.isDeclared()) + bit(innings.isForfeited())
                + bit(innings.isAllOut()) + bit(innings.canDeclare()));
        now.put("max", innings.getMaxOvers() + "/" + innings.getMaxOversPerBowler());
        now.put("win", String.valueOf(innings.getRunsToWin()));
        now.put("lose", "" + innings.getWicketsToLose());
        now.put("phase", "" + innings.phase().ordinal());
        now.put("crease", id(innings.nextStriker()) + "," + id(innings.nextNonStriker()) + ","
                + innings.battersAtTheCrease().size());
        now.put("yet", list(innings.yetToBat()));
        now.put("hurt", sorted(innings.getHurt()));
        now.put("replaced", sorted(innings.getReplaced()));
        now.put("unfit", sorted(innings.getUnfit()));
        now.put("batting", team(innings.getBattingTeam()));
        now.put("fielding", team(innings.getFieldingTeam()));
        now.put("fieldingAtHalf", team(innings.fieldingSide(innings.getOvers().size() / 2)));
        now.put("reviews", innings.reviewsLeft(Appeal.Side.BATTING) + "" + innings.reviewsLeft(Appeal.Side.BOWLING));
        now.put("balls", "" + innings.ballsBowled(part));
        now.put("faced", innings.getBattingTeam().players().stream().map(p -> "" + innings.ballsFaced(p, part))
                .collect(Collectors.joining(",")));
        now.put("bowledOut", list(innings.getBowlingTeam().players().stream().filter(innings::hasBowledOutAllowance)
                .toList()));
        now.put("roller", innings.getRollerForNextOver().map(r -> "" + r.ordinal()).orElse("-"));
        now.put("rollings", "" + innings.getRollings().size());
        now.put("penalties", innings.getOpeningPenalties() + "" + bit(innings.areFieldersYetToBat()));
        now.put("fields", innings.getFieldChanges().size() + "/" + innings.getField().map(s -> place(innings, s))
                .orElse("-") + "/" + innings.fieldAt(innings.ballsBowled(part) / 2).map(s -> place(innings, s))
                .orElse("-"));
        // Whoever bats last bowls it, as only a bowler's style makes a difference
        now.put("standing", positions(innings.fieldFor(
                PartOver.start(innings.getBowlingTeam().players().getLast(), null, null))));
        now.put("behind", bit(OverRate.behind(innings)));
        now.put("short", "" + OverRate.oversShort(innings.getOvers()));
        DayNight evenings = innings.getDayNight();
        now.put("evenings", evenings == null ? "-" : evenings.lightAfter(innings.getOvers().size()).ordinal() + "/"
                + evenings.oversUntilLights(innings.getOvers().size()));
    }

    private void describe(Map<String, String> now, Match match) {
        int inningses = match.inningses().size();
        int overs = inningses == 0 ? 0 : match.getLatestInnings().getOvers().size();
        now.put("complete", bit(match.isComplete()));
        now.put("elapsed", match.oversElapsed() + "/" + match.oversLostToWeather() + "/" + match.oversBowled());
        now.put("before", IntStream.range(0, inningses).mapToObj(i -> "" + match.oversElapsedBefore(i))
                .collect(Collectors.joining(",")));
        now.put("day", match.day() + "/" + bit(match.isFirstSessionOfDay()) + "/" + match.oversUntilBreak());
        now.put("progress", bits(match.progress()));
        RollerEffect rolled = match.rolled();
        now.put("rolled", rolled.equals(RollerEffect.NONE) ? "-" : rolled.latest().ordinal() + "/"
                + bits(rolled.flattening()) + "/" + bits(rolled.moisture()) + "/" + bits(rolled.breakUp()));
        now.put("pitch", pitch(match.pitch()) + "/" + pitch(match.unrolledPitch()));
        now.put("features", or(match.surface().features().stream()
                .map(f -> pitch(match.pitchAt(f.end(), f.area().centre()))).collect(Collectors.joining("/"))));
        now.put("weather", weather(match.weatherNow()) + "/" + weather(match.weatherAfterPlay()) + "/"
                + bit(match.isDewToCome()));
        now.put("wind", inningses == 0 ? "-" : wind(match.windFor(inningses - 1, overs)) + "/"
                + wind(match.windFor(inningses - 1, overs / 2)));
        now.put("overs", match.oversPerInnings() + "/" + match.maxOversForNextInnings() + "/"
                + (inningses == 0 ? 0 : match.oversAvailableToLatestInnings()));
        now.put("lead", match.runsFor(match.playerTeam()) + "/" + match.leadOf(match.opposingTeam()));
        now.put("followOn", bit(match.isFollowOnAvailable()) + bit(match.isFinalInningsNext()));
        now.put("next", inningses == 0 || match.nextBattingTeam() == null ? "-" : "" + match.nextBattingTeam().id());
        now.put("forfeit", bit(match.canForfeit(match.playerTeam())) + bit(match.canForfeit(match.opposingTeam())));
        now.put("owed", match.penaltiesOwedTo(match.playerTeam()) + "/" + match.penaltiesOwedTo(match.opposingTeam()));
        now.put("target", match.type().isMultiDay() || inningses == 0 ? "-" : "" + match.target());
        now.put("par", match.type().isMultiDay() || inningses == 0 || match.parScore().isEmpty() ? "-"
                : "" + match.parScore().getAsInt());
        now.put("roll", bit(match.isRollerOnOffer()));
        now.put("injured", sorted(match.injured()));
        now.put("reserves", list(match.reservesLeft(match.playerTeam())) + "/"
                + list(match.reservesLeft(match.opposingTeam())));
        now.put("stands", team(match.asItStands(match.playerTeam())) + "/"
                + team(match.asItStands(match.opposingTeam())));
        now.put("result", match.result() == null ? "-" : (match.result().summary() + "|" + match.result().winnerRuns()
                + "|" + match.result().loserRuns() + "|" + bit(match.result().isTie())
                + bit(match.result().drawn()) + bit(match.result().noResult())).replace(' ', '_'));
    }

    /** The rules that are tables of numbers: the rain rule, the light and a slow side's field. */
    private static String rules() {
        StringBuilder rules = new StringBuilder();
        for (MatchType type : new MatchType[]{MatchType.FIFTY_OVER, MatchType.TWENTY_OVER, MatchType.T10,
                MatchType.HUNDRED, MatchType.limitedOvers(33)}) {
            for (Category category : Category.values()) {
                RainRule rule = RainRule.of(type, category);
                rules.append("rule ").append(type.tempo().ordinal()).append(' ').append(type.maxOvers()).append(' ')
                        .append(type.ballsPerOver()).append(' ').append(category.ordinal()).append(' ')
                        .append(bits(rule.averageScore())).append('\n');
                for (int wickets = 0; wickets <= 10; wickets++) {
                    rules.append("resources ").append(wickets);
                    for (int overs = 0; overs <= type.maxOvers(); overs += 5) {
                        rules.append(' ').append(bits(rule.resources(overs, wickets)));
                    }
                    rules.append('\n');
                }
                for (int runs : new int[]{0, 1, 87, 154, 263, 401}) {
                    rules.append("targets ").append(runs);
                    for (double first : new double[]{0.35, 0.8, 1}) {
                        for (double second : new double[]{0, 0.2, 0.35, 0.77, 1}) {
                            rules.append(' ').append(rule.target(runs, first, second)).append('/')
                                    .append(rule.parScore(runs, first, second, type.maxOvers() / 3, 4));
                        }
                    }
                    rules.append('\n');
                }
            }
        }
        for (int perDay : new int[]{90, 96, 98}) {
            for (int elapsed = 0; elapsed < 2 * perDay; elapsed += 1) {
                rules.append("light ").append(elapsed).append(' ').append(perDay).append(' ')
                        .append(DayNight.lightAt(elapsed, perDay).ordinal()).append(' ')
                        .append(DayNight.oversLeftUnderLights(elapsed, perDay)).append('\n');
            }
        }
        SplittableRandom random = new SplittableRandom(5);
        for (int i = 0; i < 400; i++) {
            List<Position> positions = new ArrayList<>(List.of(Position.values()));
            while (positions.size() > 6 + i % 4) {
                positions.remove(random.nextInt(positions.size()));
            }
            Field field = new Field(positions);
            rules.append("in ").append(positions(field)).append(' ').append(positions(OverRate.broughtIn(field)))
                    .append('\n');
        }
        return rules.toString();
    }

    private String team(Team team) {
        return list(team.players()) + ":" + id(team.wicketkeeper()) + ":" + id(team.captain());
    }

    private String part(PartOver part) {
        return id(part.bowler()) + " " + id(part.striker()) + " " + id(part.nonStriker()) + balls(part.balls());
    }

    private String balls(List<BallResult> balls) {
        return balls.stream().map(b -> " " + ball(b)).collect(Collectors.joining());
    }

    /** Runs, batter and non-striker, and then whatever else there is to say, each after a letter of its own. */
    private String ball(BallResult ball) {
        StringBuilder text = new StringBuilder().append(ball.runs()).append(',').append(id(ball.batter())).append(',')
                .append(id(ball.nonStriker()));
        if (ball.wicket()) {
            text.append(",w").append(ball.wicketType().ordinal());
        }
        if (ball.nonStrikerOut()) {
            text.append(",n");
        }
        if (ball.fielder() != null) {
            text.append(",f").append(id(ball.fielder()));
        }
        if (ball.extra() != null) {
            text.append(",x").append(ball.extra().ordinal());
        }
        if (ball.missed() != null) {
            text.append(",m").append(ball.missed().type().ordinal()).append(':').append(id(ball.missed().fielder()));
        }
        if (ball.appeal() != null) {
            Appeal appeal = ball.appeal();
            text.append(",a").append(appeal.type().ordinal()).append(':').append(id(appeal.fielder())).append(':')
                    .append(bit(appeal.givenOut())).append(':').append(bit(appeal.out())).append(':')
                    .append(appeal.doubt()).append(':').append(appeal.status().ordinal());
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

    private String sorted(Collection<Player> players) {
        return or(players.stream().map(ids::get).sorted().map(String::valueOf).collect(Collectors.joining(",")));
    }

    /** The first of the innings' changes to set the field, which tells it from the others in fewer words. */
    private static String place(Innings innings, FieldSetting setting) {
        return "" + innings.getFieldChanges().stream().map(FieldChange::setting).toList().indexOf(setting);
    }

    private static String positions(Field field) {
        return field.positions().stream().map(p -> "" + p.ordinal()).collect(Collectors.joining(","));
    }

    private static String weather(Weather weather) {
        return weather.sky().ordinal() + bit(weather.dew()) + weather.light().ordinal() + ":" + wind(weather.wind());
    }

    private static String pitch(PitchAttributes pitch) {
        return pitch.seamMovement() + "," + pitch.unevenBounce() + "," + pitch.spin();
    }

    private static String wind(Wind wind) {
        return bits(wind.mph()) + ":" + wind.towards();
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
}
