package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.*;

/**
 * One side's innings. Its runs and wickets are worked out from the overs (and any part-over) bowled, and its status
 * moves on as they're added, so build one up with {@link #addOver} and {@link #setPartOver}.
 */
public class Innings {
    /**
     * How many balls a batter who has retired hurt with a {@linkplain RetiredHurt.Injury#KNOCK knock} sits out
     * before they're fit to resume their innings, at the fall of a wicket.
     */
    public static final int RECOVERY_BALLS = 30;

    private int runs;
    private int wickets;
    private final List<Over> overs;
    /**
     * The overs as last handed out, until another is bowled. They're asked for many times between one over and the
     * next, and copying them each time made a long innings cost the square of its length.
     */
    private ImmutableList<Over> oversHandedOut;
    private InningsStatus status;
    /**
     * The side batting as it stood once the finished overs were bowled: as it started, with any concussion
     * replacement made since.
     */
    private Team battingTeam;
    /** The batting side as it began, which {@link #battingTeam} may have moved on from with replacements. */
    private final Team startingTeam;
    private final Team bowlingTeam;
    private final Function<ImmutableList<Over>, Boolean> shouldDeclare;
    private final MatchType matchType;
    private Integer runsToWin;
    private Integer maxOvers;
    private PartOver partOver;
    private boolean declared;
    private final Map<Player, BattingAggression> aggression = new HashMap<>();
    private final List<FieldChange> fieldChanges = new ArrayList<>();
    private final Map<Player, FieldSetting> keptFields = new HashMap<>();
    private final Set<Player> unfit = new HashSet<>();
    /**
     * The overs after which the side bowling took a new ball, if it makes its own calls, as the user's side does, or
     * {@code null} if the engine's rule makes them, as for the computer's side.
     */
    private List<Integer> newBallsTaken;
    /** How many overs the side bowling makes its own calls for, if it makes any: every one, unless it's a copy. */
    private int newBallCallsThrough = Integer.MAX_VALUE;
    /**
     * The roller the batting side's captain chose each time they could, or {@code null} if they're never asked, as in
     * an innings from before they were.
     */
    private List<Rolled> rollings;
    /** The penalty runs the side was given while it was in the field, before this innings, which it starts with. */
    private int openingPenalties;
    /** Whether the side in the field has yet to bat in the match, so would open its innings with any it's given. */
    private boolean fieldersYetToBat;
    /** The fielding side's players outside its XI who may field for one who's hurt, in the order they'd come on. */
    private List<Player> substitutes = List.of();
    /** When the evenings of the day-night match it's part of are, or {@code null} in any other. */
    private DayNight dayNight;
    /** How many of the batting side may bat, from the top of the order, which only a super over limits. */
    private int battersAllowed = Integer.MAX_VALUE;
    /** Those who may not bowl though they're fit, having bowled in an earlier super over. */
    private Set<Player> barred = Set.of();
    /*
     * What the finished overs come to, counted as each is added rather than from every ball each time it's asked: a
     * whole match is simulated by asking these before every over. A part-over's balls are never in them.
     */
    private int runsInOvers;
    private int wicketsInOvers;
    private int ballsInOvers;
    /** Everyone who has batted at either end. */
    private final Set<Player> battedInOvers = new HashSet<>();
    private final Map<Player, Integer> facedInOvers = new HashMap<>();
    private final Map<Player, Integer> oversBowledBy = new HashMap<>();
    private final Map<Appeal.Side, Integer> reviewsLostInOvers = new EnumMap<>(Appeal.Side.class);
    /**
     * The batters who have retired hurt with a knock in the finished overs and not come back yet, with how many balls
     * of the innings had been bowled when they did.
     */
    private final Map<Player, Integer> restingInOvers = new HashMap<>();
    /** The batters hurt too badly in the finished overs to come back, concussed or not. */
    private final Set<Player> hurtInOvers = new HashSet<>();
    /** The concussed batters replaced in the finished overs. */
    private final Set<Player> replacedInOvers = new HashSet<>();

    /**
     * @param shouldDeclare asked after each over whether the batting side declares, given the overs bowled so far. It's
     *                      only asked when the side {@linkplain #canDeclare() could declare}, so it needn't check that
     */
    public Innings(Team bowlingTeam, Team battingTeam, Function<ImmutableList<Over>, Boolean> shouldDeclare, MatchType matchType) {
        this.bowlingTeam = bowlingTeam;
        this.battingTeam = battingTeam;
        this.startingTeam = battingTeam;
        this.shouldDeclare = shouldDeclare;
        this.overs = new ArrayList<>();
        this.status = NEW;
        this.matchType = matchType;
    }

