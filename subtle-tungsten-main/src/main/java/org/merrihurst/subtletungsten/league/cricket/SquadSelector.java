package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;

/**
 * How the computer picks: a keeper, a bowling attack with a spinner in it, then the best of the rest, resting tired
 * bowlers and keeping within the limit of overseas players. They lean to seamers in the damp of spring and to spinners
 * on the worn squares of late summer ({@link TimeOfYear#seamLean}). Selection draws nothing.
 */
public final class SquadSelector {
    /** The most overseas players an XI may field, unless the League has changed it ({@code SeasonRules}). */
    public static final int MAX_OVERSEAS = 2;

    static final int XI = Team.FULL;
    private static final int BOWLERS = 5;

    /** Carried load a bowler is picked through without a thought; beyond it they're marked down, so get rested. */
    static final double REST_FROM = 20;
    static final double RATING_PER_LOAD = 0.6;

    /** How much of the gap between a bowler's stamina and their overall rating counts for a four-day match. */
    static final double STAMINA_SHARE = 0.25;

    /**
     * How much of the gap between a bowler's death bowling and their overall rating counts in a limited-overs match:
     * the death overs' share of the innings.
     */
    static final double DEATH_SHARE = 0.2;

    private SquadSelector() {
    }

    /**
     * Only fit, available players are picked. The keeper is chosen first, and if none of the club's can play, whoever
     * would do it best stands in. If fewer than eleven can play the side is short, and one of fewer than
     * {@link Team#FEWEST} can't play at all, so the club concedes ({@link ConcededMatch}).
     *
     * @param roster the club's players, with unique names
     */
    public static Selection select(List<Candidate> roster, Fixture fixture) {
        return select(roster, fixture, MAX_OVERSEAS);
    }

    /**
     * As {@link #select(List, Fixture)}, under a limit of overseas players the League has changed.
     *
     * @param maxOverseas the most overseas players the XI may field
     */
    public static Selection select(List<Candidate> roster, Fixture fixture, int maxOverseas) {
        int day = SeasonDays.start(fixture);
        CompetitionFormat format = fixture.format();
        List<Candidate> rested = roster.stream()
                .map(c -> new Candidate(c.player(), c.condition().restedTo(day), c.available()))
                .filter(c -> c.available() && c.condition().fitOn(day))
                .toList();
        List<Candidate> xi = new ArrayList<>(XI);
        ToDoubleFunction<Candidate> keeping = c -> batting(c, format)
                + Cricketer.player(c.player()).fielding().keeping();
        pick(xi, rested, c -> Cricketer.player(c.player()).wicketkeeper(), keeping, 1, maxOverseas);
        if (xi.isEmpty()) {
            pick(xi, rested, _ -> true, c -> batting(c, format)
                    + Cricketer.player(c.player()).fielding().standInKeeping(), 1, maxOverseas);
        }
        if (xi.isEmpty()) {
            return new Selection(List.of(), List.of(), null);
        }
        int specialistId = xi.getFirst().player().id();

        double seamLean = TimeOfYear.ofWeek(fixture.week()).seamLean();
        ToDoubleFunction<Candidate> bowling = c -> bowling(c, format, seamLean);
        Predicate<Candidate> bowler = c -> PlayerType.of(Cricketer.player(c.player())).bowls();
        Predicate<Candidate> spinner = c -> PlayerType.of(Cricketer.player(c.player())) == PlayerType.SPINNER;
        // The spinner goes in first, if there's one
        pick(xi, rested, spinner, bowling, 1, maxOverseas);
        pick(xi, rested, bowler, bowling, 1 + BOWLERS - xi.size(), maxOverseas);
        pick(xi, rested, _ -> true, c -> batting(c, format), XI - xi.size(), maxOverseas);

        List<Candidate> order = PreferredOrder.of(xi.stream()
                .sorted(Comparator.comparingDouble((Candidate c) -> batting(c, format)).reversed()
                        .thenComparingInt(c -> c.player().id()))
                .toList(), c -> batting(c, format));
        Stream<Candidate> reserves = rested.stream()
                .filter(c -> !xi.contains(c))
                .sorted(Comparator.comparingDouble(
                        (Candidate c) -> Math.max(batting(c, format), bowling.applyAsDouble(c))).reversed());
        List<Integer> squad = Stream.concat(order.stream(), reserves)
                .limit(Squad.MAX_PLAYERS)
                .map(c -> c.player().id())
                .toList();
        return new Selection(squad, order.stream().map(c -> c.player().id()).toList(), specialistId);
    }

    private static void pick(List<Candidate> xi, List<Candidate> roster, Predicate<Candidate> wanted,
                             ToDoubleFunction<Candidate> score, int count, int maxOverseas) {
        Comparator<Candidate> best = Comparator.comparingDouble(score).reversed()
                .thenComparingInt(c -> c.player().id());
        int target = Math.min(XI, xi.size() + Math.max(0, count));
        for (Candidate candidate : roster.stream().filter(wanted).sorted(best).toList()) {
            if (xi.size() >= target) {
                return;
            }
            boolean overseasFull = candidate.player().overseas()
                    && xi.stream().filter(c -> c.player().overseas()).count() >= maxOverseas;
            if (!xi.contains(candidate) && !overseasFull) {
                xi.add(candidate);
            }
        }
    }

    private static double batting(Candidate candidate, CompetitionFormat format) {
        Player player = Cricketer.player(candidate.player());
        int style = CricketFormats.pick(format, player.battingAttributes().defensiveAbility(), player.battingAttributes().overallRating(), player.battingAttributes().aggressiveAbility());
        return (player.battingAttributes().overallRating() + style) / 2.0 + candidate.condition().form();
    }

    /**
     * @param seamLean how many rating points more than usual a seamer is worth beside a spinner, half of which is
     *                 added to one and half taken off the other
     */
    private static double bowling(Candidate candidate, CompetitionFormat format, double seamLean) {
        // A T20 spell is too short to wear anyone out much, so tiredness counts for less there
        double weight = CricketFormats.T20.equals(format) ? 0.5 : 1;
        BowlingAttributes bowling = Cricketer.player(candidate.player()).bowlingAttributes();
        double season = bowling.style().isSpin() ? -seamLean / 2 : seamLean / 2;
        return bowling.overallRating() + style(bowling, format) + season + candidate.condition().form()
                - weight * Math.max(0, candidate.condition().load() - REST_FROM) * RATING_PER_LOAD;
    }

    /**
     * @return what a bowler's style of bowling is worth in the format, beyond their overall rating: their stamina in a
     * four-day match, where they bowl long spells, and their death bowling in the shorter ones, by the death
     * overs' share of the innings
     */
    static double style(BowlingAttributes bowling, CompetitionFormat format) {
        // A long spell wants stamina, and a limited-overs side someone to bowl at the death
        return format.equals(CricketFormats.FOUR_DAY)
                ? (bowling.stamina() - bowling.overallRating()) * STAMINA_SHARE
                : (bowling.death() - bowling.overallRating()) * DEATH_SHARE;
    }
}
