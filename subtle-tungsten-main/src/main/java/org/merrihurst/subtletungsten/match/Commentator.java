package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine.Callout;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine.Kind;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Writes the commentary on the latest innings of a match. The wording of each ball is picked by the match, innings,
 * over and delivery numbers alone, so a ball always reads the same however often it's asked for, and commentating
 * never draws from a random generator that decides play. A line depends only on its ball and those before it, so it
 * gives nothing away about what comes next.
 * <p>
 * The wording doesn't say where on the ground the ball went, as nothing models that.
 * <p>
 * It reads the mutable {@link Innings}, so call it while holding the innings' lock.
 */
final class Commentator {

    /**
     * How many of the latest overs the feed on the innings page holds. {@code commentary.js} trims to the same.
     */
    static final int FEED_OVERS = 10;

    /**
     * Batters' scores and partnerships are called out each time they pass a multiple of this.
     */
    private static final int MILESTONE = 50;

    private static final List<String> DOT = List.of("defended solidly", "kept out", "no way through the field",
            "watched carefully", "nothing doing", "tight stuff");
    private static final List<String> SINGLE = List.of("nudged into a gap", "an easy single", "they scamper through",
            "keeping the board moving", "worked away");
    private static final List<String> TWO = List.of("good running", "comfortably taken", "they come back for the second",
            "placed nicely");
    private static final List<String> SEVERAL = List.of("excellent running", "they run hard",
            "hustled between the wickets");
    private static final List<String> FOUR = List.of("beautifully timed", "crunched to the rope",
            "no stopping that", "it races away", "put away with authority");
    private static final List<String> SIX = List.of("that's huge", "high, handsome and all the way",
            "launched over the rope", "clean as you like", "into the crowd");
    private static final List<String> WIDE = List.of("well out of reach", "that's strayed too far",
            "the umpire's arms go out");
    private static final List<String> NO_BALL = List.of("the umpire calls it", "a costly slip",
            "the bowler won't like that");
    private static final List<String> BYE = List.of("past everyone", "the keeper can't gather", "they steal through");
    private static final List<String> LEG_BYE = List.of("off the pads", "off the body", "not off the bat");
    private static final List<String> BOWLED = List.of("the stumps are shattered", "knocked over", "timber!");
    private static final List<String> LBW = List.of("trapped in front", "up goes the finger", "that looked plumb");
    private static final List<String> CAUGHT = List.of("safely held", "and it's taken!", "no mistake with that");
    private static final List<String> STUMPED = List.of("quick as a flash", "out of the ground and gone",
            "smart work behind the stumps");
    private static final List<String> RUN_OUT = List.of("never going to make it", "short of the crease",
            "a costly mix-up");
    private static final List<String> DROPPED = List.of("it goes to ground", "that should have been taken",
            "a life for the batter");
    private static final List<String> NOT_STUMPED = List.of("the bails stay on", "a big let-off",
            "the chance goes begging");
    private static final List<String> OTHER_OUT = List.of("a rare way to go", "you don't see that often");

    /**
     * How far a spinner's ball has to turn out of the rough to have spat out of it.
     */
    private static final double SHARP_TURN_CM = 20;

    private final Match match;
    /** The rough before each over that has needed it, as working it out goes through every earlier ball. */
    private final Map<Integer, Footmarks> roughBefore = new HashMap<>();
    private final long matchId;
    private final int inningsNumber;
    private final MatchType matchType;
    private final Map<String, String> shortNames;
    private final Map<Player, Integer> scores = new HashMap<>();
    private final Map<Player, Integer> faced = new HashMap<>();
    private int partnership;
    private Pressure pressure = Pressure.NONE;

    private final Function<BallResult, Trajectory> trajectories;

    private Commentator(Match match, Function<BallResult, Trajectory> trajectories) {
        this.trajectories = trajectories;
        this.match = match;
        this.matchId = match.id();
        this.inningsNumber = match.inningses().size();
        this.matchType = match.type();
        this.shortNames = shortNames(match.playerTeam(), match.opposingTeam());
    }

    /**
     * @return a line for every delivery of the latest innings, the first bowled first
     */
    static List<CommentaryLine> commentary(Match match) {
        return commentary(match, BallResult::trajectory);
    }

    /**
     * @param trajectories gives a ball's path, or {@code null} if it wasn't modelled
     * @return a line for every delivery of the latest innings, the first bowled first
     */
    static List<CommentaryLine> commentary(Match match, Function<BallResult, Trajectory> trajectories) {
        Innings innings = match.getLatestInnings();
        Commentator commentator = new Commentator(match, trajectories);
        List<CommentaryLine> lines = new ArrayList<>();
        List<Over> overs = innings.getOvers();
        for (int i = 0; i < overs.size(); i++) {
            commentator.over(i + 1, overs.get(i).bowler(), overs.get(i).ballResults(), lines);
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            commentator.over(overs.size() + 1, partOver.bowler(), partOver.balls(), lines);
        }
        return List.copyOf(lines);
    }