    /**
     * Everything about an innings that can't be worked out from the match around it, so it can be saved and
     * {@linkplain #restore restored}.
     *
     * @param overs      the finished overs, in the order bowled
     * @param partOver   the over stopped part way through, or {@code null} if there isn't one
     * @param runsToWin  the runs needed to win the match, or {@code null} if it isn't a chase
     * @param maxOvers   the most overs the innings can last
     * @param aggression how batters have been told to play; any not listed are {@link BattingAggression#NEUTRAL}
     * @param fieldChanges the fields set, in the order of the balls they were set before
     * @param keptFields the fields kept for bowlers
     * @param unfit      the bowlers who can't bowl in it, as {@link #getUnfit()}
     * @param newBalls   the overs after which the side bowling took a new ball, if it makes its own calls (see
     *                   {@link #chooseNewBalls()}), or {@code null} if the engine's rule makes them
     * @param rollings   the batting side's choices of roller, or {@code null} if it isn't asked for any (see
     *                   {@link #offerRollers()})
     */
    public record State(List<Over> overs, PartOver partOver, InningsStatus status, boolean declared, Integer runsToWin,
                        int maxOvers, Map<Player, BattingAggression> aggression, List<FieldChange> fieldChanges,
                        Map<Player, FieldSetting> keptFields, Set<Player> unfit, List<Integer> newBalls,
                        List<Rolled> rollings) {
        /**
         * The state of an innings whose batting side isn't asked for a roller.
         */
        public State(List<Over> overs, PartOver partOver, InningsStatus status, boolean declared, Integer runsToWin,
                     int maxOvers, Map<Player, BattingAggression> aggression, List<FieldChange> fieldChanges,
                     Map<Player, FieldSetting> keptFields, Set<Player> unfit, List<Integer> newBalls) {
            this(overs, partOver, status, declared, runsToWin, maxOvers, aggression, fieldChanges, keptFields, unfit,
                    newBalls, null);
        }

        /**
         * The state of an innings whose new balls the engine's rule takes.
         */
        public State(List<Over> overs, PartOver partOver, InningsStatus status, boolean declared, Integer runsToWin,
                     int maxOvers, Map<Player, BattingAggression> aggression, List<FieldChange> fieldChanges,
                     Map<Player, FieldSetting> keptFields, Set<Player> unfit) {
            this(overs, partOver, status, declared, runsToWin, maxOvers, aggression, fieldChanges, keptFields, unfit,
                    null);
        }

        /**
         * The state of an innings in which nobody has been hurt.
         */
        public State(List<Over> overs, PartOver partOver, InningsStatus status, boolean declared, Integer runsToWin,
                     int maxOvers, Map<Player, BattingAggression> aggression, List<FieldChange> fieldChanges,
                     Map<Player, FieldSetting> keptFields) {
            this(overs, partOver, status, declared, runsToWin, maxOvers, aggression, fieldChanges, keptFields,
                    Set.of());
        }

        /**
         * The state of an innings in which no field has been set or kept.
         */
        public State(List<Over> overs, PartOver partOver, InningsStatus status, boolean declared, Integer runsToWin,
                     int maxOvers, Map<Player, BattingAggression> aggression) {
            this(overs, partOver, status, declared, runsToWin, maxOvers, aggression, List.of(), Map.of());
        }

        public State {
            fieldChanges = List.copyOf(fieldChanges);
            keptFields = Map.copyOf(keptFields);
            unfit = Set.copyOf(unfit);
            if (newBalls != null) {
                // Checks them as the calls would
                newBalls = new NewBallCalls(newBalls, overs.size()).takenAfter();
            }
            if (rollings != null) {
                rollings = List.copyOf(rollings);
                for (int i = 0; i < rollings.size(); i++) {
                    if (rollings.get(i).over() > overs.size()
                            || (i > 0 && rollings.get(i).over() <= rollings.get(i - 1).over())) {
                        throw new IllegalArgumentException("The pitch is rolled once before an over: " + rollings);
                    }
                }
            }
            for (int i = 1; i < fieldChanges.size(); i++) {
                if (fieldChanges.get(i).ball() <= fieldChanges.get(i - 1).ball()) {
                    throw new IllegalArgumentException("Field changes must be in the order of their balls");
                }
            }
            overs = List.copyOf(overs);
            aggression = Map.copyOf(aggression);
            Objects.requireNonNull(status, "status");
            if (partOver != null && status != IN_PROGRESS) {
                throw new IllegalArgumentException("Only an innings in progress can have a part-over, not " + status);
            }
            if (declared && status != COMPLETE) {
                throw new IllegalArgumentException("A declared innings is complete, not " + status);
            }
        }
    }

    /**
     * Puts an innings back as it was saved. The overs aren't replayed through {@link #addOver}, which would ask
     * {@code shouldDeclare} about them again, so a later change to that rule could alter or break an old match. The
     * runs and wickets are worked out afresh.
     *
     * @param shouldDeclare as for the constructor; only asked about overs added from now on
     */
    public static Innings restore(Team bowlingTeam, Team battingTeam,
                                  Function<ImmutableList<Over>, Boolean> shouldDeclare, MatchType matchType,
                                  State state) {
        Innings innings = new Innings(bowlingTeam, battingTeam, shouldDeclare, matchType);
        for (Over over : state.overs()) {
            innings.overs.add(over);
            innings.oversHandedOut = null;
            innings.count(over);
        }
        innings.partOver = state.partOver();
        innings.status = state.status();
        innings.declared = state.declared();
        innings.runsToWin = state.runsToWin();
        innings.setMaxOvers(state.maxOvers());
        innings.aggression.putAll(state.aggression());
        innings.fieldChanges.addAll(state.fieldChanges());
        innings.keptFields.putAll(state.keptFields());
        innings.unfit.addAll(state.unfit());
        if (state.newBalls() != null) {
            innings.newBallsTaken = new ArrayList<>(state.newBalls());
        }
        if (state.rollings() != null) {
            innings.rollings = new ArrayList<>(state.rollings());
        }
        innings.extractRunsAndWickets();
        return innings;
    }

