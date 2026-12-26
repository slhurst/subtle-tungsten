package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * What the captain's rules say of made-up situations, for the Rust port's tests ({@code tests/full_captain.rs}), written
 * by {@code NativeCaptainHarness}. It's in this package to reach the rules only the engine sees.
 */
public final class NativeRules {

    private NativeRules() {
    }

    /** What {@link FollowOnRule} makes of a match whose latest innings might have been its second. */
    public static String followOn(Match match) {
        FollowOnRule.Situation s = FollowOnRule.situationOf(match);
        return s.lead() + "/" + s.oversLeft() + "/" + bits(s.oversToRain()) + "/" + bits(s.progress()) + "/"
                + bits(s.tiredness()) + "/" + bits(s.edge()) + "/" + s.pitch().ordinal();
    }

    /** How old the ball is by the rule's own call, as the bowler chooser asks when it isn't told. */
    public static int ballAge(MatchType type, List<Over> overs) {
        return NewBallRule.ballFor(type, overs).age();
    }

    /** The evening the side batting could leave the other, asked of every time of a match. */
    public static int evening(Match match, int elapsed) {
        return UnderLights.eveningToBowlIn(match, elapsed);
    }

    public static String madeUp() {
        SplittableRandom random = new SplittableRandom(11);
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 1500; i++) {
            boolean test = random.nextBoolean();
            MatchType type = test ? MatchType.TEST : MatchType.FOUR_DAY;
            FollowOnRule.Situation s = new FollowOnRule.Situation(150 + random.nextInt(250), random.nextInt(400),
                    random.nextInt(3) == 0 ? 0 : random.nextDouble() * 60, random.nextDouble(),
                    random.nextInt(200), random.nextDouble() * 3, random.nextDouble() * 60 - 25,
                    PitchType.values()[random.nextInt(4)]);
            log.append("follow ").append(bit(test)).append(' ').append(s.lead()).append(' ').append(s.oversLeft())
                    .append(' ').append(bits(s.oversToRain())).append(' ').append(bits(s.progress())).append(' ')
                    .append(bits(s.tiredness())).append(' ').append(bits(s.edge())).append(' ')
                    .append(s.pitch().ordinal()).append(' ').append(bit(FollowOnRule.judge(type, s).enforce()))
                    .append('\n');
        }
        for (int i = 0; i < 2000; i++) {
            boolean test = random.nextBoolean();
            MatchType type = test ? MatchType.TEST : MatchType.FOUR_DAY;
            DeclarationRule.Situation s = new DeclarationRule.Situation(1 + random.nextInt(4),
                    200 + random.nextInt(500), random.nextInt(600) - 100, random.nextInt(300), random.nextDouble(),
                    random.nextInt(11), random.nextInt(3) == 0 ? 12 + random.nextInt(25) : 0);
            log.append("declare ").append(bit(test)).append(' ').append(s.inningsOfMatch()).append(' ')
                    .append(s.inningsRuns()).append(' ').append(s.lead()).append(' ').append(s.oversLeft()).append(' ')
                    .append(bits(s.progress())).append(' ').append(s.wickets()).append(' ').append(s.evening())
                    .append(' ').append(bit(DeclarationRule.shouldDeclare(type, s))).append('\n');
        }
        for (PitchType pitch : PitchType.values()) {
            for (int cracks = 0; cracks < 4; cracks++) {
                List<PitchFeature> features = new ArrayList<>();
                PitchArea area = new PitchArea(new PitchSpot(4, 0), 1, 10);
                for (int i = 0; i < cracks; i++) {
                    features.add(new PitchFeature.Crack(End.A, area));
                }
                for (double progress : new double[]{0, 0.2499, 0.25, 0.3999, 0.4, 0.9}) {
                    for (int innings = 1; innings <= 4; innings++) {
                        log.append("roller ").append(pitch.ordinal()).append(' ').append(cracks).append(' ')
                                .append(bits(progress)).append(' ').append(innings).append(' ')
                                .append(RollerChooser.choose(new PitchSurface(pitch, features), progress, innings)
                                        .ordinal()).append('\n');
                    }
                }
            }
            for (Weather.Sky sky : Weather.Sky.values()) {
                for (boolean dew : new boolean[]{false, true}) {
                    for (boolean dayNight : new boolean[]{false, true}) {
                        log.append("toss ").append(pitch.ordinal()).append(' ').append(sky.ordinal()).append(' ')
                                .append(bit(dew)).append(' ').append(bit(dayNight)).append(' ')
                                .append(bit(TossChooser.batsFirst(MatchType.TEST, pitch,
                                        new MatchWeather(List.of(sky), dew), dayNight))).append('\n');
                    }
                }
            }
        }
        for (int doubt = 50; doubt <= 80; doubt++) {
            for (int left = 0; left < 4; left++) {
                log.append("review ").append(doubt).append(' ').append(left).append(' ')
                        .append(bit(ReviewRule.reviews(doubt, left, false)))
                        .append(bit(ReviewRule.reviews(doubt, left, true))).append('\n');
            }
        }
        newBalls(random, log);
        return log.toString();
    }

    /** Innings whose bowlers keep taking wickets as the ball wears out, so that some keep it as long as they may. */
    private static void newBalls(SplittableRandom random, StringBuilder log) {
        Player batter = new Player("Batter", new BattingAttributes(50), new BowlingAttributes(50));
        for (int i = 0; i < 60; i++) {
            int latest = 70 + random.nextInt(35);
            List<Over> overs = new ArrayList<>();
            StringBuilder wickets = new StringBuilder();
            StringBuilder ages = new StringBuilder();
            int down = 0;
            for (int over = 0; over < 125; over++) {
                // Half of them take one every five overs, which keeps the old ball until it can't be kept any longer
                boolean wicket = down < 6 + i % 3 && (i % 2 == 0 ? over >= 72 && over % 5 == i / 2 % 5
                        : over > latest - 30 && random.nextInt(5) == 0);
                boolean runOut = wicket && random.nextInt(8) == 0;
                down += wicket ? 1 : 0;
                overs.add(new Over(batter, ImmutableList.of(new BallResult(0, wicket, batter,
                        wicket ? runOut ? WicketType.RUN_OUT : WicketType.BOWLED : null, null, null)), null, null));
                wickets.append(wicket ? runOut ? 'r' : 'w' : '.');
                if (over >= 78) {
                    ages.append(ages.isEmpty() ? "" : ",").append(ballAge(MatchType.FOUR_DAY, overs));
                }
            }
            log.append("ball ").append(wickets).append(' ').append(ages).append('\n');
        }
    }

    private static String bit(boolean set) {
        return set ? "1" : "0";
    }

    private static String bits(double value) {
        return Long.toHexString(Double.doubleToRawLongBits(value));
    }
}
