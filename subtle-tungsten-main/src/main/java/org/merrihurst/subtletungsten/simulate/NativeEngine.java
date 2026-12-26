package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * The simulator's neutral innings as the Rust port of the engine plays them ({@code subtle-tungsten-native}), which
 * is every seed's innings ball for ball, far faster. It runs the port's {@code innings-sim} program, which plays the
 * innings on every core and prints each ball, and writes them into scorebooks as if they had been played here.
 * <p>
 * It's a program rather than a library loaded into this one, so that using it needs nothing of the JVM but a path,
 * and a fault in it can't take the JVM with it.
 */
final class NativeEngine {

    private static final String NOBODY = "-1";
    private static final String NOTHING = "-";

    private final Path program;

    /**
     * @param program the port's {@code innings-sim}, as {@code cargo build --release} makes it
     */
    NativeEngine(Path program) {
        if (!Files.isExecutable(program)) {
            throw new IllegalArgumentException("The native engine isn't a program that can be run: " + program);
        }
        this.program = program;
    }

    /**
     * @return whether the port can play with this side: a full one that nobody captains, as every side outside a
     * career is
     */
    static boolean plays(Team side) {
        return side.players().size() == Team.FULL && side.captain() == null;
    }

    /**
     * @return the innings of seeds 1 to {@code bound} in order, each as {@code InningsSimulator} plays that seed
     * without a pitch: with the sides' form drawn for it, and finished
     */
    List<Innings> innings(int bound, MatchType matchType, Team bowling, Team batting, Category category) {
        try {
            Path bowlingFile = Files.createTempFile("bowling", ".tsv");
            Path battingFile = Files.createTempFile("batting", ".tsv");
            try {
                Files.writeString(bowlingFile, tsv(bowling));
                Files.writeString(battingFile, tsv(batting));
                List<String> command = new ArrayList<>(List.of(program.toString(), "balls",
                        "--format", matchType.name(), "--innings", String.valueOf(bound),
                        "--bowling", bowlingFile.toString(), "--batting", battingFile.toString()));
                if (category == Category.WOMEN) {
                    command.add("--women");
                }
                // Its complaints go where this program's do, so they're seen, and can't fill a pipe nobody reads
                Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                List<Innings> played;
                try (BufferedReader balls = process.inputReader(StandardCharsets.UTF_8)) {
                    played = read(process, balls, bound, matchType, bowling, batting);
                } finally {
                    process.destroy();
                }
                return played;
            } finally {
                Files.deleteIfExists(bowlingFile);
                Files.deleteIfExists(battingFile);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("The native engine couldn't be run: " + program, e);
        }
    }

    /**
     * The program's lines, an innings at a time. Reading them is one thread's work, but the scorebooks are written on
     * every core, as writing them takes far longer than the port takes to play them.
     */
    private static List<Innings> read(Process process, BufferedReader balls, int bound, MatchType matchType,
                                      Team bowling, Team batting) throws IOException {
        List<List<String>> innings = new ArrayList<>(bound);
        List<String> lines = null;
        for (String line = balls.readLine(); line != null; line = balls.readLine()) {
            if (line.startsWith("I ")) {
                lines = new ArrayList<>();
                innings.add(lines);
            } else if (lines == null) {
                throw outOfStep("it starts with " + line);
            }
            lines.add(line);
        }
        // It has closed its output, so it's ending. One that failed may still have printed innings that look whole
        int exit = process.onExit().join().exitValue();
        if (exit != 0) {
            throw new IllegalStateException("The native engine failed, with exit status " + exit);
        }
        if (innings.size() != bound) {
            throw outOfStep("it played " + innings.size() + " innings where " + bound + " were expected");
        }
        return IntStream.range(0, bound).parallel()
                .mapToObj(i -> innings(innings.get(i).iterator(), i + 1, matchType, bowling, batting))
                .toList();
    }

    private static Innings innings(Iterator<String> lines, int seed, MatchType matchType, Team bowling,
                                   Team batting) {
        String[] header = fields(lines, 4);
        if (Integer.parseInt(header[1]) != seed) {
            throw outOfStep("it played seed " + header[1] + " where " + seed + " was expected");
        }
        boolean declared = header[2].equals("1");
        int overs = Integer.parseInt(header[3]);
        // The sides are the ones with the form the seed gives them, as an innings played here has
        SplittableRandom form = new SplittableRandom(seed);
        Team bowlingTeam = Form.drawFor(bowling, form);
        Team battingTeam = Form.drawFor(batting, form);
        // The port has decided the declaration, which comes after its last over
        Innings innings = new Innings(bowlingTeam, battingTeam, bowled -> declared && bowled.size() == overs,
                matchType);
        for (int over = 0; over < overs; over++) {
            innings.addOver(over(lines, bowlingTeam, battingTeam.players()));
        }
        if (innings.getStatus() != InningsStatus.COMPLETE || lines.hasNext()) {
            throw outOfStep("seed " + seed + " isn't finished by its " + overs + " overs");
        }
        return innings;
    }

    private static Over over(Iterator<String> lines, Team bowling, List<Player> batting) {
        String[] header = fields(lines, 5);
        if (!header[0].equals("O")) {
            throw outOfStep("an over starts with " + header[0]);
        }
        int count = Integer.parseInt(header[4]);
        ImmutableList.Builder<BallResult> results = ImmutableList.builderWithExpectedSize(count);
        for (int i = 0; i < count; i++) {
            results.add(ball(fields(lines, 14), bowling, batting));
        }
        return new Over(player(bowling.players(), header[1]), results.build(), player(batting, header[2]),
                player(batting, header[3]));
    }

    /**
     * A ball as {@code OverCalculator} leaves one whose path isn't modelled.
     */
    private static BallResult ball(String[] f, Team fielding, List<Player> batting) {
        List<Player> bowling = fielding.players();
        WicketType wicket = f[3].equals(NOTHING) ? null : WicketType.valueOf(f[3]);
        Extra extra = f[5].equals(NOTHING) ? null : Extra.valueOf(f[5]);
        MissedChance missed = f[7].equals(NOTHING) ? null
                : new MissedChance(WicketType.valueOf(f[7]), player(bowling, f[8]));
        Appeal appeal = null;
        if (!f[9].equals(NOTHING)) {
            WicketType type = WicketType.valueOf(f[9]);
            // A catch that's appealed for is always the keeper's
            Player keeper = type == WicketType.CAUGHT ? fielding.wicketkeeper() : null;
            appeal = new Appeal(type, keeper, f[10].equals("1"), f[11].equals("1"), Integer.parseInt(f[12]),
                    Appeal.Status.valueOf(f[13]));
        }
        return new BallResult(Integer.parseInt(f[0]), wicket != null, player(batting, f[1]), wicket,
                player(bowling, f[4]), extra, player(batting, f[2]), f[6].equals("1"), missed, appeal);
    }

    private static Player player(List<Player> side, String place) {
        return place.equals(NOBODY) ? null : side.get(Integer.parseInt(place));
    }

    private static String[] fields(Iterator<String> lines, int count) {
        if (!lines.hasNext()) {
            throw outOfStep("an innings stopped before it was over");
        }
        String[] fields = lines.next().split(" ");
        if (fields.length != count) {
            throw outOfStep("a line of " + fields.length + " fields where " + count + " were expected");
        }
        return fields;
    }

    private static IllegalStateException outOfStep(String how) {
        return new IllegalStateException("The native engine and this one don't agree: " + how);
    }

    /**
     * A side as the port reads one: a player a line in batting order, as tab-separated fields.
     */
    static String tsv(Team team) {
        StringBuilder lines = new StringBuilder();
        for (Player player : team.players()) {
            BattingAttributes batting = player.battingAttributes();
            BowlingAttributes bowling = player.bowlingAttributes();
            FieldingAttributes fielding = player.fielding();
            BattingPreference preference = player.preference();
            List<Object> fields = List.of(player.name(), player.equals(team.wicketkeeper()) ? 1 : 0,
                    batting.overallRating(), batting.seamAbility(), batting.spinAbility(),
                    batting.aggressiveAbility(), batting.defensiveAbility(), batting.hand(),
                    batting.runningAbility(), batting.powerAbility(), batting.shortBallAbility(),
                    batting.composure(),
                    bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph(),
                    bowling.accuracy(), bowling.movement(), bowling.stamina(), bowling.death(),
                    bowling.swing(), bowling.seam(), bowling.bounce(), bowling.flight(), bowling.composure(),
                    fielding.fielding(), fielding.keeping(), fielding.speed(), fielding.closeCatching(),
                    fielding.throwing(),
                    preference.none() ? NOTHING : preference.role(), preference.strength());
            lines.append(String.join("\t", fields.stream().map(String::valueOf).toList())).append('\n');
        }
        return lines.toString();
    }
}