    /**
     * @return the lines of the latest {@value #FEED_OVERS} overs
     */
    static List<CommentaryLine> recent(List<CommentaryLine> lines) {
        if (lines.isEmpty()) {
            return lines;
        }
        int earliest = lines.getLast().over() - FEED_OVERS + 1;
        return lines.stream().filter(line -> line.over() >= earliest).toList();
    }

    /**
     * @param balls the balls of the latest over, as {@link InningsView#replayBalls} describes them
     * @param lines the commentary on the whole innings
     * @return the balls, each with its commentary
     */
    static List<MatchState.Ball> annotate(List<MatchState.Ball> balls, List<CommentaryLine> lines) {
        // The latest over's lines are the last ones, one for each of its balls
        int first = lines.size() - balls.size();
        List<MatchState.Ball> annotated = new ArrayList<>();
        for (int i = 0; i < balls.size(); i++) {
            annotated.add(balls.get(i).withCommentary(lines.get(first + i)));
        }
        return List.copyOf(annotated);
    }

    private void over(int number, Player bowler, List<BallResult> balls, List<CommentaryLine> lines) {
        int legalBalls = 0;
        int conceded = 0;
        boolean wicket = false;
        for (int i = 0; i < balls.size(); i++) {
            BallResult ball = balls.get(i);
            String label = (number - 1) + "." + (legalBalls + 1);
            if (ball.isLegal()) {
                legalBalls++;
            }
            conceded += ball.bowlerRuns();
            wicket |= ball.wicket();
            String text = shortName(bowler) + " to " + shortName(ball.batter()) + ", "
                    + pitched(ball, bowler, number)
                    + (ball.appeal() == null ? outcome(ball, bowler, wording(number, i + 1))
                    : appealed(ball, bowler, wording(number, i + 1))) + pressure(ball);
            List<Callout> callouts = callouts(ball, bowler);
            // Once six legal balls are bowled the over is done, even if it's still waiting for a new batter
            if (i == balls.size() - 1 && legalBalls == 6 && conceded == 0) {
                callouts.add(new Callout(Kind.MAIDEN, (wicket ? "Wicket maiden" : "Maiden over") + " from "
                        + bowler.name()));
            }
            lines.add(new CommentaryLine(number, i + 1, label, text, List.copyOf(callouts)));
        }
    }

    /**
     * @param over which over of the innings it was bowled in, counting from 1
     * @return how the ball pitched and bounced, ready to go before what came of it, or nothing if there's nothing to
     * remark on: no trajectory, or a good length that bounced true
     */
    private String pitched(BallResult ball, Player bowler, int over) {
        Trajectory trajectory = trajectories.apply(ball);
        if (trajectory == null) {
            return "";
        }
        Length length = Length.of(trajectory.landed(), bowler.bowlingAttributes().speedInMph());
        // A wide is called for passing out of reach, so how it came off the pitch is beside the point. Only a bouncer
        // over the batter's head says why it was one
        if (ball.extra() == Extra.WIDE) {
            return length == Length.SHORT ? "pitched short, " : "";
        }
        String where = switch (length) {
            case FULL_TOSS -> "a full toss";
            case YORKER -> "a yorker";
            case FULL -> "pitched up";
            case GOOD -> "";
            case BACK_OF_LENGTH -> "back of a length";
            case SHORT -> "pitched short";
        };
        // A full toss never touches the pitch, so has no bounce to speak of
        String how = length == Length.FULL_TOSS ? "" : offThePitch(trajectory, bowler, length, over);
        String both = where.isEmpty() || how.isEmpty() ? where + how : where + " and " + how;
        return both.isEmpty() ? "" : both + ", ";
    }

    private String offThePitch(Trajectory trajectory, Player bowler, Length length, int over) {
        // Every yorker stays down, so one that kept low needn't be said to
        Bounce bounce = length == Length.YORKER && trajectory.bounce() == Bounce.KEPT_LOW
                ? Bounce.TRUE : trajectory.bounce();
        boolean turned = bowler.bowlingAttributes().style().isSpin()
                && Math.abs(trajectory.deviationCm()) >= SHARP_TURN_CM;
        if ((turned || bounce != Bounce.TRUE) && inTheRough(trajectory, over)) {
            return bounce == Bounce.KEPT_LOW ? "kept low out of the rough" : "spat out of the rough";
        }
        return switch (bounce) {
            case KEPT_LOW -> "kept low";
            case TRUE -> "";
            case STEEP -> "climbed steeply";
        };
    }

