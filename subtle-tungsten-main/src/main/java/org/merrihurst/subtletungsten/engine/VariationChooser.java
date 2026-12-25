package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.List;

/**
 * The rulebook for when a bowler bowls something other than their stock ball, which is part of deciding what to bowl
 * (see {@link TargetChooser}). A variation is aimed where the stock ball would have been, so as not to give it away.
 * <p>
 * It works out how often a bowler here would bowl each of theirs, and the situation's {@link Variety#whim()} says
 * whether this is one of those balls, so it draws no random numbers.
 */
public final class VariationChooser {

    /**
     * How well a bowler has to bowl a variation, in rating points, to bowl it as often as the usual share: one who
     * bowls it better bowls it more often, and one who hardly can, seldom.
     */
    static final double USUAL_SKILL = 75;

    /** The least and most a bowler's skill at a variation multiplies its share by. */
    static final double LEAST_SKILL = 0.3;
    static final double MOST_SKILL = 1.3;

    /** The share taken off for each of that variation among the bowler's recent balls, as it's best kept a surprise. */
    static final double HELD_BACK = 0.12;

    /** The least of its share that a variation is held back to. */
    static final double LEAST_HELD_BACK = 0.2;

    /**
     * How much more often a wrist spinner bowls the googly to a batter it turns away from, whom the stock ball turns
     * in to, and how much less often to one it turns in to.
     */
    static final double GOOGLY_TURNING_AWAY = 1.4;
    static final double GOOGLY_TURNING_IN = 0.8;

    /** How much less often a tail-ender gets a variation, as straight stock balls are enough for them. */
    static final double TO_THE_TAIL = 0.4;

    /** How much more often a seamer turns to cutters in a long match once the ball does nothing else for them. */
    static final double OLD_BALL_CUTTERS = 2;

    /** How old the ball is, in overs, once it has stopped swinging and seaming for a seamer as a new one does. */
    private static final int SOFT_FROM = 25;

    private VariationChooser() {
    }

    /**
     * @param stock the plan for the bowler's stock ball
     * @return the kind of ball to bowl to that plan
     */
    static Variation.Kind choose(BowlingSituation situation, BowlingPlan stock) {
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        double whim = situation.variety().whim();
        List<Variation.Kind> repertoire = Variation.repertoire(bowling);
        if (whim >= 1 || repertoire.isEmpty() || !suits(stock, bowling)) {
            return Variation.Kind.STOCK;
        }
        // By index, as a plan is made for every ball
        for (int i = 0; i < repertoire.size(); i++) {
            whim -= share(repertoire.get(i), situation);
            if (whim < 0) {
                return repertoire.get(i);
            }
        }
        return Variation.Kind.STOCK;
    }

    /**
     * @return whether the plan leaves room for a variation. A bouncer is bowled for its pace, and only a ball that
     * turns makes anything of the rough, which is all a spinner goes wide of the crease for
     */
    private static boolean suits(BowlingPlan stock, BowlingAttributes bowling) {
        return bowling.style().isSpin() ? !stock.angle().wide()
                : Length.of(stock.target(), bowling.speedInMph()) != Length.SHORT;
    }

    /**
     * @return how often this bowler bowls the variation in this situation, from 0 to 1
     */
    static double share(Variation.Kind kind, BowlingSituation situation) {
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        double share = usualShare(kind, situation)
                * Math.clamp(skill(kind, bowling) / USUAL_SKILL, LEAST_SKILL, MOST_SKILL)
                * Math.max(LEAST_HELD_BACK, 1 - HELD_BACK * situation.variety().recent().count(kind));
        if (kind == Variation.Kind.GOOGLY) {
            BattingHand hand = situation.batter().battingAttributes().hand();
            share *= bowling.turnsAwayFrom(hand) ? GOOGLY_TURNING_IN : GOOGLY_TURNING_AWAY;
        }
        return TargetChooser.isTailEnder(situation) ? share * TO_THE_TAIL : share;
    }

    /**
     * How often a bowler who's good at a variation bowls it, by the format and the phase of the innings: a seamer
     * hardly bothers with a slower ball in a Test, but in a T20's last overs may bowl one ball in three slower.
     */
    private static double usualShare(Variation.Kind kind, BowlingSituation situation) {
        MatchType.Tempo tempo = situation.variety().tempo();
        return switch (kind) {
            case STOCK -> 0;
            case GOOGLY -> byTempo(tempo, 0.12, 0.18, 0.25);
            case TOP_SPINNER -> byTempo(tempo, 0.08, 0.08, 0.1);
            case ARM_BALL -> byTempo(tempo, 0.1, 0.12, 0.16);
            case SLOWER_BALL -> switch (situation.phase()) {
                case NONE -> 0.01;
                case POWERPLAY -> byTempo(tempo, 0.01, 0.03, 0.08);
                case MIDDLE_OVERS -> byTempo(tempo, 0.01, 0.08, 0.2);
                case DEATH_OVERS -> byTempo(tempo, 0.01, 0.28, 0.36);
            };
            case CUTTER -> situation.phase() == InningsPhase.NONE
                    ? 0.04 * (situation.ballAge() >= SOFT_FROM ? OLD_BALL_CUTTERS : 1)
                    : situation.phase() == InningsPhase.POWERPLAY ? 0.03 : 0.1;
        };
    }

    private static double byTempo(MatchType.Tempo tempo, double lng, double oneDay, double twenty20) {
        return switch (tempo) {
            case LONG -> lng;
            case ONE_DAY -> oneDay;
            case TWENTY20 -> twenty20;
        };
    }

    /**
     * How well a bowler bowls a variation, and so hides it, from 0 to 100: a spinner's is their variation, a seamer's
     * slower ball part of what makes them good at the death, and their cutter their movement off the seam. For a
     * bowler with no gap from their headlines, all three are what they bowl everything else at.
     */
    static int skill(Variation.Kind kind, BowlingAttributes bowling) {
        return switch (kind) {
            case STOCK -> throw new IllegalArgumentException("A stock ball is no variation");
            case GOOGLY, TOP_SPINNER, ARM_BALL -> bowling.variation();
            case SLOWER_BALL -> bowling.death();
            case CUTTER -> bowling.seam();
        };
    }
}
