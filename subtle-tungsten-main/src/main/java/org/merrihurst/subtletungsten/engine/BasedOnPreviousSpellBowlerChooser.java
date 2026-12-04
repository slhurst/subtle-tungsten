package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * Keeps a bowler on for a spell of five overs, one more for each wicket they take in it, then brings on the best
 * bowler who didn't bowl either of the last two overs or the last spell from this end. In limited-overs cricket it
 * takes a bowler off as soon as they've bowled their allowance, and if that leaves nobody fresh, it brings back the
 * best bowler who still has overs left.
 * <p>
 * Who counts as best follows two cricketers' rules of thumb. A pitch helps the seamers while it's fresh, early in
 * the match, and the spinners once it's worn, late on. And seamers should bowl first thing in the morning, while
 * there's still moisture in the pitch. These are judgements from the stage of the match, not from the pitch itself,
 * so the chooser can be wrong about the conditions, as a real captain can.
 * <p>
 * It also prefers a spinner who turns the ball away from the batters at the crease, as captains bring on an
 * off-spinner to left-handers. That only counts when a new bowler comes on: a bowler isn't taken off mid-spell
 * because the batters have changed.
 */
@Component
public class BasedOnPreviousSpellBowlerChooser implements BowlerChooser {

    /**
     * How far the chooser's preference swings between seam and spin over the match, in rating points. It scales with
     * the distance from halfway: at the start a seamer is credited with half of this, 10 points, and a spinner
     * debited with the same, and at the end the reverse. So at either end a bowler of the favoured style is preferred
     * over one rated up to this many points higher. Halfway through it credits nobody, so a choice outside a match is
     * just by rating.
     */
    static final double PREFERENCE_PER_PROGRESS = 20;

    /**
     * Rating points the chooser credits a seamer with in the first session of a day. It's smaller than the swing over
     * the match, as the morning only freshens the pitch a little, so late in a Test a spinner still bowls in the
     * morning unless the seamer is close to as good.
     */
    static final double MORNING_SEAM_PREFERENCE = 5;

    /**
     * Rating points the chooser credits a spinner with when they turn the ball away from both batters at the crease,
     * or half that when only one. It matches what turning the ball away is worth in
     * {@code AttributeBasedBallCalculator}, so the captain judges the matchup about right; with the other calculators
     * it's only a captain's hunch.
     */
    static final double TURNING_AWAY_PREFERENCE = 5;

    @Override
    public Player choose(Team team, ImmutableList<Over> previousOvers, int maxOversPerBowler, MatchStage stage,
                         List<Player> batters) {
        int size = previousOvers.size();
        Player lastBowlerOtherEnd = size >= 1 ? previousOvers.get(size - 1).bowler() : null;
        Player lastBowlerThisEnd = size >= 2 ? previousOvers.get(size - 2).bowler() : null;
        Player lastButOneBowlerThisEnd = size >= 3 ? previousOvers.get(size - 3).bowler() : null;

        // A bowler who has used up their overs comes off, even part way through a spell
        List<Player> available = sortTeamByBowling(team, stage, batters).stream()
                .filter(player -> !player.equals(team.wicketkeeper())
                        && !player.equals(lastBowlerOtherEnd)
                        && oversBowled(player, previousOvers) < maxOversPerBowler)
                .toList();
        if (!newBowlerNeeded(previousOvers, lastBowlerThisEnd) && available.contains(lastBowlerThisEnd)) {
            return lastBowlerThisEnd;
        }
        // Late in a limited-overs innings everyone fresh may have bowled out, so fall back to whoever is left, even if
        // they've just come off. As the list is best first, that brings on part-timers in order of rating. Someone is
        // always left: ten non-keepers allowed a fifth of the overs each could bowl twice as many as there are
        return available.stream()
                .filter(player -> !player.equals(lastBowlerThisEnd) && !player.equals(lastButOneBowlerThisEnd))
                .findFirst()
                .or(() -> available.stream().findFirst())
                .orElseThrow(() -> new IllegalStateException("Nobody in " + team.name() + " can bowl the next over"));
    }

    private static long oversBowled(Player bowler, ImmutableList<Over> previousOvers) {
        return previousOvers.stream().filter(over -> over.bowler().equals(bowler)).count();
    }

    private boolean newBowlerNeeded(ImmutableList<Over> previousOvers, Player lastBowler) {
        if (lastBowler == null) {
            return true;
        }
        ImmutableList.Builder<Over> spellBuilder = ImmutableList.builder();
        for (int i = previousOvers.size() - 2; i >= 0; i -= 2) {
            Over over = previousOvers.get(i);
            if (!over.bowler().equals(lastBowler)) {
                break;
            }
            spellBuilder.add(over);
        }
        ImmutableList<Over> spell = spellBuilder.build();

        long wickets = spell.stream().flatMap(o -> o.ballResults().stream()).filter(BallResult::wicket).count();

        return spell.size() >= 5 + wickets;
    }

    /**
     * The sort is stable, so bowlers the chooser rates equally stay in team order.
     */
    private static List<Player> sortTeamByBowling(Team team, MatchStage stage, List<Player> batters) {
        Comparator<Player> bestFirst = Comparator.comparingDouble((Player p) -> expectedRating(p, stage, batters))
                .reversed();
        return team.players().stream().sorted(bestFirst).toList();
    }

    /**
     * How good the chooser expects the bowler to be at this stage of the match, against these batters.
     */
    static double expectedRating(Player bowler, MatchStage stage, List<Player> batters) {
        double spinFavoured = (Math.clamp(stage.progress(), 0, 1) - MatchStage.NO_MATCH.progress())
                * PREFERENCE_PER_PROGRESS;
        BowlingAttributes bowling = bowler.bowlingAttributes();
        int rating = bowling.overallRating();
        if (bowling.style().isSpin()) {
            long turnedAwayFrom = batters.stream()
                    .filter(batter -> bowling.turnsAwayFrom(batter.battingAttributes().hand()))
                    .count();
            return rating + spinFavoured + turnedAwayFrom * TURNING_AWAY_PREFERENCE / 2;
        }
        return rating - spinFavoured + (stage.firstSession() ? MORNING_SEAM_PREFERENCE : 0);
    }
}