    /**
     * @return whether it landed in rough that was there to be seen when the over began
     */
    private boolean inTheRough(Trajectory trajectory, int over) {
        End towards = End.of(over - 1).opposite();
        // An over's own follow-throughs are at the other end, so the rough before it is the rough all through it
        return roughBefore.computeIfAbsent(over - 1, match::footmarksBefore).patches().stream()
                .anyMatch(rough -> rough.depth() >= Footmarks.Rough.VISIBLE_DEPTH
                        && rough.covers(towards, trajectory.landed()));
    }

    /**
     * Follows the pressure on the batting side, and says so on the dot ball that starts to make a wicket more likely,
     * once for each run of dot balls. Like the match insight's pitch and ball, it describes what the attribute-based
     * and probability-based calculators do; the wicket-only and wicket-likely ones ignore the pressure, as they do
     * the pitch and the ball, and the line is left in for them too.
     */
    private String pressure(BallResult ball) {
        Pressure before = pressure;
        pressure = pressure.after(ball);
        if (pressure.building(matchType) && !before.building(matchType)) {
            return ", and the pressure is building (" + pressure.dotBalls() + " dot balls in a row)";
        }
        return "";
    }

    /**
     * Counts the ball towards the batters' scores and the partnership, and calls out what it brought up.
     */
    private List<Callout> callouts(BallResult ball, Player bowler) {
        Player batter = ball.batter();
        int before = scores.getOrDefault(batter, 0);
        int score = before + ball.batterRuns();
        scores.put(batter, score);
        if (ball.faced()) {
            faced.merge(batter, 1, Integer::sum);
        }
        int partnershipBefore = partnership;
        partnership += ball.runs();

        List<Callout> callouts = new ArrayList<>();
        if (ball.wicket()) {
            Player out = ball.dismissed();
            callouts.add(new Callout(Kind.WICKET, "Wicket! " + out.name() + " " + Scorecard.dismissal(ball, bowler)
                    + " " + scores.getOrDefault(out, 0) + " " + ballsFaced(out)));
        }
        if (ball.appeal() != null && ball.appeal().status() == Appeal.Status.OVERTURNED) {
            callouts.add(new Callout(Kind.REVIEW, "Overturned on review! " + batter.name()
                    + (ball.wicket() ? " has to go" : " survives on " + score)));
        }
        if (ball.missed() != null) {
            String what = ball.missed().type() == WicketType.STUMPED ? "Missed stumping! " : "Dropped! ";
            callouts.add(new Callout(Kind.CHANCE, what + batter.name() + " survives on " + score));
        }
        if (score / MILESTONE > before / MILESTONE) {
            callouts.add(new Callout(Kind.MILESTONE,
                    milestone(score / MILESTONE * MILESTONE) + " for " + batter.name() + " " + ballsFaced(batter)));
        }
        if (partnership / MILESTONE > partnershipBefore / MILESTONE) {
            String pair = ball.nonStriker() == null ? ""
                    : " between " + batter.name() + " and " + ball.nonStriker().name();
            callouts.add(new Callout(Kind.PARTNERSHIP,
                    milestone(partnership / MILESTONE * MILESTONE) + " partnership" + pair));
        }
        if (ball.wicket()) {
            partnership = 0;
        }
        return callouts;
    }

    /**
     * @return what happened to a ball there was an appeal on, and what came of any review
     */
    private String appealed(BallResult ball, Player bowler, int wording) {
        Appeal appeal = ball.appeal();
        String given = appeal.givenOut() ? "given out " + Reviews.appealedFor(appeal)
                : "a big appeal for " + Reviews.appealedFor(appeal) + " turned down";
        return switch (appeal.status()) {
            case PENDING, NOT_REVIEWED -> appeal.givenOut() ? outcome(ball, bowler, wording) : "no run, " + given;
            case UPHELD -> (appeal.givenOut() ? outcome(ball, bowler, wording) : "no run, " + given)
                    + ". Reviewed, and the decision stands";
            case OVERTURNED -> appeal.givenOut() ? "no run, " + given + ", but overturned on review"
                    : outcome(ball, bowler, wording) + ". Given not out, but overturned on review";
        };
    }

    private static String milestone(int runs) {
        return switch (runs) {
            case 50 -> "Fifty";
            case 100 -> "Hundred";
            default -> Integer.toString(runs);
        };
    }

    private String ballsFaced(Player batter) {
        return "(" + count(faced.getOrDefault(batter, 0), "ball") + ")";
    }

