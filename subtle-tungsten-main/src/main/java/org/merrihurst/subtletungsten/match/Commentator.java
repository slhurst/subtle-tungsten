package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine.Callout;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine.Kind;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.BallChanges;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.OverRate;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.ball.WindOdds;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.RollerCondition;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.FreeHit;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes the commentary on the latest innings of a match. The wording of each ball is picked by the match, innings,
 * over and delivery numbers alone, so a ball always reads the same however often it's asked for, and commentating
 * never draws from a random generator that decides play. A line depends only on its ball and those before it, so it
 * gives nothing away about what comes next. What a ball calls to mind from earlier in the match is
 * {@link CommentaryMemory}'s to say.
 * <p>
 * Where a ball is said to have gone is where {@link ShotDirection} draws it, and a change of field is called out on the
 * first ball bowled to it.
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

    private static final List<String> DOT = List.of("defended solidly", "kept out", "watched carefully",
            "nothing doing", "tight stuff");
    private static final List<String> SINGLE = List.of("nudged into a gap", "an easy single", "they scamper through",
            "keeping the board moving", "worked away");
    private static final List<String> DOT_TO = List.of("straight to %s", "defended towards %s",
            "no way past %s", "played to %s, no run there");
    private static final List<String> SINGLE_TO = List.of("worked to %s", "pushed out to %s",
            "an easy one to %s", "they scamper through as it goes to %s");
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

    /** How to say which unorthodox shot the batter played, before what came of it. */
    private static final List<String> UNORTHODOX = List.of("out comes the %s, ", "looking for the %s, ",
            "goes for the %s, ");
    // What came of one, where the words for an orthodox shot wouldn't suit it
    private static final List<String> UNORTHODOX_DOT = List.of("it doesn't come off", "no contact to speak of",
            "nothing for the cheek of it");
    private static final List<String> UNORTHODOX_DOT_TO = List.of("straight to %s", "but %s was waiting for it",
            "no way past %s");
    private static final List<String> UNORTHODOX_FOUR = List.of("cheeky, and it works", "how do you set a field for that?",
            "the bowler can only smile", "right out of the box of tricks");
    private static final List<String> UNORTHODOX_SIX = List.of("outrageous", "the bowler can't believe it",
            "what audacity");
    private static final List<String> UNORTHODOX_BOWLED = List.of("the stumps were left wide open",
            "too clever by half", "nothing behind the bat but timber");

    /**
     * How far a spinner's ball has to turn out of the rough to have spat out of it.
     */
    private static final double SHARP_TURN_CM = 20;

    /** A close catcher further round than this is behind the bat, so catches off the edge. */
    private static final int SQUARE_DEGREES = 100;

    /**
     * How many metres shorter or longer than the ground's average the rope has to be where a six goes for the
     * commentary to remark on it. Most shaped grounds are a few metres longer straight than square, so this picks out
     * the short side of a ground whose pitch is off centre, and the longest hits on the biggest.
     */
    static final double ROPE_NOTED_M = 5;

    private final Match match;
    /** The rough before each over that has needed it, as working it out goes through every earlier ball. */
    private final Map<Integer, Footmarks> roughBefore = new HashMap<>();
    private final long matchId;
    private final int inningsNumber;
    private final MatchType matchType;
    private final Map<String, String> shortNames;
    private final Map<Player, Integer> scores = new HashMap<>();
    private final Map<Player, Integer> faced = new HashMap<>();
    /** The batters who have retired hurt and may come back, but haven't yet. */
    private final Set<Player> resting = new HashSet<>();
    private int partnership;
    private Pressure pressure = Pressure.NONE;
    private final CommentaryMemory memory;

    private final Function<BallResult, Trajectory> trajectories;
    private final Innings innings;
    /** What each bowler's field was when they last bowled, to tell when it changes. */
    private final Map<Player, Object> fields = new HashMap<>();
    private int bowled;
    /** The ground with the over being described bowled towards its end, for where a six cleared the rope. */
    private GroundEffect ground;

    /** How far the wind has to carry a hit, or hold it up, for the commentary to mention it. */
    private static final double WIND_NOTED_M = 4;

    /** The wind the over being described was bowled in. */
    private Wind wind = Wind.CALM;

    private Commentator(Match match, Function<BallResult, Trajectory> trajectories) {
        this.trajectories = trajectories;
        this.match = match;
        this.innings = match.getLatestInnings();
        this.matchId = match.id();
        this.inningsNumber = match.inningses().size();
        this.matchType = match.type();
        this.shortNames = shortNames(match.playerTeam(), match.opposingTeam());
        this.memory = new CommentaryMemory(matchType, this::shortName);
    }

    /**
     * Goes back over the earlier innings of the match, so the latest can be set against them.
     */
    private void recallEarlierInnings() {
        for (Innings earlier : match.inningses().subList(0, inningsNumber - 1)) {
            memory.startInnings();
            earlier.getOvers().forEach(o -> recall(o.bowler(), o.ballResults()));
            PartOver unfinished = earlier.getPartOver();
            if (unfinished != null) {
                recall(unfinished.bowler(), unfinished.balls());
            }
        }
        memory.startInnings();
    }

    private void recall(Player bowler, List<BallResult> balls) {
        memory.startOver();
        for (int i = 0; i < balls.size(); i++) {
            memory.remember(balls.get(i), bowler, i == 0);
        }
        memory.endOver(bowler);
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
        commentator.recallEarlierInnings();
        List<CommentaryLine> lines = new ArrayList<>();
        List<Over> overs = innings.getOvers();
        // A bowler who broke down did so in the last over they bowled, as they bowled no more after it
        Set<Player> unfit = innings.getUnfit();
        Map<Player, Integer> lastOver = new HashMap<>();
        for (int i = 0; i < overs.size(); i++) {
            if (unfit.contains(overs.get(i).bowler())) {
                lastOver.put(overs.get(i).bowler(), i);
            }
        }
        for (int i = 0; i < overs.size(); i++) {
            Player bowler = overs.get(i).bowler();
            commentator.over(i + 1, bowler, overs.get(i).ballResults(),
                    true, BallChanges.after(overs.get(i), i, match.type()), lines,
                    lastOver.getOrDefault(bowler, -1) == i);
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            commentator.over(overs.size() + 1, partOver.bowler(), partOver.balls(), false, null, lines, false);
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

    /**
     * @param finished   whether the over is over, rather than waiting part way through
     * @param ballChange the change of ball made once the over was finished, which is called out on its last ball, or
     *                   {@code null} if there wasn't one
     * @param brokeDown  whether the bowler broke down in this over, and bowls no more in the match
     */
    private void over(int number, Player bowler, List<BallResult> balls, boolean finished,
                      BallChanges.Change ballChange, List<CommentaryLine> lines, boolean brokeDown) {
        // Overs alternate ends, as the engine bowls them
        ground = GroundEffect.of(match.ground()).bowledTowards(End.of(number - 1).opposite());
        wind = match.windFor(inningsNumber - 1, number - 1);
        int legalBalls = 0;
        int conceded = 0;
        boolean wicket = false;
        memory.startOver();
        for (int i = 0; i < balls.size(); i++) {
            BallResult ball = balls.get(i);
            String label = (number - 1) + "." + (legalBalls + 1);
            if (ball.isLegal()) {
                legalBalls++;
            }
            conceded += ball.bowlerRuns();
            wicket |= ball.wicket();
            FieldSetting setting = FieldViews.setting(innings, bowled++, number - 1, bowler);
            FieldPlacement placement = FieldPlacement.of(setting.field(), innings.fieldingSide(number - 1), bowler);
            MatchState.Shot shot = ShotDirection.of(matchId, inningsNumber, number, i + 1, ball, bowler,
                    innings.getBowlingTeam().wicketkeeper(), ball.trajectory(), placement);
            String fieldChange = fieldChange(setting, bowler);
            boolean freeHit = FreeHit.isNext(matchType, balls.subList(0, i));
            String text = shortName(bowler) + " to " + shortName(ball.batter()) + ", "
                    + (freeHit ? "free hit, " : "") + pitched(ball, bowler, number)
                    + unorthodox(ball, wording(number, i + 1))
                    + (ball.appeal() == null ? outcome(ball, bowler, wording(number, i + 1), shot)
                    : appealed(ball, bowler, wording(number, i + 1), shot)) + struck(ball) + pressure(ball);
            text = recalled(text, memory.remember(ball, bowler, i == 0));
            List<Callout> callouts = callouts(ball, bowler);
            if (fieldChange != null) {
                callouts.addFirst(new Callout(Kind.FIELD, fieldChange));
            }
            String rolled = i == 0 ? rolledBefore(number) : null;
            if (rolled != null) {
                callouts.addFirst(new Callout(Kind.ROLLER, rolled));
            }
            String followOn = number == 1 && i == 0 ? followOn() : null;
            if (followOn != null) {
                callouts.addFirst(new Callout(Kind.FOLLOW_ON, followOn));
            }
            if (i == 0 && fellBehind(number)) {
                int outside = FieldRestrictions.maxOutsideCircle(matchType,
                        InningsPhase.of(matchType, innings.getMaxOvers(), number - 1), true);
                callouts.addFirst(new Callout(Kind.OVER_RATE, "Behind the over rate: "
                        + innings.getBowlingTeam().name() + " may have only " + outside
                        + " fielders outside the circle from now on"));
            }
            // A no-ball that ends an over has ended the innings, so there's no free hit to come
            boolean last = finished && i == balls.size() - 1;
            if (ball.extra() == Extra.NO_BALL && !last && FreeHit.isNext(matchType, balls.subList(0, i + 1))) {
                callouts.add(new Callout(Kind.FREE_HIT, "Free hit to come"));
            }
            // Once the over's legal balls are bowled the over is done, even if it's still waiting for a new batter
            if (i == balls.size() - 1 && legalBalls == matchType.ballsPerOver() && conceded == 0) {
                callouts.add(new Callout(Kind.MAIDEN, (wicket ? "Wicket maiden" : "Maiden over") + " from "
                        + bowler.name()));
            }
            if (brokeDown && i == balls.size() - 1) {
                callouts.add(new Callout(Kind.INJURY, bowler.name()
                        + " has broken down, and won't bowl again in the match"));
            }
            if (i == balls.size() - 1 && ballChange != null) {
                callouts.add(new Callout(Kind.BALL_CHANGE, ballChanged(ballChange)));
            }
            lines.add(new CommentaryLine(number, i + 1, label, text, List.copyOf(callouts)));
        }
        memory.endOver(bowler);
    }

    /**
     * @return the line with what the ball brought to mind as a sentence after it, if anything
     */
    private static String recalled(String text, String remark) {
        if (remark == null) {
            return text;
        }
        boolean ended = text.endsWith("!") || text.endsWith(".");
        return text + (ended ? " " : ". ") + remark;
    }

    /**
     * Says at the start of the third innings what came of a follow-on that could have been enforced, as the scorecard
     * shows it by who bats.
     *
     * @return the callout, or {@code null} if this isn't the innings or the follow-on was never on
     */
    private String followOn() {
        if (inningsNumber != 3 || !match.beforeLatestInnings().isFollowOnAvailable()) {
            return null;
        }
        Innings first = match.inningses().getFirst();
        int lead = first.getRuns() - match.inningses().get(1).getRuns();
        String ahead = first.getBattingTeam().name();
        return first.getBattingTeam().equals(innings.getBattingTeam())
                ? ahead + " bat again rather than enforce the follow-on, leading by " + lead
                : innings.getBattingTeam().name() + " follow on, " + lead + " behind";
    }

    /**
     * @param over which over of the innings, counting from 1
     * @return whether the fielding side fell behind the over rate before it, having kept up until the over before
     */
    private boolean fellBehind(int over) {
        List<Over> overs = innings.getOvers();
        int maxOvers = innings.getMaxOvers();
        return over >= 2 && OverRate.behind(matchType, maxOvers, overs.subList(0, over - 1))
                && !OverRate.behind(matchType, maxOvers, overs.subList(0, over - 2));
    }

    /**
     * @param over which over of the innings, counting from 1
     * @return what to say of the roller used just before it, or {@code null} if none was
     */
    private String rolledBefore(int over) {
        return innings.getRollings().stream().filter(r -> r.over() == over - 1).findFirst()
                .map(r -> RollerCondition.used(r.roller(), innings.getBattingTeam().name(),
                        over == 1 ? "the innings" : "the day's play", match.surface().visible(),
                        match.progressAfter(r.elapsed())))
                .orElse(null);
    }

    /**
     * @return what the umpires did about the ball, and how its replacement plays
     */
    static String ballChanged(BallChanges.Change change) {
        String plays = change.ageChange() > 0 ? ", and the replacement looks older"
                : change.ageChange() < 0 ? ", and the replacement looks newer" : "";
        return "The ball " + change.cause().happened() + " and has been changed" + plays;
    }

    /**
     * A field is compared with the one the same bowler last had, as captains swap between bowlers' fields every over.
     * A bowler's first is compared with the standard one.
     *
     * @return what to say about the field, or {@code null} if it hasn't changed
     */
    private String fieldChange(FieldSetting setting, Player bowler) {
        FieldPreset preset = setting.preset();
        boolean unadjusted = !setting.adjusted();
        Object now = unadjusted ? preset : setting.field();
        Object before = fields.put(bowler, now);
        if (now.equals(before == null ? FieldPreset.STANDARD : before)) {
            return null;
        }
        if (!unadjusted) {
            String from = preset == null ? "" : ", adjusted from " + preset.label().toLowerCase(Locale.ROOT);
            String deep = setting.field().positions().stream().filter(p -> p.depth() == Depth.DEEP)
                    .map(Position::label).collect(Collectors.joining(", "));
            return "A new field" + from + (deep.isEmpty() ? ", with nobody on the rope" : ", with men out at " + deep);
        }
        if (preset == FieldPreset.STANDARD) {
            return "Back to the standard field";
        }
        String description = preset.description();
        return preset.label() + " field: " + Character.toLowerCase(description.charAt(0)) + description.substring(1);
    }

    /**
     * @param over which over of the innings it was bowled in, counting from 1
     * @return what kind of ball it was and how it pitched and bounced, ready to go before what came of it, or nothing if
     * there's nothing to remark on: no trajectory, or a stock ball on a good length that bounced true
     */
    private String pitched(BallResult ball, Player bowler, int over) {
        Trajectory trajectory = trajectories.apply(ball);
        if (trajectory == null) {
            return "";
        }
        String called = varied(ball, trajectory.variation());
        Length length = Length.of(trajectory.landed(), bowler.bowlingAttributes().speedInMph());
        // A wide is called for passing out of reach, so how it came off the pitch is beside the point. Only a bouncer
        // over the batter's head says why it was one
        if (ball.extra() == Extra.WIDE) {
            return called + (length == Length.SHORT ? "pitched short, " : "");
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
        return called + (both.isEmpty() ? "" : both + ", ");
    }

    /**
     * Whether the batter picked it is only said when it shows: a miss, a block or a wicket off one they didn't, or a
     * boundary off one they did.
     */
    private static String varied(BallResult ball, Variation variation) {
        if (variation.kind() == Variation.Kind.STOCK) {
            return "";
        }
        // Runs run short on purpose don't count, so they'd pass for a block
        String read = ball.extra() != null || ball.wicketType() == WicketType.RUN_OUT
                || ball.rareCall() == RareCall.DELIBERATE_SHORT_RUN ? ""
                : !variation.picked() && ball.batterRuns() == 0 ? " and not picked"
                : variation.picked() && ball.batterRuns() >= 4 ? ", picked early" : "";
        return variation.kind().called() + read + ", ";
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
        for (Player back : new Player[]{batter, ball.nonStriker()}) {
            if (back != null && resting.remove(back)) {
                callouts.add(new Callout(Kind.INJURY, back.name() + " is back to resume their innings, on "
                        + scores.getOrDefault(back, 0)));
            }
        }
        if (ball.wicket()) {
            Player out = ball.dismissed();
            callouts.add(new Callout(Kind.WICKET, "Wicket! " + out.name() + " " + Scorecard.dismissal(ball, bowler, innings.getBowlingTeam())
                    + " " + scores.getOrDefault(out, 0) + " " + ballsFaced(out)));
        }
        if (ball.appeal() != null && ball.appeal().status() == Appeal.Status.OVERTURNED) {
            callouts.add(new Callout(Kind.REVIEW, "Overturned on review! " + batter.name()
                    + (ball.wicket() ? " has to go" : " survives on " + score)));
        }
        if (ball.rareCall() != null) {
            callouts.add(new Callout(Kind.UMPIRE, umpired(ball)));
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
        RetiredHurt retired = ball.retired();
        if (retired != null) {
            String on = " on " + score + " " + ballsFaced(batter);
            callouts.add(new Callout(Kind.INJURY, switch (retired.injury()) {
                case KNOCK -> batter.name() + " retires hurt" + on + ", and may come back later";
                case SERIOUS -> batter.name() + " retires hurt" + on + ", and won't bat again this innings";
                case CONCUSSION -> batter.name() + " retires hurt" + on + ", concussed, and takes no further part";
            }));
            if (retired.replacement() != null) {
                callouts.add(new Callout(Kind.INJURY, retired.replacement().name()
                        + " comes on as a concussion replacement for " + batter.name()));
            }
            if (retired.injury().resumes()) {
                resting.add(batter);
            }
        }
        if (ball.wicket() || retired != null) {
            partnership = 0;
        }
        return callouts;
    }

    /**
     * @return what happened to a ball there was an appeal on, and what came of any review
     */
    private String appealed(BallResult ball, Player bowler, int wording, MatchState.Shot shot) {
        Appeal appeal = ball.appeal();
        String given = appeal.givenOut() ? "given out " + Reviews.appealedFor(appeal)
                : "a big appeal for " + Reviews.appealedFor(appeal) + " turned down";
        return switch (appeal.status()) {
            case PENDING, NOT_REVIEWED -> appeal.givenOut() ? outcome(ball, bowler, wording, shot) : "no run, " + given;
            case UPHELD -> (appeal.givenOut() ? outcome(ball, bowler, wording, shot) : "no run, " + given)
                    + ". Reviewed, and the decision stands";
            case OVERTURNED -> appeal.givenOut() ? "no run, " + given + ", but overturned on review"
                    : outcome(ball, bowler, wording, shot) + ". Given not out, but overturned on review";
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

    /**
     * @return what to say after the outcome of a ball that hurt the batter, or nothing if it didn't
     */
    private String struck(BallResult ball) {
        if (ball.retired() == null) {
            return "";
        }
        String batter = shortName(ball.batter());
        return ball.retired().injury() == RetiredHurt.Injury.CONCUSSION
                ? ", but " + batter + " has been struck on the helmet and has to go off"
                : ", but " + batter + " has taken a painful blow and has to go off";
    }

    private String outcome(BallResult ball, Player bowler, int wording, MatchState.Shot shot) {
        if (ball.wicket()) {
            String completed = ball.runs() == 0 ? "" : count(ball.runs(), "run") + ", ";
            return completed + "OUT, " + dismissal(ball, bowler, wording, shot);
        }
        if (ball.missed() != null) {
            return "no run, " + missed(ball.missed(), bowler, wording, shot);
        }
        if (ball.fumble() != null) {
            return fumbled(ball);
        }
        if (ball.rareCall() != null) {
            return called(ball);
        }
        Extra extra = ball.extra();
        if (extra == null) {
            return switch (ball.runs()) {
                case 0 -> "no run, " + (isOrthodox(ball) ? toFielder(shot, DOT_TO, DOT, wording)
                        : toFielder(shot, UNORTHODOX_DOT_TO, UNORTHODOX_DOT, wording));
                case 1 -> "1 run, " + toFielder(shot, SINGLE_TO, SINGLE, wording);
                case 2 -> "2 runs, " + pick(TWO, wording);
                case 4 -> "FOUR" + through(shot) + ", "
                        + pick(isOrthodox(ball) ? FOUR : UNORTHODOX_FOUR, wording);
                case 6 -> "SIX" + over(shot) + rope(shot) + carried(shot) + ", "
                        + pick(isOrthodox(ball) ? SIX : UNORTHODOX_SIX, wording);
                default -> ball.runs() + " runs, " + pick(SEVERAL, wording);
            };
        }
        return switch (extra) {
            case WIDE -> "wide" + (ball.runs() == 1 ? "" : ", " + count(ball.runs(), "run")) + ", " + pick(WIDE, wording);
            case NO_BALL -> "no-ball" + switch (ball.batterRuns()) {
                case 0 -> "";
                case 4 -> " hit for FOUR" + through(shot);
                case 6 -> " hit for SIX" + over(shot) + rope(shot) + carried(shot);
                default -> ", " + count(ball.runs(), "run");
            } + ", " + pick(NO_BALL, wording);
            case BYE -> count(ball.runs(), "bye") + ", " + pick(BYE, wording);
            case LEG_BYE -> count(ball.runs(), "leg bye") + ", " + pick(LEG_BYE, wording);
        };
    }

    /**
     * @return what a fielder's fumble gave away, which the usual words for the runs would miss: a five isn't a
     * boundary, and a misfielded single isn't the batters' doing
     */
    private String fumbled(BallResult ball) {
        Fumble fumble = ball.fumble();
        String fielder = shortName(fumble.fielder());
        String runs = count(ball.runs(), "run") + ", ";
        return switch (fumble.kind()) {
            case MISFIELD -> runs + (ball.runs() == 1
                    ? "misfielded by " + fielder + ", and they scamper through for one"
                    : fielder + " fumbles it, and they come back for the second");
            case OVERTHROW -> runs + (fumble.toTheRope()
                    ? fielder + " shies at the stumps, misses, and it runs away for four overthrows"
                    : fielder + " shies at the stumps and misses, and they take an overthrow");
        };
    }

    /**
     * @return what led the umpires to call a short run or a penalty, whose runs {@link #umpired} then says
     */
    private String called(BallResult ball) {
        String batter = shortName(ball.batter());
        return switch (ball.rareCall()) {
            case SHORT_RUN -> count(ball.runs(), "run") + ", they run " + ball.runsRun()
                    + " but one of them is short, a bat not quite grounded on the turn";
            case HELMET_STRUCK -> (isOrthodox(ball) ? "" : "it ") + "beats everyone, and hits the helmet on the ground behind the keeper";
            case FIELDER_ON_PITCH -> "no run, but a fielder has run on the pitch again after a warning";
            case DELIBERATE_SHORT_RUN -> "no run, they come back for another, but the umpires say " + batter
                    + " ran short on purpose, so none of it counts";
            case BATTER_ON_PITCH -> "no run, but " + batter + " has run down the pitch again after a warning";
        };
    }

    /**
     * @return the umpires' signal, for a ball they called something rare on
     */
    private String umpired(BallResult ball) {
        return switch (ball.rareCall()) {
            case SHORT_RUN -> "Short run signalled: " + ball.runs() + " scored, not " + ball.runsRun();
            case HELMET_STRUCK, FIELDER_ON_PITCH -> "Five penalty runs to " + innings.getBattingTeam().name();
            case DELIBERATE_SHORT_RUN, BATTER_ON_PITCH -> "Five penalty runs to " + innings.getBowlingTeam().name()
                    + ", to start their innings with";
        };
    }

    private static String toFielder(MatchState.Shot shot, List<String> to, List<String> otherwise, int wording) {
        return shot == null || shot.position() == null ? pick(otherwise, wording)
                : String.format(pick(to, wording), shot.region());
    }

    private static String through(MatchState.Shot shot) {
        if (shot == null) {
            return "";
        }
        if (shot.region().equals("straight")) {
            return " straight down the ground";
        }
        return (shot.aerial() ? " over " : " through the gap at ") + shot.region();
    }

    /**
     * @return a word on the rope where a six went, if it's far shorter or longer there than the ground's average, with
     * a comma before it, or nothing
     */
    private String rope(MatchState.Shot shot) {
        Boundary boundary = ground.boundary();
        if (shot == null || boundary.circular()) {
            return "";
        }
        double rope = boundary.distanceTowards(ground.bearing(offSide(shot), BattingHand.RIGHT));
        if (rope <= boundary.meanM() - ROPE_NOTED_M) {
            return ", clearing the short boundary";
        }
        return rope >= boundary.meanM() + ROPE_NOTED_M ? ", all of " + Math.round(rope) + " m" : "";
    }

    /**
     * @return a word on the wind that helped a six over the rope, or that it was hit into, with a comma before it, or
     * nothing if the wind made little difference to it
     */
    private String carried(MatchState.Shot shot) {
        double carry = carryM(shot);
        return carry >= WIND_NOTED_M ? ", with the wind behind it" : carry <= -WIND_NOTED_M ? ", into the wind" : "";
    }

    /**
     * @return a word on the wind that held a hit up for the fielder in the deep who caught it, or nothing
     */
    private String heldUp(MatchState.Shot shot) {
        return shot != null && shot.position() != null && Position.valueOf(shot.position()).depth() == Depth.DEEP
                && carryM(shot) <= -WIND_NOTED_M ? ", held up in the wind" : "";
    }

    private double carryM(MatchState.Shot shot) {
        return shot == null ? 0 : WindOdds.carryM(wind, ground, offSide(shot), BattingHand.RIGHT);
    }

    /**
     * A shot's bearing is clockwise from straight as seen from behind the batter, whatever their hand, so it's the angle
     * a right-hander's shot that way would have: a left-hander's off-side six has already been turned round.
     */
    private static int offSide(MatchState.Shot shot) {
        return shot.bearing() > 180 ? shot.bearing() - 360 : shot.bearing();
    }

    private static String over(MatchState.Shot shot) {
        if (shot == null) {
            return "";
        }
        return shot.region().equals("straight") ? " straight down the ground" : " over " + shot.region();
    }

    /**
     * @return the unorthodox shot played, ready to go before what came of it, or nothing for an orthodox one
     */
    private static String unorthodox(BallResult ball, int wording) {
        return isOrthodox(ball) ? ""
                : String.format(pick(UNORTHODOX, wording), ball.shot().kind().label(ball.shot().angle() < 0));
    }

    /**
     * @return whether the ball was played with an orthodox shot, as every ball saved before the others were played was
     */
    private static boolean isOrthodox(BallResult ball) {
        return ball.shot() == null || ball.shot().kind() == ShotKind.ORTHODOX;
    }

    /**
     * @return where the fielder who got to it stands, or nothing for the bowler and keeper
     */
    private static String at(MatchState.Shot shot) {
        return shot == null || shot.position() == null ? "" : " at " + shot.region();
    }

    private String dismissal(BallResult ball, Player bowler, int wording, MatchState.Shot shot) {
        if (ball.wicketType() == null) {
            return pick(OTHER_OUT, wording);
        }
        Player fielder = ball.fielder();
        String by = fielder == null ? "" : " by " + (innings.getBowlingTeam().players().contains(fielder) ? ""
                : "the substitute ") + shortName(fielder);
        return switch (ball.wicketType()) {
            case BOWLED -> "bowled, " + pick(isOrthodox(ball) ? BOWLED : UNORTHODOX_BOWLED, wording);
            case LBW -> "lbw, " + pick(LBW, wording);
            case CAUGHT -> (bowler.equals(fielder) ? "caught and bowled"
                    : (edged(shot) ? "edged and caught" : "caught") + by + at(shot) + heldUp(shot)) + ", " + pick(CAUGHT, wording);
            case STUMPED -> "stumped" + by + ", " + pick(STUMPED, wording);
            // The batter out may be the non-striker, so they're named
            case RUN_OUT -> shortName(ball.dismissed()) + " run out" + by + at(shot) + ", " + pick(RUN_OUT, wording);
            default -> ball.wicketType().name().toLowerCase(Locale.ROOT).replace('_', ' ') + ", "
                    + pick(OTHER_OUT, wording);
        };
    }

    private static boolean edged(MatchState.Shot shot) {
        if (shot == null || shot.position() == null) {
            return false;
        }
        Position position = Position.valueOf(shot.position());
        return position.depth() == Depth.CLOSE && Math.abs(position.angle()) > SQUARE_DEGREES;
    }

    private String missed(MissedChance chance, Player bowler, int wording, MatchState.Shot shot) {
        String fielder = shortName(chance.fielder());
        if (chance.type() == WicketType.STUMPED) {
            return "stumping missed by " + fielder + ", " + pick(NOT_STUMPED, wording);
        }
        String how = bowler.equals(chance.fielder()) ? "DROPPED off their own bowling" : "DROPPED by " + fielder + at(shot);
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
