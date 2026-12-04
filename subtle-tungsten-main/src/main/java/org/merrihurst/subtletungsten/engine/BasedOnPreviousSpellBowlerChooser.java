package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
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

    @Override
    public Player choose(Team team, ImmutableList<Over> previousOvers, int maxOversPerBowler, MatchStage stage) {
        int size = previousOvers.size();
        Player lastBowlerOtherEnd = size >= 1 ? previousOvers.get(size - 1).bowler() : null;
        Player lastBowlerThisEnd = size >= 2 ? previousOvers.get(size - 2).bowler() : null;
        Player lastButOneBowlerThisEnd = size >= 3 ? previousOvers.get(size - 3).bowler() : null;

        // A bowler who has used up their overs comes off, even part way through a spell
        List<Player> available = sortTeamByBowling(team, stage).stream()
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
    private static List<Player> sortTeamByBowling(Team team, MatchStage stage) {
        Comparator<Player> bestFirst = Comparator.comparingDouble((Player p) -> expectedRating(p, stage)).reversed();
        return team.players().stream().sorted(bestFirst).toList();
    }

    /**
     * How good the chooser expects the bowler to be at this stage of the match.
     */
    static double expectedRating(Player bowler, MatchStage stage) {
        double spinFavoured = (Math.clamp(stage.progress(), 0, 1) - MatchStage.NO_MATCH.progress())
                * PREFERENCE_PER_PROGRESS;
        int rating = bowler.bowlingAttributes().overallRating();
        if (bowler.bowlingAttributes().style().isSpin()) {
            return rating + spinFavoured;
        }
        return rating - spinFavoured + (stage.firstSession() ? MORNING_SEAM_PREFERENCE : 0);
    }
}
