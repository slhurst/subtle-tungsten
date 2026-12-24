package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;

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

    static final int XI = 11;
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

    /**
     * How far apart two batters' batting may be, in rating points, for the selectors to swap them in the order so that
     * they bat where they prefer: about what batting out of place costs a batter who minds it most.
     */
    static final double ROLE_SWAP_RATING = 6;

    /**
     * The least the two must gain together, in rating points, for a swap to be worth it, so that the rounding of a sum
     * can't swap two batters back and forth.
     */
    private static final double MIN_SWAP_GAIN = 1e-9;

    private SquadSelector() {
    }

    /**
     * Only fit, available players are picked for the XI. If there aren't enough of those to make an XI with a keeper,
     * the club has to ask part-timers to take the day off, and in the last resort play someone hurt.
     *
     * The keeper is chosen first, so a club with a single keeper plays him even when hurt rather than go without.
     *
     * @param roster the club's players, with unique names
     * @throws IllegalStateException if the whole roster can't make a legal XI with a wicketkeeper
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
                .toList();
        // Everyone else is a last resort: first those who can't make it, then the injured, nearest to fit first
        Comparator<Candidate> readiness = Comparator.comparingInt((Candidate c) -> tier(c, day))
                .thenComparingInt(c -> c.condition().weeksOut(day));

        List<Candidate> xi = new ArrayList<>(XI);
        ToDoubleFunction<Candidate> keeping = c -> batting(c, format)
                + Cricketer.player(c.player()).fielding().keeping();
        pick(xi, rested, c -> Cricketer.player(c.player()).wicketkeeper(), readiness, keeping, 1, maxOverseas);
        if (xi.isEmpty()) {
            throw new IllegalStateException("Nobody on the roster can keep wicket");
        }
        int specialistId = xi.getFirst().player().id();

        double seamLean = TimeOfYear.ofWeek(fixture.week()).seamLean();
        ToDoubleFunction<Candidate> bowling = c -> bowling(c, format, seamLean);
        Predicate<Candidate> bowler = c -> PlayerType.of(Cricketer.player(c.player())).bowls();
        Predicate<Candidate> spinner = c -> PlayerType.of(Cricketer.player(c.player())) == PlayerType.SPINNER;
        // The spinner goes in first, if there's one ready to play
        pick(xi, rested, spinner.and(c -> tier(c, day) == 0), readiness, bowling, 1, maxOverseas);
        pick(xi, rested, bowler.and(c -> tier(c, day) == 0), readiness, bowling, 1 + BOWLERS - xi.size(),
                maxOverseas);
        pick(xi, rested, c -> tier(c, day) == 0, readiness, c -> batting(c, format), XI - xi.size(), maxOverseas);
        pick(xi, rested, _ -> true, readiness, c -> batting(c, format), XI - xi.size(), maxOverseas);
        if (xi.size() < XI) {
            throw new IllegalStateException("The roster can't make a legal XI");
        }

        List<Candidate> order = inTheirPlaces(xi.stream()
                .sorted(Comparator.comparingDouble((Candidate c) -> batting(c, format)).reversed()
                        .thenComparingInt(c -> c.player().id()))
                .toList(), c -> batting(c, format));
        Stream<Candidate> reserves = rested.stream()
                .filter(c -> !xi.contains(c))
                .sorted(readiness.thenComparing(Comparator.comparingDouble(
                        (Candidate c) -> Math.max(batting(c, format), bowling.applyAsDouble(c))).reversed()));
        // The squad is as big as it can be from those ready to play, and no smaller than it must be
        int ready = (int) rested.stream().filter(c -> !xi.contains(c) && tier(c, day) == 0).count();
        int size = Math.clamp(XI + ready, Squad.MIN_PLAYERS, Squad.MAX_PLAYERS);
        List<Integer> squad = Stream.concat(order.stream(), reserves)
                .limit(size)
                .map(c -> c.player().id())
                .toList();
        return new Selection(squad, order.stream().map(c -> c.player().id()).toList(), specialistId);
    }

    /**
     * Moves batters of much the same standard about the order so that more of them bat where they prefer to (see
     * {@link BattingPreference}): two swap places when it lifts them more, together, than it costs them, and their
     * batting is within {@link #ROLE_SWAP_RATING} of each other's, so a weak batter is never sent in above a much
     * better one for liking it there. A side nobody of which minds where they bat keeps the order it was given.
     * <p>
     * It only improves the order a swap at a time, so it finds an order no single swap can better, not the best of
     * all. A swap may move a batter past others between the two, whose batting, as the order starts sorted, mostly
     * lies between theirs, so they're of much the same standard too.
     *
     * @param order   the XI, best batter first
     * @param batting how well each bats, as the order was sorted by
     * @return the XI in batting order
     */
    static List<Candidate> inTheirPlaces(List<Candidate> order, ToDoubleFunction<Candidate> batting) {
        List<Candidate> placed = new ArrayList<>(order);
        // Each swap lifts the side's total fit, which can only be done so many times, so this ends
        boolean swapped = true;
        while (swapped) {
            swapped = false;
            for (int i = 0; i < placed.size(); i++) {
                for (int j = i + 1; j < placed.size(); j++) {
                    Candidate above = placed.get(i);
                    Candidate below = placed.get(j);
                    if (Math.abs(batting.applyAsDouble(above) - batting.applyAsDouble(below)) > ROLE_SWAP_RATING) {
                        continue;
                    }
                    double gain = fit(above, j) + fit(below, i) - fit(above, i) - fit(below, j);
                    if (gain > MIN_SWAP_GAIN) {
                        placed.set(i, below);
                        placed.set(j, above);
                        swapped = true;
                    }
                }
            }
        }
        return placed;
    }

    /**
     * @param index where in the order, from 0 for the first opener
     */
    private static double fit(Candidate candidate, int index) {
        return Cricketer.player(candidate.player()).preference().ratingPoints(index + 1);
    }

    /**
     * @return 0 for a player ready to play, 1 for one who'd have to take time off, 2 for one injured
     */
    private static int tier(Candidate candidate, int day) {
        if (!candidate.condition().fitOn(day)) {
            return 2;
        }
        return candidate.available() ? 0 : 1;
    }

    private static void pick(List<Candidate> xi, List<Candidate> roster, Predicate<Candidate> wanted,
                             Comparator<Candidate> readiness, ToDoubleFunction<Candidate> score, int count,
                             int maxOverseas) {
        Comparator<Candidate> best = readiness
                .thenComparing(Comparator.comparingDouble(score).reversed())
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
