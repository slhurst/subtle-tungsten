package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Whether the captain of a side far enough ahead makes the other follow on, or bats again to set a target. Time comes
 * first: a side that hasn't time to bat again, declare and still bowl the other out always enforces it. With time in
 * hand the two win about as often in this engine, so the captain weighs what real ones do: the size of the lead, how
 * tired the bowlers are, what batting last on the pitch will be like, and how good the attack is.
 * <p>
 * It goes only by what a captain can see: the clock, the sky and the forecast, but not when it will rain. It draws
 * nothing, so the same match always gets the same answer. {@code docs/follow-on.md} has the figures behind it.
 */
public final class FollowOnRule {

    /**
     * What counts as a comfortable lead, which differs with the length of the match.
     *
     * @param comfortableLead the first-innings lead, in runs, that by itself leans neither way: a bigger one may win by
     *                        an innings, and a smaller one may leave a side that enforces it chasing in the last innings
     */
    private record Thresholds(int comfortableLead) {
        static final Thresholds TEST = new Thresholds(260);
        static final Thresholds FOUR_DAY = new Thresholds(240);

        static Thresholds of(MatchType type) {
            return type == MatchType.FOUR_DAY ? FOUR_DAY : TEST;
        }
    }

    /**
     * With fewer overs than this to spare, once the side has batted again and bowled the other out, it hasn't time to
     * bat again.
     */
    static final double OVERS_IN_HAND = 15;

    /** How fast a side batting again to set a target scores, in runs an over. */
    private static final double SCORING_RATE = 3.7;

    /**
     * The overs an attack as good as the batting takes to bowl a side out in the last innings. One that's better takes
     * an over fewer for each rating point, within limits.
     */
    private static final double OVERS_TO_BOWL_OUT = 90;
    private static final double FEWEST_OVERS_TO_BOWL_OUT = 75;
    private static final double MOST_OVERS_TO_BOWL_OUT = 110;

    /** The runs of lead that count as much as one unit of a bowler's tiredness. */
    private static final double RUNS_PER_POINT = 80;

    /** An attack as tired as this (see {@link Workload.Tiredness#total()}), on average, leans neither way. */
    private static final double USUAL_TIREDNESS = 0.7;

    /** The rating points by which an attack is usually better than the batting, and how many more count as a point. */
    private static final double USUAL_EDGE = 5;
    private static final double EDGE_PER_POINT = 20;
    private static final double MOST_EDGE_POINTS = 0.3;

    /** How many bowlers do most of a side's bowling. */
    private static final int ATTACK = 5;
    /** How many batters are judged against them. */
    private static final int BATTERS = 6;

    private FollowOnRule() {
    }

    /**
     * What a captain sees when the choice comes.
     *
     * @param lead       the first-innings lead, in runs
     * @param oversLeft  the overs left in the match, if the weather holds
     * @param oversToRain the overs of those the forecast says the weather will probably take
     * @param progress   how far through its scheduled time the match is, from 0 to 1
     * @param oversInField how many overs the side ahead has just bowled
     * @param tiredness  how tired its main bowlers would be as the follow-on began, on average
     *                   (see {@link Workload.Tiredness#total()})
     * @param edge       how many rating points better its main bowlers are than the other side's main batters, on average
     * @param pitch      the sort of pitch, which says how hard batting last will be
     */
    public record Situation(int lead, int oversLeft, double oversToRain, double progress, int oversInField,
                            double tiredness, double edge, PitchType pitch) {
    }

    /**
     * A captain's call, with the best reason for it and for the other choice, each a phrase that can follow a colon.
     *
     * @param enforce      whether to make the other side follow on
     * @param reason       why
     * @param otherReason  what a captain who chose otherwise would say
     */
    public record Judgement(boolean enforce, String reason, String otherReason) {
        /**
         * @return the other choice, as a captain who misses the call makes it
         */
        public Judgement missed() {
            return new Judgement(!enforce, otherReason, reason);
        }
    }

    /**
     * One thing the captain weighs.
     *
     * @param points  how far it leans towards enforcing the follow-on, or against if negative
     * @param enforce the reason it gives to enforce it
     * @param batOn   the reason it gives to bat again
     */
    private record Consideration(double points, String enforce, String batOn) {
    }

    /**
     * @param match a match in which the follow-on is available. Call it while holding the latest innings' lock, or
     *              once that innings is over, as it is whenever the choice comes
     * @throws IllegalArgumentException if it isn't available
     */
    public static Judgement judge(Match match) {
        return judge(match.type(), situationOf(match));
    }

