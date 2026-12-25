package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Keeps a bowler on until they're tired (see {@link Workload}), bowling through a little more tiredness for each
 * wicket they take in the spell, then brings on the best rested bowler who didn't bowl either of the last two overs or
 * the last spell from this end. If nobody is rested, it brings on whoever it expects to bowl best, tiredness and all.
 * In limited-overs cricket it takes a bowler off as soon as they've bowled their allowance, and if that leaves nobody
 * fresh, it brings back the best bowler who still has overs left.
 * <p>
 * Who counts as best follows two cricketers' rules of thumb. A pitch helps the seamers while it's fresh, early in
 * the match, and the spinners once it's worn, late on. And seamers should bowl first thing in the morning, while
 * there's still moisture in the pitch. These are judgements from the stage of the match, not from the pitch itself,
 * so the chooser can be wrong about the conditions, as a real captain can.
 * <p>
 * It also prefers a spinner who turns the ball away from the batters at the crease, as captains bring on an
 * off-spinner to left-handers. That only counts when a new bowler comes on: a bowler isn't taken off mid-spell
 * because the batters have changed.
 * <p>
 * In the same way it prefers a quick bowler when a batter at the crease is weak against the short ball, the quicker the
 * bowler the more so, and a seamer or a spinner when a batter at the crease is weak against seam or spin. Those too
 * only count when a new bowler comes on.
 * <p>
 * It prefers a spinner, too, when they'd be bowling at rough outside the off stump of a batter at the crease. Which
 * end the over is bowled from decides which rough that is.
 * <p>
 * It remembers who has got the batters at the crease out before (see {@link MatchStage#history()}), and brings on
 * the bowler who has done it more than once. That too only counts when a new bowler comes on.
 * <p>
 * It also plays to its bowlers' strengths (see {@link BowlerStrengths}): the weather, the new or old ball, the pitch
 * it expects, and a need to build pressure. Like the matchup, these only count when a new bowler comes on.
 * <p>
 * In a match the new ball goes to the seamers, as it does in almost every innings of real cricket, unless the pitch is
 * a dustbowl (see {@link #NEW_BALL_SEAM_PREFERENCE}). Like the rest, that only counts when a new bowler comes on.
 * <p>
 * It's told the {@link MatchStage}, which any captain can see, but never how the pitch is actually playing:
 * like a real captain, it has to judge the conditions from what's commonly known about how pitches wear. An innings
 * outside a match passes {@link MatchStage#NO_MATCH}, explicitly, so a caller can't forget the stage by accident.
 */
public final class BasedOnPreviousSpellBowlerChooser {

    /**
     * How far the chooser's preference swings between seam and spin over a multi-day match, in rating points. It
     * scales with the distance from halfway: at the start a seamer is credited with half of this, 5 points, and a
     * spinner debited with the same, and at the end the reverse. So at either end a bowler of the favoured style is
     * preferred over one rated up to this many points higher. Halfway through it credits nobody, so a choice outside a
     * match is just by rating. A one-day pitch wears less (see {@link PitchAttributes#ONE_DAY_WEAR}), and the
     * preference swings less with it. It was twice this when spin rose twice as steeply over a match, and spinners
     * then bowled more than a third of a Test's fourth-innings overs and fewer than a sixth of its first's.
     */
    static final double PREFERENCE_PER_PROGRESS = 10;

    /**
     * Rating points the chooser credits a seamer with in the first session of a day. It's smaller than the swing over
     * the match, as the morning only freshens the pitch a little, so late in a Test a spinner still bowls in the
     * morning unless the seamer is close to as good.
     */
    static final double MORNING_SEAM_PREFERENCE = 5;

    /**
     * How tired (see {@link Workload}) a bowler gets before the chooser takes them off: after five overs for a fresh
     * fast bowler, six for a medium-fast one, and a dozen for a spinner, who puts less into each over.
     */
    static final double REST_AT = 2.8;

    /**
     * A bowler this far into a spell or less (see {@link Workload.Tiredness#spell()}) keeps going however much they've
     * bowled before, so that one carrying a heavy workload still gets three overs rather than one at a time.
     */
    static final double SHORT_SPELL = 1.5;

    /**
     * How much more tiredness the chooser lets a bowler bowl through for each wicket they've taken in the spell, as a
     * captain keeps a bowler on while they're taking wickets: about one more over for a fast bowler.
     */
    static final double WICKET_LEEWAY = 0.6;

    /**
     * How far a bowler's last spell must have worn off (see {@link Workload.Tiredness#spell()}) before the chooser
     * starts a new one with them: three overs' rest after a fast bowler's five-over spell, or just a lunch or tea
     * break. Only the spell counts, so a bowler who has bowled a lot today still comes back, but tires sooner.
     */
    static final double RESTED_AT = 1;

    /**
     * Rating points the chooser credits a spinner with when they turn the ball away from both batters at the crease,
     * or half that when only one. It matches what turning the ball away is worth in
     * {@code AttributeBasedBallCalculator}, so the captain judges the matchup about right; with the other calculators
     * it's only a captain's hunch.
     */
    static final double TURNING_AWAY_PREFERENCE = 5;

    /**
     * Rating points the chooser credits a spinner with when there's rough worth aiming at outside the off stumps of
     * both batters at the crease, or half that when only one. It's more than turning the ball away is worth, as the
     * rough does more for a spinner than the angle does.
     */
    static final double ROUGH_PREFERENCE = 10;

    /**
     * Rating points the chooser credits a spinner with in a limited-overs innings' middle overs, and debits them with
     * at the death. Captains bowl their spinners through the middle, when the field is spread and taking pace off the
     * ball is hardest to score off, and keep their seamers' overs for the end. Without it, spinners came on late in
     * the innings, so a chase that was won early never saw their overs, and they took under a fifth of a T20's
     * wickets.
     */
    static final double MIDDLE_OVERS_SPIN_PREFERENCE = 30;

    /**
     * Rating points the chooser credits a seamer with for the first overs of a new ball in a match, which settles who
     * opens the bowling (and who takes a second new ball). Captains open with seam almost whatever the state of the
     * match, and the rest of the chooser's judgement didn't make them: in four-day fixtures between generated county
     * sides, a spinner bowled one of the first two overs of over half the second innings and of most of the third and
     * fourth, where the worn pitch credits spin. With 20 it was still nearly a third of the third innings, as the
     * other conditions can take much of the credit back from a seamer who isn't suited to them (see
     * {@link BowlerStrengths}).
     * With this, a spinner opens only when far better than every seamer: in five of those innings in 230 away from
     * dustbowls. It doesn't count on a dustbowl, which everyone can see will turn from the start. An innings outside a
     * match is left to the ratings, as before.
     */
    static final double NEW_BALL_SEAM_PREFERENCE = 30;

    /**
     * How many overs old a new ball is while {@link #NEW_BALL_SEAM_PREFERENCE} counts: the opening pair's first overs.
     */
    static final int OPENING_OVERS = 2;

    /**
     * Rating points the chooser credits a bowler with for each time after the first that they've got a batter at the
     * crease out before, as once proves nothing.
     */
    static final double HISTORY_PREFERENCE = 3;

    /** The most times after the first that count, so that a long history doesn't outweigh everything else. */
    static final int HISTORY_COUNTED = 3;

    /**
     * The share of an over's balls each batter at the crease is expected to face, so how much of a weakness of theirs
     * the chooser counts.
     */
    private static final double SHARE_OF_THE_OVER = 0.5;

    /**
     * What has followed the bowlers' tiredness through the innings being played, or {@code null} to work it out from
     * every over each time.
     */
    private final Workload.Following following;
    /** What has followed the balls the innings has used, or {@code null} likewise. */
    private final NewBallRule.Following newBall;

    /**
     * A chooser that keeps nothing between choices, so can be shared.
     */
    public BasedOnPreviousSpellBowlerChooser() {
        this.following = null;
        this.newBall = null;
    }

    /**
     * A chooser for whoever plays a whole innings over by over on one thread: it follows the bowlers' tiredness and
     * the balls the innings has used from one choice to the next rather than reading every over before each. It
     * chooses exactly as one that doesn't.
     */
    public BasedOnPreviousSpellBowlerChooser(Workload.Following following) {
        this.following = Objects.requireNonNull(following, "following");
        this.newBall = new NewBallRule.Following();
    }

    /**
     * Chooses the computer's bowler for the next over, from its team and the overs bowled so far in the innings.
     *
     * @param maxOversPerBowler the most overs one bowler may bowl in the innings, as
     *                          {@code Innings.getMaxOversPerBowler()} gives it; the chooser never picks a bowler who
     *                          has bowled them all
     * @param batters           the batters at the crease for the start of the over, as
     *                          {@code Innings.battersAtTheCrease()} gives them, so the chooser can pick a bowler who
     *                          suits them. It may be empty (once the side is all out, say), and then no matchup counts
     * @return the bowler for the next over
     */
    public Player choose(Team team, ImmutableList<Over> previousOvers, int maxOversPerBowler, MatchStage stage,
                         List<Player> batters) {
        return choose(team, previousOvers, maxOversPerBowler, stage, batters, Set.of());
    }

    /**
     * As {@link #choose(Team, ImmutableList, int, MatchStage, List)}, leaving out bowlers who can't bowl, such as one
     * who has been injured. If that leaves nobody to bowl the over, they're considered after all, as the match can't
     * go on otherwise.
     */
    public Player choose(Team team, ImmutableList<Over> previousOvers, int maxOversPerBowler, MatchStage stage,
                         List<Player> batters, Set<Player> unfit) {
        return choose(team, previousOvers, maxOversPerBowler, stage, batters, unfit, -1);
    }

    /**
     * As {@link #choose(Team, ImmutableList, int, MatchStage, List, Set)}, for a captain who knows which ball the side
     * will bowl with, as one who may keep the old ball beyond the rule's call, or whose user does, does.
     *
     * @param ballAge how many overs old the ball for the next over is, or -1 for the rule's call
     */
    public Player choose(Team team, ImmutableList<Over> previousOvers, int maxOversPerBowler, MatchStage stage,
                         List<Player> batters, Set<Player> unfit, int ballAge) {
        int size = previousOvers.size();
        Player lastBowlerOtherEnd = size >= 1 ? previousOvers.get(size - 1).bowler() : null;
        Player lastBowlerThisEnd = size >= 2 ? previousOvers.get(size - 2).bowler() : null;
        Player lastButOneBowlerThisEnd = size >= 3 ? previousOvers.get(size - 3).bowler() : null;
        Workload workload = stage.workload();
        Map<Player, Workload.Tiredness> tiredness = following == null
                ? workload.tiredness(team.players(), previousOvers)
                : workload.tiredness(team.players(), previousOvers, following);
        // Counted once for the whole side, rather than from every over for each player, and not at all while there
        // have been too few overs for anyone to have bowled their share, as in a match with no limit
        Map<Player, Integer> oversBowled = new HashMap<>();
        if (size >= maxOversPerBowler) {
            for (Over over : previousOvers) {
                oversBowled.merge(over.bowler(), 1, Integer::sum);
            }
        }

        // A bowler who has used up their overs comes off, even part way through a spell
        List<Player> eligible = new ArrayList<>(team.players().size());
        for (Player player : team.players()) {
            if (!player.equals(team.wicketkeeper())
                    && !player.equals(lastBowlerOtherEnd)
                    && !unfit.contains(player)
                    && oversBowled.getOrDefault(player, 0) < maxOversPerBowler) {
                eligible.add(player);
            }
        }
        if (eligible.isEmpty() && !unfit.isEmpty()) {
            return choose(team, previousOvers, maxOversPerBowler, stage, batters, Set.of(), ballAge);
        }
        if (lastBowlerThisEnd != null && eligible.contains(lastBowlerThisEnd)
                && (tiredness.get(lastBowlerThisEnd).spell() < SHORT_SPELL
                || tiredness.get(lastBowlerThisEnd).total()
                < REST_AT + WICKET_LEEWAY * wicketsInSpell(previousOvers, lastBowlerThisEnd))) {
            return lastBowlerThisEnd;
        }
        // Only a new bowler is compared with the rest, so neither matchups nor strengths end a spell
        int age = ballAge >= 0 ? ballAge : (newBall == null ? NewBallRule.ballFor(stage.matchType(), previousOvers)
                : newBall.ballFor(stage.matchType(), previousOvers)).age();
        ToDoubleFunction<Player> conditions = BowlerStrengths.preference(stage, previousOvers, age);
        ToDoubleFunction<Player> strengths = p -> conditions.applyAsDouble(p)
                + newBallPreference(p.bowlingAttributes(), stage, age)
                + deathPreference(p.bowlingAttributes(), stage, size)
                + historyPreference(p, stage, batters);
        double rough = roughPreference(stage, End.of(size).opposite(), batters);
        List<Player> available = sortByBowling(eligible, stage, batters, tiredness,
                p -> strengths.applyAsDouble(p)
                        + (p.bowlingAttributes().style().isSpin() ? rough + phasePreference(stage, size) : 0));
        // If nobody is rested, whoever is expected to bowl best, tiredness and all, comes on. Late in a
        // limited-overs innings everyone fresh may have bowled out, so fall back to whoever is left, even if they've
        // just come off. As the list is best first, that brings on part-timers in order of rating. Someone is always
        // left: even the seven non-keepers of the shortest side, allowed a fifth of the overs each, could bowl more
        // than there are, though it may take one who's hurt
        Player bestNotJustOff = null;
        for (Player player : available) {
            if (player.equals(lastBowlerThisEnd) || player.equals(lastButOneBowlerThisEnd)) {
                continue;
            }
            if (tiredness.get(player).spell() <= RESTED_AT) {
                return player;
            }
            if (bestNotJustOff == null) {
                bestNotJustOff = player;
            }
        }
        if (bestNotJustOff != null) {
            return bestNotJustOff;
        }
        if (available.isEmpty()) {
            throw new IllegalStateException("Nobody in " + team.name() + " can bowl the next over");
        }
        return available.getFirst();
    }

    /**
     * @return what the bowler is credited with for having got these batters out before
     */
    static double historyPreference(Player bowler, MatchStage stage, List<Player> batters) {
        if (stage.history().nothingKnown()) {
            return 0;
        }
        return batters.stream()
                .mapToInt(batter -> stage.history().of(batter.name(), bowler.name()).times())
                .mapToDouble(times -> Math.clamp(times - 1, 0, HISTORY_COUNTED) * HISTORY_PREFERENCE)
                .sum();
    }

    /**
     * What a spinner is worth for the next over in a limited-overs match, by the phase of the innings: credited with
     * {@link #MIDDLE_OVERS_SPIN_PREFERENCE} in the middle overs and debited with as much at the death. An innings
     * outside a match, as the batch simulator plays it, has no phases worth planning for, so it credits nobody there.
     *
     * @param oversBowled the overs bowled so far in the innings
     */
    static double phasePreference(MatchStage stage, int oversBowled) {
        if (!stage.inMatch() || stage.matchType().isMultiDay()) {
            return 0;
        }
        return switch (InningsPhase.of(stage.matchType(), stage.matchType().getMaxOvers(), oversBowled)) {
            case MIDDLE_OVERS -> MIDDLE_OVERS_SPIN_PREFERENCE;
            case DEATH_OVERS -> -MIDDLE_OVERS_SPIN_PREFERENCE;
            case POWERPLAY, NONE -> 0;
        };
    }

    /**
     * What a bowler is credited with in the death overs of a limited-overs match: what their death bowling adds to
     * their rating there (see {@link AttributeBasedBallCalculator#deathRating}), so a captain brings on their death
     * bowlers at the end, and nothing elsewhere. An innings outside a match credits nobody, as with
     * {@link #phasePreference}.
     *
     * @param oversBowled the overs bowled so far in the innings
     */
    static double deathPreference(BowlingAttributes bowling, MatchStage stage, int oversBowled) {
        if (!stage.inMatch() || stage.matchType().isMultiDay()) {
            return 0;
        }
        return AttributeBasedBallCalculator.deathRating(bowling,
                InningsPhase.of(stage.matchType(), stage.matchType().getMaxOvers(), oversBowled));
    }

    /**
     * What a bowler is credited with for taking a new ball: {@link #NEW_BALL_SEAM_PREFERENCE} for a seamer in its first
     * {@link #OPENING_OVERS} overs in a match not played on a dustbowl, and nothing otherwise.
     *
     * @param ballAge how many overs old the ball is
     */
    static double newBallPreference(BowlingAttributes bowling, MatchStage stage, int ballAge) {
        if (!stage.inMatch() || bowling.style().isSpin() || ballAge >= OPENING_OVERS
                || stage.pitch().type() == PitchType.DUSTBOWL) {
            return 0;
        }
        return NEW_BALL_SEAM_PREFERENCE;
    }

    /**
     * @return the wickets the bowler has taken in their current spell from this end
     */
    private static long wicketsInSpell(ImmutableList<Over> previousOvers, Player bowler) {
        long wickets = 0;
        for (int i = previousOvers.size() - 2; i >= 0 && previousOvers.get(i).bowler().equals(bowler); i -= 2) {
            for (BallResult ball : previousOvers.get(i).ballResults()) {
                wickets += ball.wicket() ? 1 : 0;
            }
        }
        return wickets;
    }

    /**
     * Best first, by how well each is expected to bowl the next over, tiredness included. The sort is stable, so
     * bowlers the chooser rates equally stay in team order.
     */
    private static List<Player> sortByBowling(List<Player> players, MatchStage stage, List<Player> batters,
                                              Map<Player, Workload.Tiredness> tiredness,
                                              ToDoubleFunction<Player> strengths) {
        // Each is rated once and put in behind those rated as highly, where a comparator rated two for every comparison
        Player[] sorted = new Player[players.size()];
        double[] ratings = new double[players.size()];
        for (int placed = 0; placed < sorted.length; placed++) {
            Player player = players.get(placed);
            double rating = expectedRating(player, stage, batters) + strengths.applyAsDouble(player)
                    - Workload.ratingCost(tiredness.get(player).total());
            int at = placed;
            while (at > 0 && Double.compare(rating, ratings[at - 1]) > 0) {
                sorted[at] = sorted[at - 1];
                ratings[at] = ratings[at - 1];
                at--;
            }
            sorted[at] = player;
            ratings[at] = rating;
        }
        return List.of(sorted);
    }

    /**
     * @param pitchingAt the end the next over's balls will land at
     * @return the rating points the rough there is worth to a spinner against these batters
     */
    private static double roughPreference(MatchStage stage, End pitchingAt, List<Player> batters) {
        long exposed = batters.stream()
                .filter(batter -> stage.footmarks().patches().stream()
                        .anyMatch(r -> r.end() == pitchingAt
                                && TargetChooser.worthAimingAt(r, batter.battingAttributes().hand(),
                                WideLines.of(stage.matchType()))))
                .count();
        return exposed * ROUGH_PREFERENCE / 2;
    }

    /**
     * How good the chooser expects the bowler to be at this stage of the match, against these batters.
     */
    static double expectedRating(Player bowler, MatchStage stage, List<Player> batters) {
        BowlingAttributes bowling = bowler.bowlingAttributes();
        int rating = bowling.overallRating();
        if (bowling.style().isSpin()) {
            long turnedAwayFrom = batters.stream()
                    .filter(batter -> bowling.turnsAwayFrom(batter.battingAttributes().hand()))
                    .count();
            return rating + pitchPreference(bowling, stage) + turnedAwayFrom * TURNING_AWAY_PREFERENCE / 2
                    + stylePreference(bowling, batters);
        }
        return rating + pitchPreference(bowling, stage) + shortBallPreference(bowling, batters, stage)
                + stylePreference(bowling, batters);
    }

    /**
     * Rating points the chooser credits a bowler with for the weaknesses against their kind of bowling, seam or spin,
     * of the batters at the crease. {@code AttributeBasedBallCalculator} counts a batter's ability against the
     * bowler's kind for half of each edge, so a batter that many points weaker against it than overall loses half as
     * many from each, and each counts for their {@link #SHARE_OF_THE_OVER} of that. As with the short ball, a strength
     * costs nothing, as a captain looks for a weakness to attack.
     */
    private static double stylePreference(BowlingAttributes bowling, List<Player> batters) {
        return batters.stream()
                .mapToDouble(batter -> {
                    BattingAttributes batting = batter.battingAttributes();
                    int against = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
                    return Math.max(0, batting.overallRating() - against) / 2.0 * SHARE_OF_THE_OVER;
                })
                .sum();
    }

    /**
     * What the captain expects the pitch to be worth to a bowler of this style, judging from the stage of the match.
     */
    static double pitchPreference(BowlingAttributes bowling, MatchStage stage) {
        double spinFavoured = (Math.clamp(stage.progress(), 0, 1) - MatchStage.NO_MATCH.progress())
                * PREFERENCE_PER_PROGRESS * (stage.matchType().isMultiDay() ? 1 : PitchAttributes.ONE_DAY_WEAR);
        if (bowling.style().isSpin()) {
            return spinFavoured;
        }
        return -spinFavoured + (stage.firstSession() ? MORNING_SEAM_PREFERENCE : 0);
    }

    /**
     * Rating points the chooser credits a bowler with for the weaknesses against the short ball of the batters at the
     * crease. Each counts for their {@link #SHARE_OF_THE_OVER} of what {@code AttributeBasedBallCalculator} takes off
     * their edge against this bowler, which grows with the bowler's speed. A batter strong against the short ball costs
     * nothing, as a captain looks for a weakness to attack.
     */
    private static double shortBallPreference(BowlingAttributes bowling, List<Player> batters, MatchStage stage) {
        return batters.stream()
                .mapToDouble(batter -> Math.max(0,
                        -AttributeBasedBallCalculator.shortBallEdge(batter.battingAttributes(), bowling,
                                stage.category()))
                        * SHARE_OF_THE_OVER)
                .sum();
    }
}
