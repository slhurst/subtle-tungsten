package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.InningsPhase;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine.Callout;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine.Kind;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.BallChanges;
import org.merrihurst.subtletungsten.engine.OverRate;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class CommentatorTest {

    private final Team england = team("England", 1, "HM Amla", "AN Cook", "SM Curran");
    private final Team africa = team("Africa", 2, "JM Anderson", "Q de Kock", "TK Curran", "K Rabada");

    private final Player amla = england.players().get(0);
    private final Player cook = england.players().get(1);
    private final Player anderson = africa.players().get(0);
    private final Player deKock = africa.players().get(1);
    private final Player rabada = africa.players().get(3);

    private static Team team(String name, long id, String... named) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 0; i < 11; i++) {
            players.add(Players.named(i < named.length ? named[i] : name + i).keeper(i == 1).build());
        }
        return new Team(players.build(), name, id);
    }

    private Innings innings() {
        return new Innings(africa, england, _ -> false, MatchType.TEST);
    }

    private Match match(long id, Innings innings) {
        return new Match(id, ImmutableList.of(innings), england, africa, MatchType.TEST);
    }

    private BallResult runs(int runs) {
        return new BallResult(runs, false, amla, null).withNonStriker(cook);
    }

    private BallResult extra(Extra extra, int runs) {
        return BallResult.extra(extra, runs, amla).withNonStriker(cook);
    }

    private BallResult out(WicketType type, Player fielder) {
        return new BallResult(0, true, amla, type, fielder, null).withNonStriker(cook);
    }

    private void bowl(Innings innings, BallResult... balls) {
        innings.addOver(new Over(anderson, ImmutableList.copyOf(balls), cook, amla));
    }

    /**
     * @return the commentary on an innings of one over stopped after these balls
     */
    private List<CommentaryLine> commentaryOn(BallResult... balls) {
        Innings innings = innings();
        innings.setPartOver(new PartOver(anderson, ImmutableList.copyOf(balls), amla, cook));
        return Commentator.commentary(match(1, innings));
    }

    private static void assertStarts(String start, CommentaryLine line) {
        assertTrue(line.text().startsWith(start), line.text() + " should start: " + start);
    }

    private static List<String> callouts(CommentaryLine line, Kind kind) {
        return line.callouts().stream().filter(c -> c.kind() == kind).map(Callout::text).toList();
    }

    @Test
    void theLineRecallsTheBowlerWhoHadTheBatterInTheFirstInnings() {
        Innings first = innings();
        bowl(first, runs(1), out(WicketType.BOWLED, null));
        Innings third = innings();
        third.setPartOver(new PartOver(anderson, ImmutableList.of(runs(1)), amla, cook));
        Innings second = new Innings(england, africa, _ -> false, MatchType.TEST);
        Match match = new Match(1, ImmutableList.of(first, second, third), england, africa, MatchType.TEST);
        String line = Commentator.commentary(match).getFirst().text();
        assertTrue(line.endsWith(". Anderson had Amla in the first innings"), line);
    }

    @Test
    void theDotBallThatBuildsPressureSaysSoOncePerRunOfDots() {
        Innings innings = innings();
        bowl(innings, runs(0), runs(0), runs(0), runs(0), runs(0), runs(0));
        bowl(innings, runs(0), runs(0), runs(0), runs(0), runs(0), runs(0));
        bowl(innings, runs(1), runs(0), runs(0), runs(0), runs(0), runs(0));
        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));
        List<Integer> building = IntStream.range(0, lines.size())
                .filter(i -> lines.get(i).text().contains("pressure")).boxed().toList();
        // A Test's usual run of dots is 8, so the ninth builds the pressure, and the five after the single don't
        assertEquals(List.of(8), building);
        assertTrue(lines.get(8).text().endsWith(", and the pressure is building (9 dot balls in a row)"),
                lines.get(8).text());
    }

    @Test
    void aNoBallInLimitedOversCallsTheFreeHitAndTheFreeHitSaysItIsOne() {
        Innings innings = new Innings(africa, england, _ -> false, MatchType.TWENTY_OVER);
        innings.setPartOver(new PartOver(anderson, ImmutableList.of(runs(1), extra(Extra.NO_BALL, 1),
                extra(Extra.WIDE, 1), runs(4), runs(0)), amla, cook));
        List<CommentaryLine> lines = Commentator.commentary(
                new Match(1, ImmutableList.of(innings), england, africa, MatchType.TWENTY_OVER));
        assertEquals(List.of("Free hit to come"), callouts(lines.get(1), Kind.FREE_HIT));
        // The wide in its place leaves the free hit to come, without saying so again
        assertStarts("Anderson to Amla, free hit, wide", lines.get(2));
        assertEquals(List.of(), callouts(lines.get(2), Kind.FREE_HIT));
        assertStarts("Anderson to Amla, free hit, FOUR", lines.get(3));
        assertStarts("Anderson to Amla, no run", lines.get(4));
    }

    @Test
    void aTestNoBallHasNoFreeHit() {
        List<CommentaryLine> lines = commentaryOn(extra(Extra.NO_BALL, 1), runs(4));
        assertEquals(List.of(), callouts(lines.get(0), Kind.FREE_HIT));
        assertStarts("Anderson to Amla, FOUR", lines.get(1));
    }

    @Test
    void aNoBallThatEndsTheInningsHasNoFreeHitToCome() {
        Innings innings = new Innings(africa, england, _ -> false, MatchType.TWENTY_OVER);
        bowl(innings, runs(1), runs(1), extra(Extra.NO_BALL, 1));
        List<CommentaryLine> lines = Commentator.commentary(
                new Match(1, ImmutableList.of(innings), england, africa, MatchType.TWENTY_OVER));
        assertEquals(List.of(), callouts(lines.get(2), Kind.FREE_HIT));
    }

    @Test
    void aChangeOfBallIsCalledOutOnTheLastBallOfItsOver() {
        Innings innings = innings();
        // Overs of the same six balls differ only in where they come in the innings, which decides any change
        BallChanges.Change change = null;
        for (int i = 0; i < 1000 && change == null; i++) {
            bowl(innings, runs(0), runs(1), runs(0), runs(0), runs(2), runs(0));
            change = BallChanges.after(innings.getOvers().get(i), i, MatchType.TEST);
        }
        assertNotNull(change, "no change of ball in 1000 overs");
        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));
        assertEquals(List.of(Commentator.ballChanged(change)), callouts(lines.getLast(), Kind.BALL_CHANGE));
        assertEquals(1, lines.stream().filter(line -> !callouts(line, Kind.BALL_CHANGE).isEmpty()).count());
    }

    @Test
    void fallingBehindTheOverRateIsCalledOutOnceOnTheFirstBallItCosts() {
        Innings innings = new Innings(africa, england, _ -> false, MatchType.TWENTY_OVER);
        for (int over = 0; over < 20; over++) {
            bowl(innings, runs(6), runs(6), runs(6), runs(6), runs(6), runs(6));
        }
        int first = 0;
        while (!OverRate.behind(MatchType.TWENTY_OVER, 20, innings.getOvers().subList(0, first))) {
            first++;
        }
        List<CommentaryLine> lines = Commentator.commentary(
                new Match(1, ImmutableList.of(innings), england, africa, MatchType.TWENTY_OVER));
        List<Integer> calledOut = IntStream.range(0, lines.size())
                .filter(i -> !callouts(lines.get(i), Kind.OVER_RATE).isEmpty()).boxed().toList();
        assertEquals(List.of(first * 6), calledOut);
        assertEquals(List.of("Behind the over rate: Africa may have only 4 fielders outside the circle from now on"),
                callouts(lines.get(first * 6), Kind.OVER_RATE));
    }

    @Test
    void aChangeOfBallSaysWhyAndHowTheReplacementLooks() {
        assertEquals("The ball went out of shape and has been changed, and the replacement looks older",
                Commentator.ballChanged(new BallChanges.Change(BallChanges.Cause.OUT_OF_SHAPE, 3)));
        assertEquals("The ball was lost and has been changed, and the replacement looks newer",
                Commentator.ballChanged(new BallChanges.Change(BallChanges.Cause.LOST, -2)));
        assertEquals("The ball was lost and has been changed",
                Commentator.ballChanged(new BallChanges.Change(BallChanges.Cause.LOST, 0)));
    }

    @Test
    void nothingBowledHasNoCommentary() {
        List<CommentaryLine> lines = Commentator.commentary(match(1, innings()));
        assertEquals(List.of(), lines);
        assertEquals(List.of(), Commentator.recent(lines));
    }

    @Test
    void eachBallSaysWhoBowledToWhomAndWhatCameOfIt() {
        List<CommentaryLine> lines = commentaryOn(runs(0), runs(1), runs(2), runs(3), runs(4), runs(6),
                extra(Extra.WIDE, 1), extra(Extra.WIDE, 3), extra(Extra.NO_BALL, 1), extra(Extra.NO_BALL, 3),
                extra(Extra.NO_BALL, 5), extra(Extra.NO_BALL, 7), extra(Extra.BYE, 1), extra(Extra.LEG_BYE, 2));
        List<String> outcomes = List.of("no run, ", "1 run, ", "2 runs, ", "3 runs, ", "FOUR ", "SIX ", "wide, ",
                "wide, 3 runs, ", "no-ball, ", "no-ball, 3 runs, ", "no-ball hit for FOUR ", "no-ball hit for SIX ",
                "1 bye, ", "2 leg byes, ");
        for (int i = 0; i < outcomes.size(); i++) {
            assertStarts("Anderson to Amla, " + outcomes.get(i), lines.get(i));
        }
    }

    @Test
    void eachKindOfWicketIsDescribed() {
        List<CommentaryLine> lines = commentaryOn(out(WicketType.BOWLED, null), out(WicketType.LBW, null),
                out(WicketType.CAUGHT, rabada), out(WicketType.CAUGHT, anderson), out(WicketType.CAUGHT, null),
                out(WicketType.STUMPED, deKock), BallResult.runOut(1, amla, true).withNonStriker(cook).withFielder(deKock),
                out(WicketType.HIT_WICKET, null), out(null, null));
        List<String> outcomes = List.of("OUT, bowled, ", "OUT, lbw, ", "OUT, edged and caught by Rabada at ", "OUT, caught and bowled, ",
                "OUT, caught, ", "OUT, stumped by de Kock, ", "1 run, OUT, Cook run out by de Kock, ", "OUT, hit wicket, ",
                "OUT, ");
        for (int i = 0; i < outcomes.size(); i++) {
            assertStarts("Anderson to Amla, " + outcomes.get(i), lines.get(i));
        }
    }

    /**
     * @return what the commentary says of a dot ball from Anderson that took this path
     */
    private String dotOn(double fromStumpsM, Bounce bounce) {
        Innings innings = innings();
        innings.setPartOver(new PartOver(anderson, ImmutableList.of(runs(0)), amla, cook));
        PitchSpot spot = new PitchSpot(fromStumpsM, 0);
        Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, bounce);
        return Commentator.commentary(match(1, innings), _ -> trajectory).getFirst().text();
    }

    private String off(Variation variation, double fromStumpsM, BallResult ball) {
        PitchSpot spot = new PitchSpot(fromStumpsM, 0);
        Innings innings = innings();
        innings.setPartOver(new PartOver(anderson, ImmutableList.of(ball), amla, cook));
        return Commentator.commentary(match(1, innings), _ -> new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0,
                Bounce.TRUE, variation)).getFirst().text();
    }

    @Test
    void aVariationIsNamedAndSoIsWhetherItWasPickedWhenItShows() {
        String start = "Anderson to Amla, ";
        Variation missed = new Variation(Variation.Kind.SLOWER_BALL, false);
        Variation seen = new Variation(Variation.Kind.SLOWER_BALL, true);

        assertTrue(off(missed, 7, runs(0)).startsWith(start + "a slower ball and not picked, no run"));
        assertTrue(off(missed, 1, runs(0)).startsWith(start + "a slower ball and not picked, a yorker, no run"));
        assertTrue(off(missed, 7, runs(1)).startsWith(start + "a slower ball, 1 run"));
        assertTrue(off(seen, 7, runs(0)).startsWith(start + "a slower ball, no run"));
        assertTrue(off(seen, 7, runs(6)).startsWith(start + "a slower ball, picked early, SIX"));
        assertTrue(off(missed, 7, extra(Extra.WIDE, 1)).startsWith(start + "a slower ball, wide"));
        assertTrue(off(new Variation(Variation.Kind.GOOGLY, true), 7, runs(1)).startsWith(start + "the googly, 1 run"));
    }

    @Test
    void aRareCallOnAVariationDoesNotPassForHowItWasPlayed() {
        String start = "Anderson to Amla, a slower ball";
        Variation missed = new Variation(Variation.Kind.SLOWER_BALL, false);
        Variation seen = new Variation(Variation.Kind.SLOWER_BALL, true);

        String helmet = off(seen, 7, runs(0).withRareCall(RareCall.HELMET_STRUCK));
        assertTrue(helmet.startsWith(start + ", "), helmet);
        assertFalse(helmet.contains("picked early"), "the five are penalty runs, not a big hit: " + helmet);
        String beaten = off(missed, 7, runs(0).withRareCall(RareCall.HELMET_STRUCK));
        assertTrue(beaten.startsWith(start + " and not picked, "), beaten);
        String ranShort = off(missed, 7, runs(0).withRareCall(RareCall.DELIBERATE_SHORT_RUN));
        assertTrue(ranShort.startsWith(start + ", "), "they ran, so weren't beaten: " + ranShort);
        String shortRun = off(missed, 7, runs(2).withRareCall(RareCall.SHORT_RUN));
        assertTrue(shortRun.startsWith(start + ", 1 run"), shortRun);
    }

    @Test
    void theTrajectorySaysHowTheBallPitchedAndBounced() {
        String plain = commentaryOn(runs(0)).getFirst().text();
        String start = "Anderson to Amla, ";
        String outcome = plain.substring(start.length());

        assertEquals(plain, dotOn(7, Bounce.TRUE), "a good length that bounced true goes unremarked");
        assertEquals(start + "a full toss, " + outcome, dotOn(-0.5, Bounce.KEPT_LOW));
        assertEquals(start + "a yorker, " + outcome, dotOn(1, Bounce.TRUE));
        assertEquals(start + "pitched up, " + outcome, dotOn(4, Bounce.TRUE));
        assertEquals(start + "back of a length, " + outcome, dotOn(9, Bounce.TRUE));
        assertEquals(start + "pitched short, " + outcome, dotOn(12, Bounce.TRUE));
        assertEquals(start + "kept low, " + outcome, dotOn(7, Bounce.KEPT_LOW));
        assertEquals(start + "pitched short and climbed steeply, " + outcome, dotOn(12, Bounce.STEEP));
    }

    @Test
    void aWideOnlyRemarksOnABouncer() {
        assertStarts("Anderson to Amla, wide, ", lineOn(extra(Extra.WIDE, 1), 4, Bounce.KEPT_LOW));
        assertStarts("Anderson to Amla, pitched short, wide, ", lineOn(extra(Extra.WIDE, 1), 12, Bounce.STEEP));
        assertStarts("Anderson to Amla, pitched up and kept low, 1 leg bye, ",
                lineOn(extra(Extra.LEG_BYE, 1), 4, Bounce.KEPT_LOW));
    }

    @Test
    void aYorkerIsntSaidToHaveKeptLow() {
        assertStarts("Anderson to Amla, a yorker, no run, ", lineOn(runs(0), 1, Bounce.KEPT_LOW));
    }

    private CommentaryLine lineOn(BallResult ball, double fromStumpsM, Bounce bounce) {
        Innings innings = innings();
        innings.setPartOver(new PartOver(anderson, ImmutableList.of(ball), amla, cook));
        PitchSpot spot = new PitchSpot(fromStumpsM, 0);
        Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, bounce);
        return Commentator.commentary(match(1, innings), _ -> trajectory).getFirst();
    }

    @Test
    void aBallThatMisbehavesInTheRoughSpitsOutOfIt() {
        PitchSpot inRough = new PitchSpot(3.5, 40);
        Innings innings = innings();
        // Anderson's follow-throughs from end A, over after over, rough up the pitch there
        for (int i = 0; i < 81; i++) {
            // Balls from the other end have no path, so leave no mark at theirs
            if (i % 2 == 0) {
                bowl(innings, six(inRough, Bounce.TRUE));
            } else {
                bowl(innings, runs(0), runs(0), runs(0), runs(0), runs(0), runs(0));
            }
        }
        bowl(innings, six(inRough, Bounce.STEEP));
        bowl(innings, six(inRough, Bounce.STEEP));

        // A spinner turning it sharply, with no odd bounce, from end B into the same rough
        Player spinner = Players.named("A Spinner").bowling(50, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build();
        BallResult turned = runs(0).withTrajectory(
                new Trajectory(Angle.OVER_THE_WICKET, inRough, inRough, 0, 30, Bounce.TRUE));
        innings.addOver(new Over(spinner, ImmutableList.copyOf(Collections.nCopies(6, turned)), cook, amla));

        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));

        assertTrue(lines.getLast().text().contains("spat out of the rough"), lines.getLast().text());
        // Over 82 is bowled from end B, into the rough at A; over 83 is towards B, which nobody from A has marked
        assertTrue(lines.get(81 * 6).text().contains("spat out of the rough"), lines.get(81 * 6).text());
        assertFalse(lines.get(82 * 6).text().contains("rough"), lines.get(82 * 6).text());
        assertFalse(lines.get(6).text().contains("rough"), "there was none yet");
    }

    private BallResult[] six(PitchSpot spot, Bounce bounce) {
        BallResult[] balls = new BallResult[6];
        Arrays.fill(balls, runs(0).withTrajectory(
                new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, bounce)));
        return balls;
    }

    @Test
    void chancesLetGoAreCommentatedOn() {
        BallResult dropped = BallResult.missedChance(amla, new MissedChance(WicketType.CAUGHT, rabada));
        BallResult returned = BallResult.missedChance(amla, new MissedChance(WicketType.CAUGHT, anderson));
        BallResult stumping = BallResult.missedChance(amla, new MissedChance(WicketType.STUMPED, deKock));
        List<CommentaryLine> lines = commentaryOn(runs(4), dropped, returned, stumping);

        assertStarts("Anderson to Amla, no run, DROPPED by Rabada at ", lines.get(1));
        assertStarts("Anderson to Amla, no run, DROPPED off their own bowling, ", lines.get(2));
        assertStarts("Anderson to Amla, no run, stumping missed by de Kock, ", lines.get(3));
        assertEquals(List.of("Dropped! HM Amla survives on 4"), callouts(lines.get(1), Kind.CHANCE));
        assertEquals(List.of("Missed stumping! HM Amla survives on 4"), callouts(lines.get(3), Kind.CHANCE));
    }

    @Test
    void playersWhoShareASurnameGoByTheirFullNames() {
        Player curran = africa.players().get(2);
        Innings innings = innings();
        innings.setPartOver(new PartOver(curran, ImmutableList.of(runs(0)), amla, cook));
        assertStarts("TK Curran to Amla, ", Commentator.commentary(match(1, innings)).getFirst());
    }

    @Test
    void aBallAlwaysReadsTheSameWhateverIsBowledAfterIt() {
        Innings innings = innings();
        bowl(innings, runs(0), runs(4), runs(0), runs(1), runs(6), runs(0));
        List<CommentaryLine> before = Commentator.commentary(match(1, innings));
        bowl(innings, runs(4), runs(4), runs(4), runs(4), runs(4), runs(4));
        List<CommentaryLine> after = Commentator.commentary(match(1, innings));

        assertEquals(before, after.subList(0, 6));
        assertEquals(after, Commentator.commentary(match(1, innings)));
    }

    @Test
    void theWordingVariesWithTheMatchTheOverAndTheBall() {
        BallResult[] dots = {runs(0), runs(0), runs(0), runs(0), runs(0), runs(0)};
        Set<String> byMatch = IntStream.range(0, 30)
                .mapToObj(id -> {
                    Innings innings = innings();
                    bowl(innings, dots);
                    return Commentator.commentary(match(id, innings)).getFirst().text();
                }).collect(Collectors.toSet());
        Innings innings = innings();
        for (int i = 0; i < 5; i++) {
            bowl(innings, dots);
        }
        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));

        assertTrue(byMatch.size() > 3, byMatch::toString);
        assertTrue(lines.stream().map(CommentaryLine::text).distinct().count() > 3, lines::toString);
    }

    @Test
    void ballsAreNumberedWithRebowledOnesRepeatingTheNumber() {
        List<CommentaryLine> lines = commentaryOn(extra(Extra.WIDE, 1), runs(0), runs(0));
        assertEquals(List.of("0.1", "0.1", "0.2"), lines.stream().map(CommentaryLine::label).toList());
        assertEquals(List.of(1, 2, 3), lines.stream().map(CommentaryLine::delivery).toList());
    }

    @Test
    void aWicketIsCalledOutWithTheBattersScore() {
        List<CommentaryLine> lines = commentaryOn(runs(4), extra(Extra.WIDE, 1), out(WicketType.CAUGHT, rabada));
        assertEquals(List.of("Wicket! HM Amla c K Rabada b JM Anderson 4 (2 balls)"),
                callouts(lines.get(2), Kind.WICKET));
        assertEquals(List.of(), lines.get(0).callouts());
    }

    @Test
    void aRunOutNonStrikerIsTheOneCalledOut() {
        List<CommentaryLine> lines = commentaryOn(BallResult.runOut(0, amla, true).withNonStriker(cook));
        assertEquals(List.of("Wicket! AN Cook run out 0 (0 balls)"), callouts(lines.getFirst(), Kind.WICKET));
    }

    @Test
    void battersAreCalledOutAsTheyPassFiftyAndAHundred() {
        Innings innings = innings();
        for (int i = 0; i < 7; i++) {
            bowl(innings, runs(6), runs(6), runs(6), runs(6), runs(6), runs(0));
        }
        List<String> milestones = Commentator.commentary(match(1, innings)).stream()
                .flatMap(line -> callouts(line, Kind.MILESTONE).stream()).toList();
        assertEquals(List.of("Fifty for HM Amla (10 balls)", "Hundred for HM Amla (20 balls)",
                "150 for HM Amla (29 balls)", "200 for HM Amla (40 balls)"), milestones);
    }

    @Test
    void partnershipsCountEveryRunAndStartAgainAfterAWicket() {
        Innings innings = innings();
        BallResult[] sixes = new BallResult[6];
        Arrays.fill(sixes, runs(6));
        bowl(innings, sixes);
        bowl(innings, runs(6), runs(6), extra(Extra.WIDE, 2), runs(0), runs(0), runs(0), runs(0));
        bowl(innings, out(WicketType.BOWLED, null), runs(6), runs(6), runs(6), runs(6), runs(6));
        bowl(innings, runs(6), runs(6), runs(6), runs(2), runs(0), runs(0));

        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));
        List<String> partnerships = lines.stream()
                .flatMap(line -> callouts(line, Kind.PARTNERSHIP).stream()).toList();
        assertEquals(List.of("Fifty partnership between HM Amla and AN Cook",
                "Fifty partnership between HM Amla and AN Cook"), partnerships);
        assertEquals(1, callouts(lines.get(8), Kind.PARTNERSHIP).size(), "the wide brought up the first");
    }

    @Test
    void aPartnershipWithAnUnknownPartnerIsStillCalledOut() {
        Innings innings = InningsFixtures.innings(england, africa, MatchType.TEST).runs(54).inProgress().build();
        List<String> partnerships = Commentator.commentary(match(1, innings)).stream()
                .flatMap(line -> line.callouts().stream()).filter(c -> c.kind() == Kind.PARTNERSHIP)
                .map(Callout::text).toList();
        // The fixture leaves the batters unnamed, so only the partnership can be called out
        assertEquals(1, partnerships.size());
    }

    @Test
    void anOverWithNothingChargedToTheBowlerIsAMaiden() {
        Innings innings = innings();
        bowl(innings, runs(0), extra(Extra.BYE, 4), extra(Extra.LEG_BYE, 1), runs(0), runs(0), runs(0));
        bowl(innings, extra(Extra.WIDE, 1), runs(0), runs(0), runs(0), runs(0), runs(0), runs(0));
        bowl(innings, runs(0), runs(0), out(WicketType.BOWLED, null), runs(0), runs(0), runs(0));
        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));

        assertEquals(List.of("Maiden over from JM Anderson"), callouts(lines.get(5), Kind.MAIDEN));
        assertEquals(List.of(), callouts(lines.get(12), Kind.MAIDEN), "a wide spoils it");
        assertEquals(List.of("Wicket maiden from JM Anderson"), callouts(lines.getLast(), Kind.MAIDEN));
        assertEquals(2, lines.stream().mapToInt(line -> callouts(line, Kind.MAIDEN).size()).sum());
    }

    @Test
    void aPartOverIsOnlyAMaidenOnceItsSixthBallIsBowled() {
        List<BallResult> balls = new ArrayList<>(List.of(runs(0), runs(0), runs(0), runs(0), runs(0)));
        assertEquals(List.of(), commentaryOn(balls.toArray(BallResult[]::new)).getLast().callouts());

        // A wicket off the last ball stops the over for the new batter, with nothing left to bowl
        balls.add(out(WicketType.BOWLED, null));
        assertEquals(1, callouts(commentaryOn(balls.toArray(BallResult[]::new)).getLast(), Kind.MAIDEN).size());
    }

    @Test
    void theFeedKeepsOnlyTheLatestOvers() {
        Innings innings = innings();
        for (int i = 0; i < Commentator.FEED_OVERS + 2; i++) {
            bowl(innings, runs(0), runs(0), runs(0), runs(0), runs(0), runs(0));
        }
        InningsView view = InningsView.of(match(1, innings), new RulebookCaptain());

        assertEquals(Commentator.FEED_OVERS * 6, view.commentary().size());
        assertEquals(3, view.commentary().getFirst().over());
        assertEquals(Commentator.FEED_OVERS + 2, view.commentary().getLast().over());
    }

    @Test
    void eachReplayedBallCarriesItsOwnLine() {
        Innings innings = innings();
        bowl(innings, runs(4), runs(0), runs(0), runs(0), runs(0), runs(0));
        bowl(innings, runs(0), runs(6), runs(0), runs(0), runs(0), runs(0));
        InningsView view = InningsView.of(match(1, innings), new RulebookCaptain());

        assertEquals(Commentator.commentary(match(1, innings)).subList(6, 12),
                view.toMatchState().balls().stream().map(MatchState.Ball::commentary).toList());
    }

    private List<String> fieldCalls(Innings innings) {
        return Commentator.commentary(match(1, innings)).stream()
                .flatMap(line -> callouts(line, Kind.FIELD).stream()).toList();
    }

    private static FieldSetting preset(FieldPreset preset) {
        return new FieldSetting(preset.field(InningsPhase.NONE, BowlingStyle.FAST), preset);
    }

    @Test
    void aChangeOfFieldIsCalledOutOnce() {
        Innings innings = innings();
        bowl(innings, runs(1), runs(1));
        assertEquals(List.of(), fieldCalls(innings));
        innings.setField(preset(FieldPreset.ATTACKING));
        bowl(innings, runs(1), runs(1));
        innings.setField(preset(FieldPreset.STANDARD));
        bowl(innings, runs(1), runs(1));
        List<String> calls = fieldCalls(innings);
        assertEquals(2, calls.size(), calls::toString);
        assertTrue(calls.getFirst().startsWith("Attacking field: three slips"), calls.getFirst());
        assertEquals("Back to the standard field", calls.getLast());
    }

    @Test
    void anAdjustedFieldNamesWhoIsOut() {
        Innings innings = innings();
        Field standard = preset(FieldPreset.STANDARD).field();
        innings.setField(new FieldSetting(standard.move(Position.GULLY, Position.DEEP_POINT), FieldPreset.STANDARD));
        bowl(innings, runs(1));
        innings.setField(new FieldSetting(standard.move(Position.GULLY, Position.SILLY_POINT), null));
        bowl(innings, runs(1));
        assertEquals(List.of("A new field, adjusted from standard, with men out at long leg, deep point",
                "A new field, with men out at long leg"), fieldCalls(innings));
    }

    @Test
    void theWordsSayWhereTheBallWent() {
        List<CommentaryLine> lines = commentaryOn(runs(1), runs(4), runs(6),
                out(WicketType.CAUGHT, africa.players().get(4)));
        assertTrue(lines.get(1).text().matches(".*FOUR (through the gap at|over|straight down).*"),
                lines.get(1).text());
        assertTrue(lines.get(2).text().matches(".*SIX (over|straight down).*"), lines.get(2).text());
        assertTrue(lines.get(3).text().matches(".*caught by Africa4 at .*"), lines.get(3).text());
    }

    /**
     * @return the commentary on a six hit at {@code angle} in the first over of an innings at a ground with that rope
     */
    private String sixAt(Boundary boundary, int angle) {
        return sixAt(boundary, angle, amla);
    }

    private String sixAt(Boundary boundary, int angle, Player batter) {
        Innings innings = innings();
        BallResult six = new BallResult(6, false, batter, null).withNonStriker(cook)
                .withShot(new Shot(angle, 100, true, null));
        innings.setPartOver(new PartOver(anderson, ImmutableList.of(six), batter, cook));
        Match match = match(1, innings).withGround(new MatchGround("The Parks", boundary, OptionalLong.empty()));
        return Commentator.commentary(match).getFirst().text();
    }

    @Test
    void aSixOverAShortOrLongRopeSaysSo() {
        // The first over is bowled towards end B, where a right-hander's leg side is towards bearing 90, the short side
        Boundary offCentre = Boundary.shaped(70, 66, 10);
        assertTrue(sixAt(offCentre, -90).contains("SIX over square leg, clearing the short boundary, "),
                sixAt(offCentre, -90));
        assertFalse(sixAt(offCentre, 90).contains("boundary"), sixAt(offCentre, 90));
        assertTrue(sixAt(Boundary.shaped(76, 64, 0), 0).contains("SIX straight down the ground, all of 76 m, "),
                sixAt(Boundary.shaped(76, 64, 0), 0));
        assertFalse(sixAt(Boundary.round(60), -90).contains("boundary"), "a round rope is the same everywhere");
        // A left-hander's off side is a right-hander's leg side, so it's their off-side six that clears the short rope
        Player leftHander = Players.named("BA Stokes").batting(new BattingAttributes(70, BattingHand.LEFT)).build();
        assertTrue(sixAt(offCentre, 90, leftHander).contains("clearing the short boundary"),
                sixAt(offCentre, 90, leftHander));
        assertFalse(sixAt(offCentre, -90, leftHander).contains("boundary"), sixAt(offCentre, -90, leftHander));
    }

    private static List<String> injuries(CommentaryLine line) {
        return line.callouts().stream().filter(c -> c.kind() == Kind.INJURY).map(Callout::text).toList();
    }

    @Test
    void aKnockedBatterRetiresAndIsWelcomedBack() {
        Player curran = england.players().get(2);
        BallResult knocked = runs(2).withRetired(new RetiredHurt(RetiredHurt.Injury.KNOCK));
        BallResult resumed = new BallResult(1, false, curran, null).withNonStriker(amla);

        List<CommentaryLine> lines = commentaryOn(knocked, new BallResult(0, false, curran, null)
                .withNonStriker(cook), resumed);

        assertTrue(lines.getFirst().text().endsWith("but Amla has taken a painful blow and has to go off"),
                lines.getFirst().text());
        assertEquals(List.of("HM Amla retires hurt on 2 (1 ball), and may come back later"),
                injuries(lines.getFirst()));
        assertEquals(List.of(), injuries(lines.get(1)));
        assertEquals(List.of("HM Amla is back to resume their innings, on 2"), injuries(lines.get(2)));
    }

    @Test
    void aConcussedBatterIsReplaced() {
        Player sub = Players.player("BA Stokes");
        List<CommentaryLine> lines = commentaryOn(runs(0).withRetired(
                new RetiredHurt(RetiredHurt.Injury.CONCUSSION, sub)));

        assertTrue(lines.getFirst().text().contains("struck on the helmet"), lines.getFirst().text());
        assertEquals(List.of("HM Amla retires hurt on 0 (1 ball), concussed, and takes no further part",
                "BA Stokes comes on as a concussion replacement for HM Amla"), injuries(lines.getFirst()));
    }

    @Test
    void aSeriouslyHurtBatterWontBatAgain() {
        List<CommentaryLine> lines = commentaryOn(runs(4).withRetired(new RetiredHurt(RetiredHurt.Injury.SERIOUS)));

        assertEquals(List.of("HM Amla retires hurt on 4 (1 ball), and won't bat again this innings"),
                injuries(lines.getFirst()));
    }

    @Test
    void aBowlerWhoBreaksDownIsSaidToAtTheEndOfTheirLastOver() {
        Innings innings = innings();
        Player curran = africa.players().get(2);
        for (Player bowler : List.of(anderson, curran, anderson, curran)) {
            innings.addOver(new Over(bowler, ImmutableList.copyOf(Collections.nCopies(6, runs(0))), amla, cook));
        }
        innings.injure(anderson);

        List<CommentaryLine> lines = Commentator.commentary(match(1, innings));

        List<String> said = lines.stream().flatMap(line -> injuries(line).stream()).toList();
        assertEquals(List.of("JM Anderson has broken down, and won't bowl again in the match"), said);
        assertEquals(List.of("JM Anderson has broken down, and won't bowl again in the match"),
                injuries(lines.get(17)));
    }

    @Test
    void aFumbleSaysWhoGaveTheRunsAway() {
        List<CommentaryLine> lines = commentaryOn(
                runs(0).withFumble(new Fumble(Fumble.Kind.MISFIELD, rabada, 1)),
                runs(1).withFumble(new Fumble(Fumble.Kind.MISFIELD, rabada, 1)),
                runs(1).withFumble(new Fumble(Fumble.Kind.OVERTHROW, deKock, 4)),
                runs(2).withFumble(new Fumble(Fumble.Kind.OVERTHROW, deKock, 1)));

        assertTrue(lines.get(0).text().endsWith("1 run, misfielded by Rabada, and they scamper through for one"),
                lines.get(0).text());
        assertTrue(lines.get(1).text().endsWith("2 runs, Rabada fumbles it, and they come back for the second"),
                lines.get(1).text());
        // Five isn't a boundary, so it isn't called one
        assertTrue(lines.get(2).text().endsWith(
                "5 runs, de Kock shies at the stumps, misses, and it runs away for four overthrows"),
                lines.get(2).text());
        assertTrue(lines.get(3).text().endsWith(
                "3 runs, de Kock shies at the stumps and misses, and they take an overthrow"), lines.get(3).text());
    }

    @Test
    void aReverseSweepStraightToAFielderIsNotDefended() {
        BallResult toPoint = runs(0).withShot(new Shot(85, 25, false, Position.POINT, ShotKind.REVERSE_SWEEP));
        commentaryOn(toPoint, toPoint, toPoint, toPoint, toPoint).forEach(line -> {
            assertTrue(line.text().contains("reverse sweep, no run, "), line.text());
            assertTrue(line.text().contains("point"), line.text());
            assertFalse(line.text().contains("defended") || line.text().contains("played to"), line.text());
        });
    }

    @Test
    void anUnorthodoxShotIsNamedBeforeWhatCameOfIt() {
        List<CommentaryLine> lines = commentaryOn(
                runs(4).withShot(new Shot(-140, 100, true, null, ShotKind.RAMP)),
                runs(6).withShot(new Shot(80, 115, true, null, ShotKind.SWITCH_HIT)),
                runs(0).withShot(Shot.NOWHERE.with(ShotKind.REVERSE_SWEEP)),
                runs(4).withShot(new Shot(-140, 100, true, null)),
                out(WicketType.BOWLED, null).withShot(Shot.NOWHERE.with(ShotKind.RAMP)));
        String all = lines.stream().map(CommentaryLine::text).collect(Collectors.joining("\n"));
        assertEquals(1, all.split("scoop", -1).length - 1, all);
        assertEquals(1, all.split("switch hit", -1).length - 1, all);
        assertEquals(1, all.split("reverse sweep", -1).length - 1, all);
        assertEquals(1, all.split("the ramp,", -1).length - 1, all);
        assertFalse(all.contains("defended"), all);
    }

    private String inWind(Wind wind, BallResult ball) {
        Innings innings = innings();
        innings.setPartOver(new PartOver(anderson, ImmutableList.of(ball), amla, cook));
        return Commentator.commentary(new Match(1, ImmutableList.of(innings), england, africa, MatchType.TEST, null,
                MatchWeather.NEUTRAL.withWinds(List.of(wind)))).getFirst().text();
    }

    @Test
    void theWindIsMentionedWhenItMatters() {
        // The first over is bowled towards end B, where a right-hander's leg side is towards bearing 90
        BallResult six = new BallResult(6, false, amla, null).withNonStriker(cook).withShot(new Shot(-90, 100, true, null));
        assertTrue(inWind(new Wind(16, 90), six).contains("SIX over square leg, with the wind behind it, "));
        assertTrue(inWind(new Wind(16, 270), six).contains("SIX over square leg, into the wind, "));
        assertFalse(inWind(new Wind(16, 0), six).contains("wind"), "across the shot");
        assertFalse(inWind(new Wind(6, 90), six).contains("wind"), "too light to notice");

        BallResult caught = out(WicketType.CAUGHT, rabada).withShot(new Shot(-90, 90, true, Position.DEEP_SQUARE_LEG));
        assertTrue(inWind(new Wind(16, 270), caught).contains(", held up in the wind, "),
                inWind(new Wind(16, 270), caught));
        assertFalse(inWind(new Wind(16, 90), caught).contains("wind"));
    }

    @Test
    void theUmpiresRareCallsAreExplained() {
        assertCalled("Anderson to Amla, 1 run, they run 2 but one of them is short",
                "Short run signalled: 1 scored, not 2", runs(2).withRareCall(RareCall.SHORT_RUN));
        assertCalled("Anderson to Amla, beats everyone, and hits the helmet", "Five penalty runs to England",
                runs(0).withRareCall(RareCall.HELMET_STRUCK));
        assertCalled("Anderson to Amla, no run, but a fielder has run on the pitch", "Five penalty runs to England",
                runs(0).withRareCall(RareCall.FIELDER_ON_PITCH));
        assertCalled("Anderson to Amla, no run, they come back for another, but",
                "Five penalty runs to Africa, to start their innings with",
                runs(2).withRareCall(RareCall.DELIBERATE_SHORT_RUN));
        assertCalled("Anderson to Amla, no run, but Amla has run down the pitch",
                "Five penalty runs to Africa, to start their innings with",
                runs(0).withRareCall(RareCall.BATTER_ON_PITCH));
    }

    private void assertCalled(String text, String callout, BallResult ball) {
        CommentaryLine line = commentaryOn(ball).getFirst();
        assertStarts(text, line);
        assertEquals(List.of(callout), callouts(line, Kind.UMPIRE));
    }

    /**
     * @return what's called out on the first ball of the third innings, {@code england} having batted first
     */
    private List<CommentaryLine.Callout> thirdInningsStarts(int englandRuns, Team batting) {
        Team other = batting.equals(england) ? africa : england;
        Player striker = batting.players().get(0);
        Innings third = new Innings(other, batting, _ -> false, MatchType.TEST);
        third.setPartOver(new PartOver(other.players().get(0), ImmutableList.of(
                new BallResult(0, false, striker, null).withNonStriker(batting.players().get(1))), striker,
                batting.players().get(1)));
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(england, africa, MatchType.TEST).runs(englandRuns).wickets(10).build(),
                InningsFixtures.innings(africa, england, MatchType.TEST).runs(200).wickets(10).build(), third),
                england, africa, MatchType.TEST);
        return Commentator.commentary(match).getFirst().callouts();
    }

    @Test
    void theThirdInningsStartsWithWhatCameOfTheFollowOn() {
        assertEquals(List.of(new CommentaryLine.Callout(CommentaryLine.Kind.FOLLOW_ON,
                "England bat again rather than enforce the follow-on, leading by 220")), thirdInningsStarts(420, england));
        assertEquals(List.of(new CommentaryLine.Callout(CommentaryLine.Kind.FOLLOW_ON,
                "Africa follow on, 220 behind")), thirdInningsStarts(420, africa));
        assertEquals(List.of(), thirdInningsStarts(399, england), "it was never on");
    }

    @Test
    void anUnorthodoxShotAtAVariationSaysBoth() {
        Variation missed = new Variation(Variation.Kind.GOOGLY, false);
        Variation seen = new Variation(Variation.Kind.GOOGLY, true);
        Shot past = Shot.NOWHERE.with(ShotKind.REVERSE_SWEEP);
        Shot four = new Shot(140, 100, false, null, ShotKind.REVERSE_SWEEP);

        assertMatches("Anderson to Amla, the googly and not picked, [a-z ]+ the reverse sweep, no run, .*",
                off(missed, 7, runs(0).withShot(past)));
        assertMatches("Anderson to Amla, the googly and not picked, [a-z ]+ the reverse sweep, OUT, bowled, .*",
                off(missed, 7, out(WicketType.BOWLED, null).withShot(past)));
        assertMatches("Anderson to Amla, the googly, picked early, [a-z ]+ the reverse sweep, FOUR .*",
                off(seen, 7, runs(4).withShot(four)));
    }

    @Test
    void aRareCallOnAnUnorthodoxShotSaysBoth() {
        assertMatches("Anderson to Amla, [a-z ]+ the reverse sweep, it beats everyone, and hits the helmet .*",
                commentaryOn(runs(0).withShot(Shot.NOWHERE.with(ShotKind.REVERSE_SWEEP))
                        .withRareCall(RareCall.HELMET_STRUCK)).getFirst().text());
        assertMatches("Anderson to Amla, [a-z ]+ the scoop, 1 run, they run 2 but one of them is short.*",
                commentaryOn(runs(2).withShot(new Shot(-140, 70, true, null, ShotKind.RAMP))
                        .withRareCall(RareCall.SHORT_RUN)).getFirst().text());
    }

    private static void assertMatches(String pattern, String text) {
        assertTrue(text.matches(pattern), text);
    }
}