    static Situation situationOf(Match match) {
        if (!match.isFollowOnAvailable()) {
            throw new IllegalArgumentException("The follow-on isn't available in match " + match.id());
        }
        Innings second = match.getLatestInnings();
        // As the sides now stand, with anyone concussed replaced
        Team ahead = match.asItStands(second.getBowlingTeam());
        Team behind = match.asItStands(second.getBattingTeam());
        Set<Player> hurt = match.injured();
        List<Player> attack = ahead.players().stream()
                .filter(p -> !p.equals(ahead.wicketkeeper()) && !hurt.contains(p))
                .sorted(Comparator.comparingInt((Player p) -> p.bowlingAttributes().overallRating()).reversed())
                .limit(ATTACK).toList();
        // As the bowlers would be if the follow-on began now, rested by whatever break comes first
        Workload workload = Workload.of(match.withInnings(new Innings(ahead, behind, _ -> false, match.type())));
        double tiredness = attack.stream()
                .mapToDouble(p -> workload.tiredness(p, ImmutableList.of()).total()).average().orElse(0);
        double bowling = attack.stream().mapToInt(p -> p.bowlingAttributes().overallRating()).average().orElse(0);
        double batting = behind.players().stream().map(p -> p.battingAttributes().overallRating())
                .sorted(Comparator.reverseOrder()).limit(BATTERS).mapToInt(rating -> rating).average().orElse(0);
        return new Situation(match.leadOf(ahead), match.maxOversForNextInnings(), oversToRain(match),
                match.progress(), second.getOvers().size(), tiredness, bowling - batting, match.surface().type());
    }

    /**
     * What the forecast says the weather will take from the rest of the match, by each day's sky. When it comes, or
     * whether it does, isn't known.
     */
    private static double oversToRain(Match match) {
        int perDay = match.type().getOversPerDay();
        double left = match.maxOversForNextInnings();
        double lost = 0;
        // The overs left are the last of the match's, so they're counted back from its last day, the earliest of them
        // being what's left of today
        for (int day = match.type().getDays(); left > 0 && day > 0; day--) {
            Weather.Sky sky = match.weather().skyOn(day);
            lost += RainForecast.expectedLoss(sky, perDay, match.weather().badLight()) * Math.min(1, left / perDay);
            left -= perDay;
        }
        return lost;
    }

    static Judgement judge(MatchType type, Situation s) {
        double spare = sparedByBattingAgain(type, s, s.oversLeft());
        double spareInRain = sparedByBattingAgain(type, s, s.oversLeft() - s.oversToRain());
        List<Consideration> weighed = weigh(type, s);
        // A captain who misses the call may have nothing real on their side, so has something vaguer to say
        String against = weighed.stream().filter(c -> c.points() < 0)
                .min(Comparator.comparingDouble(Consideration::points)).map(Consideration::batOn)
                .orElse("more runs would put the match beyond them");
        if (spareInRain < OVERS_IN_HAND) {
            return new Judgement(true, spare < OVERS_IN_HAND
                    ? "there isn't time to bat again and still bowl them out"
                    : "rain may take too much time to bat again and still bowl them out", against);
        }
        double points = weighed.stream().mapToDouble(Consideration::points).sum();
        String favour = weighed.stream().filter(c -> c.points() > 0)
                .max(Comparator.comparingDouble(Consideration::points)).map(Consideration::enforce)
                .orElse("it's the quickest way to win");
        return points >= 0 ? new Judgement(true, favour, against) : new Judgement(false, against, favour);
    }

    /**
     * @return the overs left over if the side ahead bats until {@link DeclarationRule} would have it declare, and then
     * bowls the other side out
     */
    private static double sparedByBattingAgain(MatchType type, Situation s, double oversLeft) {
        double runsWanted = Math.max(0, DeclarationRule.leadToDeclare(type, oversLeft, s.progress()) - s.lead());
        double toBowlOut = Math.clamp(OVERS_TO_BOWL_OUT - s.edge(), FEWEST_OVERS_TO_BOWL_OUT, MOST_OVERS_TO_BOWL_OUT);
        return oversLeft - runsWanted / SCORING_RATE - Match.CHANGEOVER_OVERS - toBowlOut;
    }

    private static List<Consideration> weigh(MatchType type, Situation s) {
        List<Consideration> weighed = new ArrayList<>();
        weighed.add(new Consideration(
                Math.max(-1, (s.lead() - Thresholds.of(type).comfortableLead()) / RUNS_PER_POINT),
                "a lead of " + s.lead() + " could win it without batting again",
                "a lead of " + s.lead() + " could still leave a chase in the last innings"));
        weighed.add(new Consideration(Math.clamp(USUAL_TIREDNESS - s.tiredness(), -1, 1),
                "the bowlers are fresh enough to go again",
                "the bowlers need a rest after " + s.oversInField() + " overs in the field"));
        weighed.add(new Consideration(pitchPoints(s.pitch()),
                "the pitch won't get much harder to bat on, so there's little to gain by waiting",
                "the pitch will be at its hardest for whoever bats last"));
        weighed.add(new Consideration(
                Math.clamp((s.edge() - USUAL_EDGE) / EDGE_PER_POINT, -MOST_EDGE_POINTS, MOST_EDGE_POINTS),
                "the attack is good enough to bowl them out twice running",
                "the attack would find it hard to bowl them out twice running"));
        return weighed;
    }

    /**
     * How the sort of pitch leans. One that will turn sharply is no place to bat last, so the other side is left to.
     * One that stays flat gives nothing for waiting, and wickets on it take all the time there is.
     */
    private static double pitchPoints(PitchType pitch) {
        return switch (pitch) {
            case BALANCED -> -0.1;
            case GREEN_SEAMER -> 0;
            case DUSTBOWL -> -0.3;
            case ROAD -> 0.4;
        };
    }
}