    /**
     * Adds a finished over to what the finished overs come to.
     */
    private void count(Over over) {
        oversBowledBy.merge(over.bowler(), 1, Integer::sum);
        for (BallResult ball : over.ballResults()) {
            ballsInOvers++;
            runsInOvers += ball.runs();
            if (ball.wicket()) {
                wicketsInOvers++;
            }
            // The non-striker isn't known for a ball built outside OverCalculator
            if (ball.batter() != null) {
                battedInOvers.add(ball.batter());
                if (ball.faced()) {
                    facedInOvers.merge(ball.batter(), 1, Integer::sum);
                }
            }
            if (ball.nonStriker() != null) {
                battedInOvers.add(ball.nonStriker());
            }
            if (!restingInOvers.isEmpty()) {
                // Back at the crease, so no longer resting
                restingInOvers.remove(ball.batter());
                restingInOvers.remove(ball.nonStriker());
            }
            RetiredHurt retired = ball.retired();
            if (retired != null) {
                if (retired.injury().resumes()) {
                    restingInOvers.put(ball.batter(), ballsInOvers);
                } else {
                    hurtInOvers.add(ball.batter());
                }
                if (retired.replacement() != null) {
                    replacedInOvers.add(ball.batter());
                    battingTeam = battingTeam.withReplacement(ball.batter(), retired.replacement());
                }
            }
        }
        for (Appeal.Side side : Appeal.Side.values()) {
            int lost = Appeal.reviewsLost(over.ballResults(), side);
            if (lost > 0) {
                reviewsLostInOvers.merge(side, lost, Integer::sum);
            }
        }
    }

    private void extractRunsAndWickets() {
        int runs = getRunsInFinishedOvers();
        int wickets = wicketsInOvers;
        if (partOver != null) {
            for (BallResult ballResult : partOver.balls()) {
                runs += ballResult.runs();
                if (ballResult.wicket()) {
                    wickets++;
                }
            }
        }
        this.runs = runs;
        this.wickets = wickets;
    }

    public int getRuns() {
        return runs;
    }

    /**
     * @return the runs scored by the end of the finished overs, leaving out any over in progress. They include any
     * {@linkplain #getOpeningPenalties() the innings opened with}
     */
    public int getRunsInFinishedOvers() {
        return openingPenalties + runsInOvers;
    }

    /**
     * Tells the innings where it comes in its match, for the penalty runs that pass between innings: those its side was
     * given while it was in the field, which it opens with, and whether the side now in the field could be given any.
     * An innings that isn't told is one played on its own, with neither. Neither is saved, as both follow from the
     * match.
     *
     * @param before the match as it stands before this innings
     * @return this innings
     */
    public Innings comingAfter(Match before) {
        this.openingPenalties = before.penaltiesOwedTo(startingTeam);
        this.fieldersYetToBat = before.inningses().isEmpty();
        extractRunsAndWickets();
        return this;
    }

    /**
     * @return the penalty runs the innings opened with, before a ball was bowled
     */
    public int getOpeningPenalties() {
        return openingPenalties;
    }

    /**
     * @return whether the side in the field has yet to bat in the match
     */
    public boolean areFieldersYetToBat() {
        return fieldersYetToBat;
    }

    public int getWickets() {
        return wickets;
    }

    public ImmutableList<Over> getOvers() {
        ImmutableList<Over> handedOut = oversHandedOut;
        if (handedOut == null) {
            handedOut = ImmutableList.copyOf(overs);
            oversHandedOut = handedOut;
        }
        return handedOut;
    }

    public InningsStatus getStatus() {
        return status;
    }

    /**
     * @return the side batting as it went in, before any concussion replacement
     */
    public Team getStartingTeam() {
        return startingTeam;
    }