    private String outcome(BallResult ball, Player bowler, int wording) {
        if (ball.wicket()) {
            String completed = ball.runs() == 0 ? "" : count(ball.runs(), "run") + ", ";
            return completed + "OUT, " + dismissal(ball, bowler, wording);
        }
        if (ball.missed() != null) {
            return "no run, " + missed(ball.missed(), bowler, wording);
        }
        Extra extra = ball.extra();
        if (extra == null) {
            return switch (ball.runs()) {
                case 0 -> "no run, " + pick(DOT, wording);
                case 1 -> "1 run, " + pick(SINGLE, wording);
                case 2 -> "2 runs, " + pick(TWO, wording);
                case 4 -> "FOUR, " + pick(FOUR, wording);
                case 6 -> "SIX, " + pick(SIX, wording);
                default -> ball.runs() + " runs, " + pick(SEVERAL, wording);
            };
        }
        return switch (extra) {
            case WIDE -> "wide" + (ball.runs() == 1 ? "" : ", " + count(ball.runs(), "run")) + ", " + pick(WIDE, wording);
            case NO_BALL -> "no-ball" + switch (ball.batterRuns()) {
                case 0 -> "";
                case 4 -> " hit for FOUR";
                case 6 -> " hit for SIX";
                default -> ", " + count(ball.runs(), "run");
            } + ", " + pick(NO_BALL, wording);
            case BYE -> count(ball.runs(), "bye") + ", " + pick(BYE, wording);
            case LEG_BYE -> count(ball.runs(), "leg bye") + ", " + pick(LEG_BYE, wording);
        };
    }

    private String dismissal(BallResult ball, Player bowler, int wording) {
        if (ball.wicketType() == null) {
            return pick(OTHER_OUT, wording);
        }
        Player fielder = ball.fielder();
        String by = fielder == null ? "" : " by " + shortName(fielder);
        return switch (ball.wicketType()) {
            case BOWLED -> "bowled, " + pick(BOWLED, wording);
            case LBW -> "lbw, " + pick(LBW, wording);
            case CAUGHT -> (bowler.equals(fielder) ? "caught and bowled" : "caught" + by) + ", " + pick(CAUGHT, wording);
            case STUMPED -> "stumped" + by + ", " + pick(STUMPED, wording);
            // The batter out may be the non-striker, so they're named
            case RUN_OUT -> shortName(ball.dismissed()) + " run out" + by + ", " + pick(RUN_OUT, wording);
            default -> ball.wicketType().name().toLowerCase(Locale.ROOT).replace('_', ' ') + ", "
                    + pick(OTHER_OUT, wording);
        };
    }

    private String missed(MissedChance chance, Player bowler, int wording) {
        String fielder = shortName(chance.fielder());
        if (chance.type() == WicketType.STUMPED) {
            return "stumping missed by " + fielder + ", " + pick(NOT_STUMPED, wording);
        }
        String how = bowler.equals(chance.fielder()) ? "DROPPED off their own bowling" : "DROPPED by " + fielder;
        return how + ", " + pick(DROPPED, wording);
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }

    /**
     * Mixes the numbers that identify a delivery (with SplitMix64's finaliser), so neighbouring balls don't walk
     * through the phrases in turn.
     *
     * @return a non-negative number that picks this delivery's wording
     */
    private int wording(int over, int delivery) {
        long mixed = ((matchId * 31 + inningsNumber) * 1009 + over) * 1009 + delivery;
        mixed = (mixed ^ (mixed >>> 30)) * 0xbf58476d1ce4e5b9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94d049bb133111ebL;
        return (int) ((mixed ^ (mixed >>> 31)) >>> 33);
    }

    private static String pick(List<String> phrases, int wording) {
        return phrases.get(wording % phrases.size());
    }

    private String shortName(Player player) {
        return shortNames.getOrDefault(player.name(), player.name());
    }

    /**
     * Commentators use surnames, e.g. "Anderson" for "JM Anderson", unless two players in the match share one.
     *
     * @return what to call each player, by their full name
     */
    private static Map<String, String> shortNames(Team first, Team second) {
        List<String> names = Stream.concat(first.players().stream(), second.players().stream()).map(Player::name)
                .distinct().toList();
        Map<String, Integer> uses = new HashMap<>();
        names.forEach(name -> uses.merge(withoutInitials(name), 1, Integer::sum));
        Map<String, String> shortNames = new HashMap<>();
        names.forEach(name -> {
            String surname = withoutInitials(name);
            shortNames.put(name, uses.get(surname) == 1 ? surname : name);
        });
        return shortNames;
    }

    private static String withoutInitials(String name) {
        return name.replaceFirst("^\\p{Lu}+ ", "");
    }
}