    /**
     * @return the side batting as it stands, with any concussion replacement made, even in an over stopped part way
     */
    public Team getBattingTeam() {
        return battingSide(partOver);
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet, or
     *                {@code null} if there isn't one
     * @return the side batting as it stands once {@code current} has been bowled, with any concussion replacement made
     * in it
     */
    public Team battingSide(PartOver current) {
        Team side = battingTeam;
        if (current != null) {
            for (BallResult ball : current.balls()) {
                if (ball.retired() != null && ball.retired().replacement() != null) {
                    side = side.withReplacement(ball.batter(), ball.retired().replacement());
                }
            }
        }
        return side;
    }

    /**
     * @return the batters hurt too badly to bat again in this innings, concussed or not, who bowl no more in the match
     * either. One with a knock who may come back isn't one of them
     */
    public Set<Player> getHurt() {
        Set<Player> hurt = new HashSet<>(hurtInOvers);
        if (partOver != null) {
            for (BallResult ball : partOver.balls()) {
                if (ball.retired() != null && !ball.retired().injury().resumes()) {
                    hurt.add(ball.batter());
                }
            }
        }
        return Set.copyOf(hurt);
    }

    /**
     * @return the concussed batters replaced in this innings, who take no further part in the match
     */
    public Set<Player> getReplaced() {
        Set<Player> replaced = new HashSet<>(replacedInOvers);
        if (partOver != null) {
            for (BallResult ball : partOver.balls()) {
                if (ball.retired() != null && ball.retired().replacement() != null) {
                    replaced.add(ball.batter());
                }
            }
        }
        return Set.copyOf(replaced);
    }

    /**
     * A copy of this innings, which can be played on without touching this one, as it stood after some of its overs and
     * the balls of the next. Asked for all its overs and the part-over it has, it's the innings as it is; anything
     * earlier is in progress, or yet to start, with the field changes up to then. A roller chosen for an over that
     * hasn't begun is left out, and chosen afresh by whoever plays the copy on, so that the innings between the same
     * two overs always gives the same copy, whether or not the choice had been made.
     *
     * @param overCount     how many of the finished overs it has
     * @param part          the over being bowled then, or {@code null} between overs
     * @param shouldDeclare when the copy's captain declares, as this innings' own may be the user's, who never does
     */
    public Innings copyAt(int overCount, PartOver part, Function<ImmutableList<Over>, Boolean> shouldDeclare) {
        boolean exact = overCount == overs.size() && part == partOver;
        List<Over> earlier = overs.subList(0, overCount);
        int balls = earlier.stream().mapToInt(o -> o.ballResults().size()).sum()
                + (part == null ? 0 : part.balls().size());
        InningsStatus then = exact ? status : overCount == 0 && part == null ? NEW : IN_PROGRESS;
        Innings copy = restore(bowlingTeam, startingTeam, shouldDeclare, matchType, new State(earlier, part, then,
                exact && declared, runsToWin, getMaxOvers(), aggression,
                fieldChanges.stream().filter(c -> exact || c.ball() <= balls).toList(), keptFields, unfit,
                newBallsTaken == null ? null : newBallsTaken.stream().filter(o -> o <= overCount).toList(),
                rollings == null ? null : rollings.stream()
                        .filter(r -> r.over() < overCount || (part != null && r.over() == overCount)).toList()))
                .withSubstitutes(substitutes).limitedTo(battersAllowed, barred);
        // The copy is played on by the computer, whose rule takes the new balls from here, as its captain declares
        copy.openingPenalties = openingPenalties;
        copy.fieldersYetToBat = fieldersYetToBat;
        copy.extractRunsAndWickets();
        copy.newBallCallsThrough = Math.min(newBallCallsThrough, overCount);
        copy.dayNight = dayNight;
        return copy;
    }

    /**
     * @param reserves the batting side's reserves who haven't come on in the match before this innings
     * @param current  the over being bowled, which needn't have been stored with {@link #setPartOver} yet
     * @return those of the reserves who could still replace a concussed batter: neither in the XI as it stands, nor
     * already on and gone again in this innings
     */
    public List<Player> bench(List<Player> reserves, PartOver current) {
        Team side = battingSide(current);
        Set<Player> played = new HashSet<>(battedInOvers);
        for (BallResult ball : current.balls()) {
            played.add(ball.batter());
        }
        return reserves.stream().filter(p -> !side.players().contains(p) && !played.contains(p)).toList();
    }

    public Team getBowlingTeam() {
        return bowlingTeam;
    }

    /**
     * Gives the fielding side players who may field for any of it who's hurt.
     *
     * @param substitutes the side's players outside its XI as it stands, in the order they'd come on, which a match
     *                    has as its reserves who haven't come on before this innings
     * @return this innings
     */
    public Innings withSubstitutes(List<Player> substitutes) {
        this.substitutes = List.copyOf(substitutes);
        return this;
    }

    /**
     * Tells the innings when its evenings are, as the day-night match it's part of has them.
     *
     * @return this innings
     */
    public Innings withDayNight(DayNight dayNight) {
        this.dayNight = dayNight;
        return this;
    }

    /**
     * @return when the evenings of the day-night match it's part of are, or {@code null} if it isn't part of one
     */
    public DayNight getDayNight() {
        return dayNight;
    }

    public List<Player> getSubstitutes() {
        return substitutes;
    }

    /**
     * @return the side in the field for the next over, as {@link #fieldingSide(int)}
     */
    public Team getFieldingTeam() {
        return fieldingSide(overs.size());
    }

    /**
     * Who is in the field. A player who's hurt leaves it, and a substitute fields in their place, for as long as
     * there are substitutes: the first for whoever left first. The keeper keeps wicket hurt or not. Nobody bowls who
     * isn't in the XI, so the bowling side is still {@link #getBowlingTeam()}.
     * <p>
     * When each left isn't saved, as it follows from the overs: a bowler who broke down in this innings did so
     * bowling, so left after the last over they bowled in it, and anyone else hurt was hurt before it began.
     *
     * @param overs how many overs had been bowled before the one being fielded
     * @return the side as it fields that over, with any substitutes in place of those who've left
     */
    public Team fieldingSide(int overs) {
        if (unfit.isEmpty() || substitutes.isEmpty()) {
            return bowlingTeam;
        }
        List<Player> side = bowlingTeam.players();
        Map<Player, Integer> lastBowled = new HashMap<>();
        for (int i = 0; i < this.overs.size(); i++) {
            lastBowled.put(this.overs.get(i).bowler(), i + 1);
        }
        Map<Player, Integer> left = new HashMap<>();
        for (Player player : unfit) {
            if (player.equals(bowlingTeam.wicketkeeper()) || !side.contains(player)) {
                continue;
            }
            int since = lastBowled.getOrDefault(player, 0);
            if (since <= overs) {
                left.put(player, since);
            }
        }
        List<Player> leaving = left.keySet().stream()
                .sorted(Comparator.comparingInt((Player p) -> left.get(p)).thenComparingInt(side::indexOf))
                .toList();
        Team fielding = bowlingTeam;
        Iterator<Player> coming = substitutes.stream().filter(p -> !side.contains(p)).iterator();
        for (Player player : leaving) {
            if (!coming.hasNext()) {
                break;
            }
            fielding = fielding.withReplacement(player, coming.next());
        }
        return fielding;
    }

    @Override
    public String toString() {
        return "Innings{" +
                "runs=" + runs +
                ", wickets=" + wickets +
                ", overs=" + overs +
                ", status=" + status +
                ", battingTeam=" + battingTeam +
                ", bowlingTeam=" + bowlingTeam +
                '}';
    }

    public void addOver(Over over) {
        if (status == COMPLETE) {
            throw new UnsupportedOperationException("Cannot add overs to a complete innings");
        }
        this.status = IN_PROGRESS;
        this.partOver = null;
        this.overs.add(over);
        this.oversHandedOut = null;
        this.count(over);
        this.extractRunsAndWickets();
        if (allOut(over) || this.overs.size() >= getMaxOvers() || (runsToWin != null && runs >= runsToWin)) {
            this.status = COMPLETE;
        } else if (canDeclare() && shouldDeclare.apply(getOvers())) {
            declare();
        }

    }
    /**
     * @return whether all but one of the batting side are out, or the innings has ended with nobody left to come in, as
     * when a batter has retired hurt and can't come back
     */
    public boolean isAllOut() {
        return wickets >= getWicketsToLose()
                || (status == COMPLETE && partOver == null && !overs.isEmpty() && allOut(overs.getLast()));
    }

    private boolean allOut(Over thisOver) {
        return thisOver.nextOverNonStriker() == null || thisOver.nextOverStriker() == null;
    }

    /**
     * @return the runs this innings needs to win the match, or {@code null} if it isn't a chase
     */
    public Integer getRunsToWin() {
        return runsToWin;
    }

    /**
     * Makes this a chase: the innings ends as soon as it has scored this many runs, even part way through an over.
     */
    public void setRunsToWin(Integer runsToWin) {
        this.runsToWin = runsToWin;
    }

    /**
     * @return the most overs this innings can last: the match type's limit, unless {@link #setMaxOvers} lowered it
     */
    public int getMaxOvers() {
        return maxOvers != null ? maxOvers : matchType.getMaxOvers();
    }

    /**
     * Ends the innings after this many overs, e.g. because the match runs out of time. It can't raise the match
     * type's limit.
     */
    public void setMaxOvers(int maxOvers) {
        this.maxOvers = Math.min(maxOvers, matchType.getMaxOvers());
    }

    /**
     * Takes away overs the innings no longer has time for, e.g. because rain has eaten into a match's time, ending it
     * if it has already bowled all it now can. It does nothing to an innings that's complete, or part way through an
     * over, as time is only lost between overs.
     *
     * @param maxOvers the most overs the innings can now last; it never raises the limit
     */
    public void cutShort(int maxOvers) {
        if (status == COMPLETE || partOver != null) {
            return;
        }
        setMaxOvers(Math.min(getMaxOvers(), maxOvers));
        if (overs.size() >= getMaxOvers()) {
            status = COMPLETE;
        }
    }

    /**
     * @return the most overs one bowler may bowl in this innings, worked out from its {@linkplain #getMaxOvers() overs}
     * so that an innings cut short by time has a lower limit, or {@link Integer#MAX_VALUE} if there's no limit
     */
    public int getMaxOversPerBowler() {
        return matchType.maxOversPerBowler(getMaxOvers());
    }

    /**
     * Lowering the innings' overs with {@link #setMaxOvers} lowers the allowance too, so a bowler can be bowled out
     * by it part way through a spell. {@code MatchService} only sets the overs as the innings starts, though.
     *
     * @param bowler a player on the bowling side
     * @return whether the bowler has bowled all the overs they're allowed in this innings, which is none if they're
     * {@linkplain #isBarred barred}
     */
    public boolean hasBowledOutAllowance(Player bowler) {
        return isBarred(bowler) || oversBowledBy.getOrDefault(bowler, 0) >= getMaxOversPerBowler();
    }

    /**
     * Has the innings keep to a super over's rules. They follow from the match, so they aren't saved with the innings.
     *
     * @param batters how many of the batting side may bat, from the top of its order
     * @param barred  those of the bowling side who may not bowl, though they're fit
     * @return this innings
     */
    public Innings limitedTo(int batters, Collection<Player> barred) {
        this.battersAllowed = batters;
        this.barred = Set.copyOf(barred);
        return this;
    }

    /**
     * @return the batting side's players who may bat, in order: all of them, except in a super over
     */
    public List<Player> getBatters() {
        return batters(getBattingTeam());
    }

    private List<Player> batters(Team side) {
        List<Player> players = side.players();
        return battersAllowed >= players.size() ? players : players.subList(0, battersAllowed);
    }

    /**
     * @return how many wickets the batting side can lose before it's all out
     */
    public int getWicketsToLose() {
        return Math.min(battersAllowed, battingTeam.players().size()) - 1;
    }

    /**
     * @return whether the player may not bowl, though fit, having bowled in an earlier super over
     */
    public boolean isBarred(Player bowler) {
        return barred.contains(bowler);
    }

    /**
     * @return the bowling side's players who can't bowl in the innings, being either {@linkplain #getUnfit unfit} or
     * {@linkplain #isBarred barred}
     */
    public Set<Player> getCannotBowl() {
        Set<Player> cannot = getUnfit();
        if (barred.isEmpty()) {
            return cannot;
        }
        Set<Player> all = new HashSet<>(cannot);
        all.addAll(barred);
        return Set.copyOf(all);
    }

    public MatchType getMatchType() {
        return this.matchType;
    }

    /**
     * @return who bowled the over before last, i.e. the last over from the end the next over is bowled from, or
     * {@code null} if fewer than two overs have been bowled
     */
    public Player bowlerTwoOversAgo() {
        return overs.size() < 2 ? null : overs.get(overs.size() - 2).bowler();
    }

    /**
     * @return the over in progress, if it has been stopped part way through, e.g. for the next batter to be chosen;
     * otherwise {@code null}. Its balls count towards the runs and wickets, but not towards {@link #getOvers()}
     */
    public PartOver getPartOver() {
        return partOver;
    }

    public void setPartOver(PartOver partOver) {
        if (partOver != null && status == COMPLETE) {
            throw new UnsupportedOperationException("Cannot bowl in a complete innings");
        }
        if (partOver != null) {
            this.status = IN_PROGRESS;
        }
        this.partOver = partOver;
        this.extractRunsAndWickets();
    }

    /**
     * @return who will face the next ball: an opener, the batter on strike in the part-over, or whoever is on strike
     * at the start of the next over. {@code null} if a new batter is needed, or the side is all out
     */
    public Player nextStriker() {
        if (partOver != null) {
            return partOver.striker();
        }
        return overs.isEmpty() ? battingTeam.players().getFirst() : overs.getLast().nextOverStriker();
    }

    /**
     * @return who is at the non-striker's end for the next ball, or {@code null} if a new batter is needed there, or
     * the side is all out
     */
    public Player nextNonStriker() {
        if (partOver != null) {
            return partOver.nonStriker();
        }
        return overs.isEmpty() ? battingTeam.players().get(1) : overs.getLast().nextOverNonStriker();
    }

    /**
     * @return the batters at the crease for the next ball, striker first. A striker still to come in after a wicket
     * isn't there yet, so is left out, as is anyone once the side is all out
     */
    public List<Player> battersAtTheCrease() {
        return Stream.of(nextStriker(), nextNonStriker()).filter(Objects::nonNull).toList();
    }

    /**
     * @return the batters who are yet to come in, in batting order
     */
    public List<Player> yetToBat() {
        return yetToBat(partOver != null ? partOver : PartOver.start(null, nextStriker(), nextNonStriker()));
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet
     * @return the batters who are yet to come in, in batting order: neither out, nor at the crease. A batter who
     * retired hurt with a knock comes back into the order where they batted, once they've sat out
     * {@value #RECOVERY_BALLS} balls
     */
    public List<Player> yetToBat(PartOver current) {
        // A batter can come in at the non-striker's end and be run out there without facing a ball. The non-striker
        // isn't known for a ball built outside OverCalculator, and an end can be empty. Those nulls go into the set,
        // which is harmless, as no player equals one
        Set<Player> inCurrent = new HashSet<>();
        for (BallResult ball : current.balls()) {
            inCurrent.add(ball.batter());
            inCurrent.add(ball.nonStriker());
        }
        inCurrent.add(current.striker());
        inCurrent.add(current.nonStriker());
        Map<Player, Integer> resting = resting(current);
        int bowled = ballsInOvers + current.balls().size();
        List<Player> yetToBat = new ArrayList<>();
        for (Player player : batters(battingSide(current))) {
            if (!battedInOvers.contains(player) && !inCurrent.contains(player)) {
                yetToBat.add(player);
            } else if (resting.containsKey(player) && bowled - resting.get(player) >= RECOVERY_BALLS
                    && !player.equals(current.striker()) && !player.equals(current.nonStriker())) {
                yetToBat.add(player);
            }
        }
        return List.copyOf(yetToBat);
    }

    /**
     * @return the batters who have retired hurt with a knock and not come back yet, with how many balls of the innings
     * had been bowled when they did, once {@code current} has been bowled
     */
    private Map<Player, Integer> resting(PartOver current) {
        Map<Player, Integer> resting = restingInOvers;
        int ball = ballsInOvers;
        for (BallResult played : current.balls()) {
            ball++;
            if (resting.isEmpty() && played.retired() == null) {
                continue;
            }
            if (resting == restingInOvers) {
                resting = new HashMap<>(restingInOvers);
            }
            resting.remove(played.batter());
            resting.remove(played.nonStriker());
            if (played.retired() != null && played.retired().injury().resumes()) {
                resting.put(played.batter(), ball);
            }
        }
        return resting;
    }

    /**
     * @return how many reviews the side has left this innings, counting an over stopped part way through
     */
    public int reviewsLeft(Appeal.Side side) {
        return reviewsLeft(side, partOver);
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet, or
     *                {@code null} if there isn't one
     * @return how many reviews the side has left this innings
     */
    public int reviewsLeft(Appeal.Side side, PartOver current) {
        int lost = reviewsLostInOvers.getOrDefault(side, 0)
                + (current == null ? 0 : Appeal.reviewsLost(current.balls(), side));
        return Math.max(0, matchType.reviewsPerInnings() - lost);
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet, or
     *                {@code null} between overs
     * @return how many balls the batter has faced this innings, in the finished overs and {@code current}, not
     * counting wides
     */
    public int ballsFaced(Player batter, PartOver current) {
        int faced = facedInOvers.getOrDefault(batter, 0);
        if (current != null) {
            for (BallResult ball : current.balls()) {
                if (ball.faced() && batter.equals(ball.batter())) {
                    faced++;
                }
            }
        }
        return faced;
    }

    /**
     * A side can declare between overs, in a match where each side bats more than once, except in the final innings,
     * where it is chasing a target.
     */
    public boolean canDeclare() {
        return (status == NEW || status == IN_PROGRESS) && partOver == null && matchType.getMaxInningsesPerTeam() > 1
                && runsToWin == null;
    }

    /**
     * Ends the innings by the batting side's choice.
     *
     * @throws IllegalStateException if the side {@linkplain #canDeclare() can't declare}
     */
    public void declare() {
        if (!canDeclare()) {
            throw new IllegalStateException("The innings can't be declared");
        }
        if (getRollerForNextOver().isPresent()) {
            // The over it was for won't be bowled, and the next side's captain has their own choice to make
            rollings.removeLast();
        }
        this.declared = true;
        this.status = COMPLETE;
    }

    /**
     * @return whether the batting side ended the innings by choice, a {@linkplain #isForfeited() forfeited} one included
     */
    public boolean isDeclared() {
        return declared;
    }

    /**
     * Gives the innings up without batting. The Laws count it as completed, and as nothing else tells it from a
     * declaration made before a ball is bowled, that's what it is here.
     *
     * @throws IllegalStateException if the side has begun to bat, or {@linkplain #canDeclare() can't declare}
     */
    public void forfeit() {
        if (status != NEW) {
            throw new IllegalStateException("Only an innings that hasn't begun can be forfeited");
        }
        declare();
    }

    /**
     * @return whether the batting side gave the innings up without a ball being bowled
     */
    public boolean isForfeited() {
        return declared && overs.isEmpty();
    }

    /**
     * @return how the batter has been told to play this innings; {@link BattingAggression#NEUTRAL} until told otherwise
     */
    public BattingAggression getAggression(Player batter) {
        return aggression.getOrDefault(batter, BattingAggression.NEUTRAL);
    }

    public void setAggression(Player batter, BattingAggression batterAggression) {
        aggression.put(batter, batterAggression);
    }

    /**
     * @return the phase of the next over, or of the one in progress if one is
     */
    public InningsPhase phase() {
        return InningsPhase.of(matchType, getMaxOvers(), overs.size());
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet, or
     *                {@code null} if there isn't one
     * @return how many balls have been bowled in the innings, wides and no-balls included
     */
    public int ballsBowled(PartOver current) {
        return ballsInOvers + (current == null ? 0 : current.balls().size());
    }

    /**
     * @return the field set for the next ball, or empty if none has been set, in which case the side has the
     * {@linkplain FieldPreset#STANDARD standard} field of the moment
     */
    public Optional<FieldSetting> getField() {
        return fieldAt(ballsBowled(partOver));
    }

    /**
     * @param ball the index, from 0, of a ball of the innings
     * @return the field set for that ball, or empty if none had been set by then
     */
    public Optional<FieldSetting> fieldAt(int ball) {
        for (int i = fieldChanges.size() - 1; i >= 0; i--) {
            if (fieldChanges.get(i).ball() <= ball) {
                return Optional.of(fieldChanges.get(i).setting());
            }
        }
        return Optional.empty();
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet
     * @return where the fielders stand for its next ball: the field set, or the standard one for the phase and bowler
     */
    public Field fieldFor(PartOver current) {
        BowlingStyle style = current.bowler().bowlingAttributes().style();
        return fieldAt(ballsBowled(current)).map(FieldSetting::field)
                .orElseGet(() -> FieldPreset.STANDARD.field(phase(), style).thinnedTo(bowlingTeam.fielders()));
    }

    public ImmutableList<FieldChange> getFieldChanges() {
        return ImmutableList.copyOf(fieldChanges);
    }

    /**
     * Sets the field from the next ball. Whether the field is legal is for the caller to check, with
     * {@code FieldRestrictions}.
     */
    public void setField(FieldSetting setting) {
        setField(setting, partOver);
    }

    /**
     * As {@link #setField(FieldSetting)}, for an over in progress. Setting the field that's already set changes
     * nothing. Any change recorded for this ball or a later one is replaced.
     *
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet, or
     *                {@code null} if there isn't one
     */
    public void setField(FieldSetting setting, PartOver current) {
        Objects.requireNonNull(setting, "setting");
        int ball = ballsBowled(current);
        // The changes are in the order of their balls, so those to replace are the last ones, and a simulated match,
        // which sets a field every over, needn't go through every change of the innings each time
        while (!fieldChanges.isEmpty() && fieldChanges.getLast().ball() >= ball) {
            fieldChanges.removeLast();
        }
        if (fieldChanges.isEmpty() || !fieldChanges.getLast().setting().equals(setting)) {
            fieldChanges.add(new FieldChange(ball, setting));
        }
    }

    /**
     * @return the fields kept for bowlers, to be set again when they bowl
     */
    public Map<Player, FieldSetting> getKeptFields() {
        return Map.copyOf(keptFields);
    }

    public void keepField(Player bowler, FieldSetting setting) {
        keptFields.put(Objects.requireNonNull(bowler, "bowler"), Objects.requireNonNull(setting, "setting"));
    }

    public void forgetField(Player bowler) {
        keptFields.remove(bowler);
    }

    /**
     * Has the side bowling make its own new-ball calls, as the user's side does, rather than the engine's rule: it
     * keeps the old ball until it {@linkplain #takeNewBall() takes} a new one. Only a multi-day match has a new ball
     * to take, but it does no harm in another.
     *
     * @return this innings
     */
    public Innings chooseNewBalls() {
        if (newBallsTaken == null) {
            newBallsTaken = new ArrayList<>();
        }
        return this;
    }

    /**
     * @return the new-ball calls the side bowling has made for itself, or {@code null} if the engine's rule makes them
     */
    public NewBallCalls getNewBallCalls() {
        return newBallsTaken == null ? null
                : new NewBallCalls(newBallsTaken, Math.min(newBallCallsThrough, overs.size()));
    }

    /**
     * The side bowling, which makes its own calls, takes a new ball for the next over. The caller checks that one is
     * due, as only the engine knows how old the ball is.
     */
    public void takeNewBall() {
        if (newBallsTaken == null) {
            throw new IllegalStateException("The engine's rule takes this side's new balls");
        }
        if (partOver != null) {
            throw new IllegalStateException("A new ball is only taken between overs");
        }
        if (overs.isEmpty()) {
            throw new IllegalStateException("The innings has a new ball already");
        }
        if (newBallsTaken.isEmpty() || newBallsTaken.getLast() != overs.size()) {
            newBallsTaken.add(overs.size());
        }
    }

    /**
     * Has the batting side's captain asked for a roller whenever they may have one, which {@code Match} says. It draws
     * and changes nothing until they choose one.
     *
     * @return this innings
     */
    public Innings offerRollers() {
        if (rollings == null) {
            rollings = new ArrayList<>();
        }
        return this;
    }

    /**
     * @return whether the batting side's captain is asked for a roller in this innings
     */
    public boolean isRollable() {
        return rollings != null;
    }

    /**
     * @return the batting side's choices of roller so far, in order, with those of no roller among them
     */
    public List<Rolled> getRollings() {
        return rollings == null ? List.of() : List.copyOf(rollings);
    }

    /**
     * @return the roller chosen for the over about to begin, which may still be changed, or empty if none has been
     */
    public Optional<Roller> getRollerForNextOver() {
        return rollings == null || rollings.isEmpty() || partOver != null || status == COMPLETE
                || rollings.getLast().over() != overs.size()
                ? Optional.empty() : Optional.of(rollings.getLast().roller());
    }

    /**
     * Rolls the pitch before the next over, in place of any roller already chosen for it. The caller checks that one
     * is allowed then, as only the match knows ({@code Match.isRollerOnOffer}).
     *
     * @param roller  the roller, or {@link Roller#NONE} to leave the pitch as it is
     * @param elapsed how much of the match's time has gone, in overs
     */
    public void roll(Roller roller, int elapsed) {
        if (rollings == null) {
            throw new IllegalStateException("The pitch isn't rolled in this innings");
        }
        if (partOver != null || status == COMPLETE) {
            throw new IllegalStateException("The pitch is only rolled before an over");
        }
        Rolled rolled = new Rolled(overs.size(), elapsed, roller);
        if (getRollerForNextOver().isPresent()) {
            rollings.removeLast();
        }
        rollings.add(rolled);
    }

    /**
     * @return the fielding side's players who are hurt, in this innings or earlier in the match, so bowl no more in it
     */
    public Set<Player> getUnfit() {
        return Set.copyOf(unfit);
    }

    /**
     * A bowler who is hurt bowls no more, unless nobody who is fit may bowl the next over, as the match couldn't go on
     * otherwise. It takes a short side to come to that: a full one has bowlers to spare.
     *
     * @return whether the player is hurt and there's somebody fit to bowl instead
     */
    public boolean isTooHurtToBowl(Player bowler) {
        Player last = overs.isEmpty() ? null : overs.getLast().bowler();
        return unfit.contains(bowler) && bowlingTeam.players().stream()
                .anyMatch(player -> !unfit.contains(player) && !player.equals(last)
                        && !player.equals(bowlingTeam.wicketkeeper()) && !hasBowledOutAllowance(player));
    }

    /**
     * Stops a fielder bowling again in the innings, as they're hurt. Only a bowler is hurt during an innings, by
     * their bowling, and anyone else before it began, which is how {@link #fieldingSide} knows when each left the
     * field: a fielder hurt in the field would need when it happened saving.
     */
    public void injure(Player bowler) {
        unfit.add(Objects.requireNonNull(bowler, "bowler"));
    }
}
